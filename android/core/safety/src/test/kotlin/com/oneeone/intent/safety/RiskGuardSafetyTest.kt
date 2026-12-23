package com.oneeone.intent.safety

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 安全层逐条分支：五类保护何时触发、何时放行、覆盖后保留什么。
 *
 * 这些用例不依赖规则引擎与网络，是 B-W3-01 断网与安全测试集的最底层。
 */
class RiskGuardSafetyTest {

    private val guard = RiskGuard { 9_999L }
    private val now = 1_000L

    private fun envelope(
        title: String = "标题",
        content: String = "正文",
        category: NotificationCategory = NotificationCategory.UNKNOWN,
        signals: Set<SensitiveSignal> = emptySet(),
    ) = NotificationEnvelope(
        eventId = "event-1",
        notificationKey = "fake|test|1",
        packageName = "com.example.app",
        postedAtEpochMillis = 1,
        title = title,
        content = content,
        categoryHint = category,
        sensitiveSignals = signals,
    )

    private fun candidate(
        action: DecisionAction = DecisionAction.ARCHIVE,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        risk: RiskLevel = RiskLevel.LOW,
        source: DecisionSource = DecisionSource.LOCAL_RULE,
        matchedRuleId: String? = "rule-1",
    ) = DecisionResult(
        eventId = "event-1",
        action = action,
        source = source,
        risk = risk,
        confidence = confidence,
        reasonCode = "LOCAL_RULE_MATCHED",
        matchedRuleId = matchedRuleId,
        decidedAtEpochMillis = now,
        latencyMillis = 12,
    )

    @Test
    fun `missing title and content is protected`() {
        val result = guard.apply(envelope(title = " ", content = ""), candidate())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("FIELDS_MISSING_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.HIGH, result.risk)
    }

    @Test
    fun `field check runs before otp check`() {
        val result = guard.apply(
            envelope(title = "", content = "", category = NotificationCategory.OTP),
            candidate(action = DecisionAction.SILENCE),
        )

        assertEquals("FIELDS_MISSING_PROTECTED", result.reasonCode)
    }

    @Test
    fun `ordinary candidate passes through untouched`() {
        val original = candidate()

        val result = guard.apply(envelope(), original)

        assertEquals(original, result)
    }

    @Test
    fun `otp hint blocks archive`() {
        val result = guard.apply(envelope(category = NotificationCategory.OTP), candidate())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("OTP_PROTECTED", result.reasonCode)
    }

    @Test
    fun `otp sensitive signal blocks archive even when hint is unknown`() {
        val result = guard.apply(
            envelope(signals = setOf(SensitiveSignal.OTP)),
            candidate(action = DecisionAction.ARCHIVE),
        )

        assertEquals("OTP_PROTECTED", result.reasonCode)
    }

    @Test
    fun `finance hint blocks archive with critical risk`() {
        val result = guard.apply(envelope(category = NotificationCategory.FINANCE), candidate())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("FINANCE_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.CRITICAL, result.risk)
    }

    @Test
    fun `bank card signal blocks silence`() {
        val result = guard.apply(
            envelope(signals = setOf(SensitiveSignal.BANK_CARD)),
            candidate(action = DecisionAction.SILENCE),
        )

        assertEquals("FINANCE_PROTECTED", result.reasonCode)
        assertEquals(DecisionAction.PROTECT, result.action)
    }

    @Test
    fun `amount signal blocks archive`() {
        val result = guard.apply(
            envelope(signals = setOf(SensitiveSignal.AMOUNT)),
            candidate(action = DecisionAction.ARCHIVE),
        )

        assertEquals("FINANCE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `low confidence cannot archive`() {
        val result = guard.apply(
            envelope(),
            candidate(action = DecisionAction.ARCHIVE, confidence = ConfidenceLevel.LOW),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("LOW_CONFIDENCE_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.HIGH, result.risk)
    }

    @Test
    fun `low confidence protect is already safe`() {
        val original = candidate(action = DecisionAction.PROTECT, confidence = ConfidenceLevel.LOW)

        assertEquals(original, guard.apply(envelope(), original))
    }

    @Test
    fun `high risk cannot archive`() {
        val result = guard.apply(
            envelope(),
            candidate(action = DecisionAction.ARCHIVE, risk = RiskLevel.HIGH),
        )

        assertEquals("HIGH_RISK_PROTECTED", result.reasonCode)
        assertEquals(DecisionAction.PROTECT, result.action)
    }

    @Test
    fun `critical risk cannot silence`() {
        val result = guard.apply(
            envelope(),
            candidate(action = DecisionAction.SILENCE, risk = RiskLevel.CRITICAL),
        )

        assertEquals("HIGH_RISK_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.CRITICAL, result.risk)
    }

    @Test
    fun `medium risk ordinary result passes`() {
        val original = candidate(action = DecisionAction.ALERT, risk = RiskLevel.MEDIUM)

        assertEquals(original, guard.apply(envelope(), original))
    }

    @Test
    fun `override keeps the matched rule id and restamps the clock`() {
        val result = guard.apply(envelope(title = "", content = ""), candidate(matchedRuleId = "rule-x"))

        assertEquals("rule-x", result.matchedRuleId)
        assertEquals(9_999L, result.decidedAtEpochMillis)
    }
}
