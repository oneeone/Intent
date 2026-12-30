package com.oneeone.intent

import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.InMemoryRuleRepository
import com.oneeone.intent.decision.CloudClassificationOutcome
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
import com.oneeone.intent.processing.IngressProcessingResult
import com.oneeone.intent.system.DecisionActionExecutor
import com.oneeone.intent.system.FakePlatformCapability
import com.oneeone.intent.system.FakeProxyAlertPublisher
import kotlinx.coroutines.CancellationException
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

    @Test
    fun failedWriteThenRetryAddsOnlyTheCommittedId() = runBlocking {
        val rules = InMemoryRuleRepository()
        val entries = mutableListOf<CustomEntry>()
        var attempts = 0
        val committer = ConfirmedDraftCommitter { rule ->
            if (++attempts == 1) error("write failed")
            rules.save(rule)
        }
        val entry = CustomEntry("retry", "fixture", "details", "now")
        suspend fun save() = committer.commit(draft(), entry.id, entry) { entries.add(requireNotNull(it)) }
        assertTrue(save() is ConfirmedDraftSaveResult.Failed)
        assertTrue(entries.isEmpty())
        assertTrue(save() is ConfirmedDraftSaveResult.Saved)
        assertEquals(rules.observeRules().first().single().id, entries.single().id)
    }

    @Test
    fun ingressDeduplicatesBeforeGatewayAndExecutionAcrossRecovery() = runBlocking {
        val repository = InMemoryNotificationRepository()
        var enabled = false
        var calls = 0
        var offline = true
        val gateway = object : CloudGateway by MockCloudGateway() {
            override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
                calls++
                if (offline) throw java.io.IOException("offline")
                return MockCloudGateway().classify(envelope)
            }
        }
        val router = CloudSuggestionRouter(gateway)
        fun ingress() = router.ingress(repository, { emptyList() }, { enabled })
        val processor = ingress()
        processor.process(envelope.copy(notificationKey = "disabled", eventId = "disabled"))
        assertEquals(0, calls)

        enabled = true
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        platform.setProtectionEnabled(true)
        val executor = DecisionActionExecutor(platform)
        suspend fun process(input: NotificationEnvelope, restart: Boolean = false) {
            val result = (if (restart) ingress() else processor).process(input)
            if (result is IngressProcessingResult.Processed) {
                executor.execute(input.notificationKey, result.record.decision)
            }
        }
        process(envelope)
        assertEquals(DecisionAction.PROTECT, repository.getByEventId(envelope.eventId)?.decision?.action)
        offline = false
        process(envelope.copy(eventId = "repeat"))
        process(envelope.copy(eventId = "restart"), restart = true)
        assertEquals(1, calls)
        assertEquals(envelope.notificationKey, publisher.published.single().notificationTag)
        process(envelope.copy(notificationKey = "fresh", eventId = "fresh"))
        assertEquals(2, calls)
        assertEquals(DecisionAction.ARCHIVE, repository.getByEventId("fresh")?.decision?.action)
        assertEquals(3, repository.observeRecords().first().size)
        assertEquals(1, publisher.published.size)
    }

    @Test
    fun scriptedFailuresRetainTheirCodesAndFallBackToLocalRules() = runBlocking {
        val local = Rule(id = "promo", name = "local", keywords = setOf("优惠"), action = DecisionAction.DEFER)
        val failures = listOf("RATE_LIMITED", "SERVICE_UNAVAILABLE", "MODEL_TIMEOUT", "MODEL_OUTPUT_INVALID", "NETWORK_UNREACHABLE")
        for (code in failures) {
            val gateway = object : CloudGateway by MockCloudGateway() {
                override suspend fun classify(envelope: NotificationEnvelope) = CloudResult.Failure(code, true)
            }
            val router = CloudSuggestionRouter(gateway)
            assertEquals(CloudClassificationOutcome.Failed(code), router.classify(envelope))
            val repository = InMemoryNotificationRepository()
            router.ingress(repository, { listOf(local) }, { true }).process(envelope)
            val saved = repository.observeRecords().first().single()
            assertEquals(DecisionSource.LOCAL_RULE, saved.decision.source)
            assertEquals(local.id, saved.decision.matchedRuleId)
        }
    }

    @Test
    fun cancelledClassificationReleasesTheIngressKey() = runBlocking {
        var cancelled = true
        val gateway = object : CloudGateway by MockCloudGateway() {
            override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
                if (cancelled) throw CancellationException()
                return MockCloudGateway().classify(envelope)
            }
        }
        val records = InMemoryNotificationRepository()
        val processor = CloudSuggestionRouter(gateway).ingress(records, { emptyList() }, { true })
        assertTrue(runCatching { processor.process(envelope) }.exceptionOrNull() is CancellationException)
        assertTrue(records.observeRecords().first().isEmpty())
        cancelled = false
        assertTrue(processor.process(envelope) is IngressProcessingResult.Processed)
    }
}
