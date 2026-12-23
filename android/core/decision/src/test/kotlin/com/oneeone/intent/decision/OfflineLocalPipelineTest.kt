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
 * B-W3-01：断网时本地主链路仍能裁决。
 *
 * `:core:decision`、`:core:rule`、`:core:safety` 都是纯 JVM 模块，整条 [LocalDecisionService]
 * 不依赖网络类型；这里锁的是在没有任何云端输入时，本地仍对正常与异常通知给出稳定结论。
 */
class OfflineLocalPipelineTest {

    private val service = LocalDecisionService()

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

    private fun rule(action: DecisionAction = DecisionAction.SILENCE) = Rule(
        id = "delivery-rule",
        name = "物流静音",
        categories = setOf(NotificationCategory.LOGISTICS),
        action = action,
        priority = 60,
    )

    @Test
    fun `no rule offline still yields default protection`() {
        val result = service.decide(envelope(), emptyList())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `local rule works offline`() {
        val result = service.decide(envelope(), listOf(rule()))

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-rule", result.matchedRuleId)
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

        val results = inputs.map { service.decide(it, emptyList()) }

        assertEquals(inputs.size, results.size)
        results.forEach { assertEquals("event-1", it.eventId) }
        assertEquals("FIELDS_MISSING_PROTECTED", results[1].reasonCode)
        assertEquals("OTP_PROTECTED", results[2].reasonCode)
        assertEquals("FINANCE_PROTECTED", results[3].reasonCode)
        assertEquals(DecisionAction.PROTECT, results[4].action)
        assertEquals("FINANCE_PROTECTED", results[6].reasonCode)
    }
}
