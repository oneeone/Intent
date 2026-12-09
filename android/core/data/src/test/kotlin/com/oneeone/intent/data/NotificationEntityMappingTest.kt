package com.oneeone.intent.data

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 通知记录与 [NotificationEntity] 的往返映射，不依赖 Android 运行时。
 */
class NotificationEntityMappingTest {
    private val record = NotificationRecord(
        envelope = NotificationEnvelope(
            eventId = "event-1",
            notificationKey = "fake|test|1",
            packageName = "com.example.bank",
            channelId = "channel-otp",
            postedAtEpochMillis = 1_700_000_000_000,
            title = "安全验证",
            content = "您的验证码是 123456",
            categoryHint = NotificationCategory.OTP,
            sensitiveSignals = setOf(SensitiveSignal.OTP, SensitiveSignal.PHONE),
            hasOpenAction = true,
        ),
        decision = DecisionResult(
            eventId = "event-1",
            action = DecisionAction.PROTECT,
            source = DecisionSource.SAFETY_POLICY,
            risk = RiskLevel.HIGH,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "OTP_PROTECTED",
            matchedRuleId = "seed-sensitive",
            decidedAtEpochMillis = 1_700_000_001_000,
            latencyMillis = 12,
        ),
    )

    @Test
    fun `notification record survives round trip`() {
        val restored = record.toEntity().toDomain()

        assertEquals(record, restored)
        assertEquals(NotificationCategory.OTP, restored.envelope.categoryHint)
        assertEquals(setOf(SensitiveSignal.OTP, SensitiveSignal.PHONE), restored.envelope.sensitiveSignals)
        assertEquals(DecisionSource.SAFETY_POLICY, restored.decision.source)
        assertEquals("seed-sensitive", restored.decision.matchedRuleId)
    }

    @Test
    fun `blank optional fields read back as null`() {
        val entity = record.toEntity().copy(channelId = "", matchedRuleId = "")

        val restored = entity.toDomain()

        assertNull(restored.envelope.channelId)
        assertNull(restored.decision.matchedRuleId)
    }

    @Test
    fun `unknown enum names fall back to safe defaults`() {
        val entity = record.toEntity().copy(
            categoryHint = "NOT_A_CATEGORY",
            action = "NOT_AN_ACTION",
            decisionSource = "NOT_A_SOURCE",
            risk = "NOT_A_RISK",
            confidence = "NOT_A_CONFIDENCE",
            sensitiveSignalsCsv = "NOT_A_SIGNAL",
        )

        val restored = entity.toDomain()

        assertEquals(NotificationCategory.UNKNOWN, restored.envelope.categoryHint)
        assertEquals(emptySet<SensitiveSignal>(), restored.envelope.sensitiveSignals)
        assertEquals(DecisionAction.PROTECT, restored.decision.action)
        assertEquals(RiskLevel.MEDIUM, restored.decision.risk)
        assertEquals(ConfidenceLevel.LOW, restored.decision.confidence)
        assertEquals(DecisionSource.DEFAULT_POLICY, restored.decision.source)
    }

    @Test
    fun `primary key is the notification key not the event id`() {
        // 同一条通知重投时 eventId 会变，notificationKey 不变，记录应覆盖而不是新增
        val redelivered = record.copy(envelope = record.envelope.copy(eventId = "event-2"))

        assertEquals(record.toEntity().notificationKey, redelivered.toEntity().notificationKey)
    }
}
