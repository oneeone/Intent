package com.oneeone.intent

import com.oneeone.intent.data.InMemoryRuleRepository
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.CloudClassification
import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 应用层真实调用 B 侧确认门、云端建议适配的回归。 */
class AppDecisionWiringTest {

    private val envelope = NotificationEnvelope(
        eventId = "evt-wiring-1",
        notificationKey = "android|wiring-1",
        packageName = "com.example.promo",
        postedAtEpochMillis = 1_790_000_000_000L,
        title = "限时优惠",
        content = "今晚全场八折",
        categoryHint = NotificationCategory.PROMOTION,
    )

    private fun draft(requiresConfirmation: Boolean = true) = RuleDraft(
        name = "促销优惠",
        keywords = setOf("优惠"),
        action = DecisionAction.ARCHIVE,
        priority = 50,
        confidence = ConfidenceLevel.MEDIUM,
        requiresConfirmation = requiresConfirmation,
    )

    @Test
    fun `confirmed draft is assembled with local id and fields preserved`() {
        val rule = assembleConfirmedRule(draft(), "rule-local-1")
        assertEquals("rule-local-1", rule.id)
        assertEquals(1, rule.version)
        assertEquals(true, rule.enabled)
        assertEquals(setOf("优惠"), rule.keywords)
        assertEquals(DecisionAction.ARCHIVE, rule.action)
    }

    @Test
    fun `draft that never required confirmation is rejected before persistence`() {
        assertThrows(IllegalArgumentException::class.java) {
            assembleConfirmedRule(draft(requiresConfirmation = false), "rule-local-2")
        }
    }

    @Test
    fun `rejected draft adds neither rule nor custom entry`() = runBlocking {
        val rules = InMemoryRuleRepository()
        val customEntries = mutableListOf<CustomEntry>()
        val entry = CustomEntry(
            id = "rule-rejected",
            title = "把促销收起来",
            detail = "促销、广告这类通知，先收进收纳箱",
            at = "12月22日 22:00",
        )
        var committed = false

        val result = ConfirmedDraftCommitter { rule -> rules.save(rule) }.commit(
            draft = draft(requiresConfirmation = false),
            id = entry.id,
            customEntry = entry,
        ) { savedEntry ->
            committed = true
            savedEntry?.let(customEntries::add)
        }

        assertTrue(result is ConfirmedDraftSaveResult.Rejected)
        assertFalse(committed)
        assertTrue(rules.observeRules().first().isEmpty())
        assertTrue(customEntries.isEmpty())
    }

    @Test
    fun `custom entry is added only after rule is persisted`() = runBlocking {
        val rules = InMemoryRuleRepository()
        val customEntries = mutableListOf<CustomEntry>()
        val entry = CustomEntry(
            id = "rule-saved",
            title = "把促销收起来",
            detail = "促销、广告这类通知，先收进收纳箱",
            at = "12月22日 22:00",
        )
        var ruleWasAlreadyPersistedWhenCommitted = false

        val result = ConfirmedDraftCommitter { rule -> rules.save(rule) }.commit(
            draft = draft(),
            id = entry.id,
            customEntry = entry,
        ) { savedEntry ->
            ruleWasAlreadyPersistedWhenCommitted = rules.observeRules().first().any { it.id == entry.id }
            savedEntry?.let(customEntries::add)
        }

        assertTrue(result is ConfirmedDraftSaveResult.Saved)
        assertTrue(ruleWasAlreadyPersistedWhenCommitted)
        assertEquals(listOf(entry), customEntries)
        assertEquals(listOf(entry.id), rules.observeRules().first().map { it.id })
    }

    @Test
    fun `repository failure keeps draft uncommitted so custom entry is not added`() = runBlocking {
        val customEntries = mutableListOf<CustomEntry>()
        val entry = CustomEntry(
            id = "rule-save-fails",
            title = "把促销收起来",
            detail = "促销、广告这类通知，先收进收纳箱",
            at = "12月22日 22:00",
        )
        var committed = false

        val result = ConfirmedDraftCommitter { throw IllegalStateException("disk full") }.commit(
            draft = draft(),
            id = entry.id,
            customEntry = entry,
        ) { savedEntry ->
            committed = true
            savedEntry?.let(customEntries::add)
        }

        assertTrue(result is ConfirmedDraftSaveResult.Failed)
        assertTrue((result as ConfirmedDraftSaveResult.Failed).message.contains("草稿已保留"))
        assertFalse(committed)
        assertTrue(customEntries.isEmpty())
    }

    @Test
    fun `enabled cloud suggestion is adopted only when no local rule matched`() = runBlocking {
        val result = CloudSuggestionRouter(MockCloudGateway()).decide(envelope, emptyList(), cloudEnabled = true)
        assertEquals(DecisionSource.CLOUD_SUGGESTION, result.source)
        assertEquals(DecisionAction.ARCHIVE, result.action)
        assertEquals("PROMOTION", result.reasonCode)
        assertEquals(RiskLevel.LOW, result.risk)
    }

    @Test
    fun `local rule still wins when cloud is enabled`() = runBlocking {
        val localRule = Rule(
            id = "local-promo",
            name = "促销先留着",
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.DEFER,
            priority = 70,
        )
        val result = CloudSuggestionRouter(MockCloudGateway()).decide(envelope, listOf(localRule), cloudEnabled = true)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals(DecisionAction.DEFER, result.action)
        assertEquals("local-promo", result.matchedRuleId)
    }

    @Test
    fun `disabled cloud keeps local default protection without calling gateway`() = runBlocking {
        val gateway = object : CloudGateway by MockCloudGateway() {
            override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
                error("gateway must not be called when cloud is disabled")
            }
        }
        val result = CloudSuggestionRouter(gateway).decide(envelope, emptyList(), cloudEnabled = false)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `gateway failure code falls back to local decision`() = runBlocking {
        val gateway = object : CloudGateway by MockCloudGateway() {
            override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> =
                CloudResult.Failure("MODEL_TIMEOUT", recoverable = true)
        }
        val result = CloudSuggestionRouter(gateway).decide(envelope, emptyList(), cloudEnabled = true)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals(DecisionAction.PROTECT, result.action)
    }

    @Test
    fun `gateway exception falls back to local decision instead of crashing ingress`() = runBlocking {
        val gateway = object : CloudGateway by MockCloudGateway() {
            override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> =
                error("socket closed")
        }
        val result = CloudSuggestionRouter(gateway).decide(envelope, emptyList(), cloudEnabled = true)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals(DecisionAction.PROTECT, result.action)
        assertFalse(result.source == DecisionSource.CLOUD_SUGGESTION)
    }

    @Test
    fun `clock advances are reported as non negative cloud latency on suggestion path`() = runBlocking {
        val ticks = ArrayDeque(listOf(1_000_000L, 38_000_000L))
        val result = CloudSuggestionRouter(MockCloudGateway(), nanoTime = { ticks.removeFirst() })
            .decide(envelope, emptyList(), cloudEnabled = true)
        assertEquals(37L, result.latencyMillis)
        assertEquals(DecisionSource.CLOUD_SUGGESTION, result.source)
    }
}
