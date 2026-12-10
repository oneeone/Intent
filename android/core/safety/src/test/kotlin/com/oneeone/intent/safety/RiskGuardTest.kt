package com.oneeone.intent.safety

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class RiskGuardTest {
    @Test
    fun `otp can never be archived by cloud suggestion`() {
        val envelope = NotificationEnvelope(
            eventId = "event-otp",
            notificationKey = "fake|test|otp",
            packageName = "com.example.bank",
            postedAtEpochMillis = 1,
            title = "安全验证",
            content = "验证码 123456",
            categoryHint = NotificationCategory.OTP,
        )
        val candidate = DecisionResult(
            eventId = envelope.eventId,
            action = DecisionAction.ARCHIVE,
            source = DecisionSource.CLOUD_SUGGESTION,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "REMOTE_PROMOTION",
            decidedAtEpochMillis = 1,
        )

        val result = RiskGuard { 2 }.apply(envelope, candidate)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
    }
}
