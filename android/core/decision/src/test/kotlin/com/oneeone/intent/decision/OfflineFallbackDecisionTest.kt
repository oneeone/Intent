package com.oneeone.intent.decision

import com.oneeone.intent.model.CloudSuggestion
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.SensitiveSignal
import com.oneeone.intent.rule.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 断网与云端失败时，本地主链路仍能裁决。
 *
 * 网络层的 `CloudResult.Failure(code)` 走 [CloudClassificationOutcome.Failed] 进入
 * [CloudSuggestionDecision]，在那里收口成「没有云端建议」；这里逐个失败码锁定这条回退路径
 * 不改变本地结论，并覆盖成功建议照常生效的一侧。
 */
class OfflineFallbackDecisionTest {

    private val fixedNow = 1_764_600_000_000L
    // Latency is reported by RuleEngine's clock. Freeze it here too; otherwise a slow scheduler
    // can turn the expected local 0 ms into 1 ms even though the cloud latency argument is ignored.
    private val service = CloudSuggestionDecision(
        localDecision = LocalDecisionService(ruleEngine = RuleEngine(clock = { fixedNow })),
        clock = { fixedNow },
    )

    private val cloudFailureCodes = listOf(
        "MODEL_TIMEOUT",
        "RATE_LIMITED",
        "SERVICE_UNAVAILABLE",
        "MODEL_OUTPUT_INVALID",
        "NETWORK_UNREACHABLE",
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

    private fun localRule(action: DecisionAction = DecisionAction.SILENCE) = Rule(
        id = "delivery-rule",
        name = "物流静音",
        categories = setOf(NotificationCategory.LOGISTICS),
        action = action,
        priority = 60,
    )

    @Test
    fun `every cloud failure code falls back to local default protection`() {
        for (code in cloudFailureCodes + "UNKNOWN_FAILURE") {
            val result = service.decide(
                envelope(),
                emptyList(),
                CloudClassificationOutcome.Failed(code),
            )

            assertEquals("fallback action for $code", DecisionAction.PROTECT, result.action)
            assertEquals("fallback source for $code", DecisionSource.DEFAULT_POLICY, result.source)
            assertEquals("fallback reason for $code", "NO_RULE_PROTECTED", result.reasonCode)
        }
    }

    @Test
    fun `cloud failure keeps a matching local rule`() {
        val result = service.decide(
            envelope(),
            listOf(localRule()),
            CloudClassificationOutcome.Failed("MODEL_TIMEOUT"),
        )

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-rule", result.matchedRuleId)
    }

    @Test
    fun `cloud failure still lets safety protect otp`() {
        val result = service.decide(
            envelope(category = NotificationCategory.OTP, signals = setOf(SensitiveSignal.OTP)),
            emptyList(),
            CloudClassificationOutcome.Failed("SERVICE_UNAVAILABLE"),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
    }

    @Test
    fun `suggested outcome is used when no local rule hits and carries latency`() {
        val result = service.decide(
            envelope(),
            emptyList(),
            CloudClassificationOutcome.Suggested(
                suggestion = CloudSuggestion(
                    category = NotificationCategory.LOGISTICS,
                    risk = RiskLevel.LOW,
                    confidence = ConfidenceLevel.HIGH,
                    suggestedAction = DecisionAction.ARCHIVE,
                    reasonCode = "LOGISTICS",
                ),
                latencyMillis = 37,
            ),
        )

        assertEquals(DecisionAction.ARCHIVE, result.action)
        assertEquals(DecisionSource.CLOUD_SUGGESTION, result.source)
        assertEquals(37, result.latencyMillis)
    }

    @Test
    fun `suggested outcome does not override a matching local rule`() {
        val result = service.decide(
            envelope(),
            listOf(localRule()),
            CloudClassificationOutcome.Suggested(
                suggestion = CloudSuggestion(
                    category = NotificationCategory.LOGISTICS,
                    risk = RiskLevel.LOW,
                    confidence = ConfidenceLevel.HIGH,
                    suggestedAction = DecisionAction.ARCHIVE,
                    reasonCode = "LOGISTICS",
                ),
                latencyMillis = 37,
            ),
        )

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-rule", result.matchedRuleId)
    }

    @Test
    fun `cloud latency argument is ignored when there is no suggestion`() {
        val result = service.decide(envelope(), emptyList(), suggestion = null, cloudLatencyMillis = 88)

        assertEquals(0, result.latencyMillis)
    }

    @Test
    fun `offline batch of abnormal notifications always returns a decision`() {
        val inputs = listOf(
            envelope(),
            envelope(title = "", content = ""),
            envelope(category = NotificationCategory.OTP, signals = setOf(SensitiveSignal.OTP)),
            envelope(category = NotificationCategory.FINANCE),
            envelope(title = "长".repeat(5_000), content = "长".repeat(5_000)),
            envelope(title = "   ", content = "   "),
            envelope(category = NotificationCategory.UNKNOWN, signals = setOf(SensitiveSignal.BANK_CARD)),
        )

        val results = inputs.map { service.decide(it, emptyList(), suggestion = null) }

        assertEquals(inputs.size, results.size)
        results.forEach { assertEquals("event-1", it.eventId) }
        assertEquals("FIELDS_MISSING_PROTECTED", results[1].reasonCode)
        assertEquals("OTP_PROTECTED", results[2].reasonCode)
        assertEquals("FINANCE_PROTECTED", results[3].reasonCode)
        assertEquals(DecisionAction.PROTECT, results[4].action)
        assertEquals("FINANCE_PROTECTED", results[6].reasonCode)
    }
}
