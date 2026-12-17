package com.oneeone.intent.decision

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 断网与云端失败时，本地主链路仍能裁决。
 *
 * 调用方把 CloudResult.Failure（超时、限流、服务不可用、输出非法、网络不通）一律换成
 * `suggestion = null` 传给 [CloudSuggestionDecision]；这里锁定这条回退路径不改变本地结论。
 */
class OfflineFallbackDecisionTest {

    private val service = CloudSuggestionDecision(
        localDecision = LocalDecisionService(),
        clock = { 1_764_600_000_000 },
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
        for (code in cloudFailureCodes) {
            val result = service.decide(envelope(), emptyList(), suggestion = null, cloudLatencyMillis = 88)

            assertEquals("fallback action for $code", DecisionAction.PROTECT, result.action)
            assertEquals("fallback source for $code", DecisionSource.DEFAULT_POLICY, result.source)
            assertEquals("fallback reason for $code", "NO_RULE_PROTECTED", result.reasonCode)
        }
    }

    @Test
    fun `cloud failure keeps a matching local rule`() {
        val result = service.decide(envelope(), listOf(localRule()), suggestion = null)

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-rule", result.matchedRuleId)
    }

    @Test
    fun `cloud failure still lets safety protect otp`() {
        val result = service.decide(
            envelope(category = NotificationCategory.OTP, signals = setOf(SensitiveSignal.OTP)),
            emptyList(),
            suggestion = null,
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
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
