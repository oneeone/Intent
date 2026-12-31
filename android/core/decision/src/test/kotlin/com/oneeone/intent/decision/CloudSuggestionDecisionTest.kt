package com.oneeone.intent.decision

import com.oneeone.intent.model.CloudSuggestion
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.SensitiveSignal
import com.oneeone.intent.model.TimeWindow
import com.oneeone.intent.rule.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云端建议的边界：本地规则优先，没有规则命中才用云端建议，且一律再过安全层。
 * 云端失败不改变本地结论。
 */
class CloudSuggestionDecisionTest {

    private val fixedNow = 1_764_600_000_000L
    // RuleEngine reports the local decision latency from its clock. Freeze that clock too, so
    // the "cloud failure keeps local latency untouched" assertion cannot observe real elapsed ms.
    private val service = CloudSuggestionDecision(
        localDecision = LocalDecisionService(ruleEngine = RuleEngine(clock = { fixedNow })),
        clock = { fixedNow },
    )

    private fun envelope(
        title: String = "包裹已到站",
        content: String = "请准备取件",
        category: NotificationCategory = NotificationCategory.LOGISTICS,
        signals: Set<SensitiveSignal> = emptySet(),
    ) = NotificationEnvelope(
        eventId = "event-1",
        notificationKey = "fake|test|1",
        packageName = "com.example.delivery",
        postedAtEpochMillis = 1,
        title = title,
        content = content,
        categoryHint = category,
        sensitiveSignals = signals,
    )

    private fun rule(action: DecisionAction = DecisionAction.ALERT) = Rule(
        id = "delivery-alert",
        name = "物流提醒",
        packageNames = setOf("com.example.delivery"),
        action = action,
        priority = 50,
    )

    private fun suggestion(
        action: DecisionAction = DecisionAction.ARCHIVE,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        risk: RiskLevel = RiskLevel.LOW,
        reasonCode: String = "LOGISTICS",
        category: NotificationCategory = NotificationCategory.LOGISTICS,
    ) = CloudSuggestion(
        category = category,
        risk = risk,
        confidence = confidence,
        suggestedAction = action,
        reasonCode = reasonCode,
    )

    @Test
    fun `local rule wins over cloud suggestion`() {
        val result = service.decide(
            envelope(),
            listOf(rule(action = DecisionAction.ALERT)),
            suggestion(action = DecisionAction.ARCHIVE),
        )

        assertEquals(DecisionAction.ALERT, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-alert", result.matchedRuleId)
    }

    @Test
    fun `cloud suggestion is used when no local rule matches`() {
        val result = service.decide(envelope(), emptyList(), suggestion())

        assertEquals(DecisionAction.ARCHIVE, result.action)
        assertEquals(DecisionSource.CLOUD_SUGGESTION, result.source)
        assertEquals("LOGISTICS", result.reasonCode)
        assertEquals(RiskLevel.LOW, result.risk)
        assertEquals(1_764_600_000_000, result.decidedAtEpochMillis)
    }

    @Test
    fun `cloud failure keeps the local default protection`() {
        val result = service.decide(envelope(), emptyList(), suggestion = null)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `low confidence cloud suggestion cannot archive`() {
        val result = service.decide(
            envelope(),
            emptyList(),
            suggestion(action = DecisionAction.ARCHIVE, confidence = ConfidenceLevel.LOW),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("LOW_CONFIDENCE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `high risk cloud suggestion cannot silence`() {
        val result = service.decide(
            envelope(),
            emptyList(),
            suggestion(action = DecisionAction.SILENCE, risk = RiskLevel.HIGH),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("HIGH_RISK_PROTECTED", result.reasonCode)
    }

    @Test
    fun `otp envelope is protected even when cloud suggests archive`() {
        val result = service.decide(
            envelope(category = NotificationCategory.OTP, signals = setOf(SensitiveSignal.OTP)),
            emptyList(),
            suggestion(action = DecisionAction.ARCHIVE, category = NotificationCategory.OTP),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("OTP_PROTECTED", result.reasonCode)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
    }

    @Test
    fun `confidence low with protect action keeps cloud result`() {
        // 低置信度但建议 PROTECT 时不需要抬升，云端来源与原因码保留
        val result = service.decide(
            envelope(),
            emptyList(),
            suggestion(action = DecisionAction.PROTECT, confidence = ConfidenceLevel.LOW, reasonCode = "UNKNOWN_PROTECTED"),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.CLOUD_SUGGESTION, result.source)
        assertEquals("UNKNOWN_PROTECTED", result.reasonCode)
    }

    @Test
    fun `assembler copies every draft field into a local rule`() {
        val draft = RuleDraft(
            name = "夜间促销安静",
            packageNames = setOf("com.example.shop"),
            keywords = setOf("促销"),
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.SILENCE,
            priority = 60,
            confidence = ConfidenceLevel.MEDIUM,
            timeWindow = TimeWindow(startMinute = 1320, endMinute = 360),
            exceptions = RuleExceptions(titleKeywords = setOf("家人")),
        )

        val rule = RuleDraftAssembler.assemble(draft, id = "local-rule-1", version = 2, confirmedByUser = true)

        assertEquals("local-rule-1", rule.id)
        assertEquals(2, rule.version)
        assertEquals(draft.name, rule.name)
        assertEquals(draft.packageNames, rule.packageNames)
        assertEquals(draft.keywords, rule.keywords)
        assertEquals(draft.categories, rule.categories)
        assertEquals(draft.action, rule.action)
        assertEquals(draft.priority, rule.priority)
        assertEquals(draft.timeWindow, rule.timeWindow)
        assertEquals(draft.exceptions, rule.exceptions)
    }

    @Test
    fun `assembler rejects an unconfirmed draft`() {
        val draft = RuleDraft(
            name = "未确认",
            action = DecisionAction.ARCHIVE,
            priority = 50,
            confidence = ConfidenceLevel.LOW,
            requiresConfirmation = false,
        )

        assertThrows(IllegalArgumentException::class.java) {
            RuleDraftAssembler.assemble(draft, id = "local-rule-2", confirmedByUser = true)
        }
    }

    @Test
    fun `assembler rejects a cloud draft that never went through the confirmation page`() {
        // C 的复核反例：MockCloudGateway.compileRule 的草稿不设 requiresConfirmation，
        // 走默认 true；用户没确认时直接 assemble 必须被拒
        val cloudDraft = RuleDraft(
            name = "待确认规则",
            keywords = setOf("促销"),
            action = DecisionAction.ARCHIVE,
            priority = 50,
            confidence = ConfidenceLevel.MEDIUM,
        )

        assertTrue(cloudDraft.requiresConfirmation)
        assertThrows(IllegalArgumentException::class.java) {
            RuleDraftAssembler.assemble(cloudDraft, id = "local-rule-3", confirmedByUser = false)
        }
    }

    @Test
    fun `cloud finance category protects even when the envelope says unknown`() {
        // D 提的反例：envelope 无敏感标记、categoryHint UNKNOWN、无规则命中，
        // 云端给 FINANCE + LOW 风险 + HIGH 置信度 + ARCHIVE，不能落到 ARCHIVE
        val result = service.decide(
            envelope(category = NotificationCategory.UNKNOWN, signals = emptySet()),
            emptyList(),
            suggestion(
                action = DecisionAction.ARCHIVE,
                risk = RiskLevel.LOW,
                confidence = ConfidenceLevel.HIGH,
                reasonCode = "FINANCE_PROTECTED",
                category = NotificationCategory.FINANCE,
            ),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("FINANCE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `cloud otp category protects even when the envelope says unknown`() {
        val result = service.decide(
            envelope(category = NotificationCategory.UNKNOWN, signals = emptySet()),
            emptyList(),
            suggestion(
                action = DecisionAction.ARCHIVE,
                risk = RiskLevel.LOW,
                confidence = ConfidenceLevel.HIGH,
                reasonCode = "OTP_PROTECTED",
                category = NotificationCategory.OTP,
            ),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
    }

    @Test
    fun `otp protection takes precedence over finance when both sides are protective`() {
        val result = service.decide(
            envelope(category = NotificationCategory.FINANCE),
            emptyList(),
            suggestion(
                action = DecisionAction.ARCHIVE,
                reasonCode = "OTP_PROTECTED",
                category = NotificationCategory.OTP,
            ),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("OTP_PROTECTED", result.reasonCode)
    }

    @Test
    fun `cloud latency is carried into the decision result`() {
        val result = service.decide(
            envelope(),
            emptyList(),
            suggestion(),
            cloudLatencyMillis = 37,
        )

        assertEquals(37, result.latencyMillis)
    }

    @Test
    fun `cloud failure keeps the local latency untouched`() {
        val result = service.decide(envelope(), emptyList(), suggestion = null, cloudLatencyMillis = 37)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(0, result.latencyMillis)
    }
}
