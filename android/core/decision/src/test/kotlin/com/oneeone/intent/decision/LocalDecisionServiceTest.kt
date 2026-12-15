package com.oneeone.intent.decision

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 规则引擎与安全层的组合行为。
 *
 * 单测 [com.oneeone.intent.rule.RuleEngine] 与 [com.oneeone.intent.safety.RiskGuard] 分别只覆盖
 * 一层，这里锁的是「引擎判完之后，安全层是否真的把不该放行的结果抬回 PROTECT」。
 */
class LocalDecisionServiceTest {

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

    private fun rule(action: DecisionAction = DecisionAction.ARCHIVE) = Rule(
        id = "delivery-archive",
        name = "物流通知归档",
        packageNames = setOf("com.example.delivery"),
        action = action,
        priority = 50,
    )

    @Test
    fun `no rule keeps the default protection untouched`() {
        val result = service.decide(envelope(), emptyList())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
    }

    @Test
    fun `normal match passes through both layers`() {
        val result = service.decide(envelope(), listOf(rule()))

        assertEquals(DecisionAction.ARCHIVE, result.action)
        assertEquals("LOCAL_RULE_MATCHED", result.reasonCode)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("delivery-archive", result.matchedRuleId)
        assertEquals(RiskLevel.LOW, result.risk)
    }

    @Test
    fun `matched rule is overridden when title and content are both empty`() {
        val result = service.decide(
            envelope(title = "", content = ""),
            listOf(rule()),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("FIELDS_MISSING_PROTECTED", result.reasonCode)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals(RiskLevel.HIGH, result.risk)
    }

    @Test
    fun `matched silence rule is overridden for otp notifications`() {
        val result = service.decide(
            envelope(category = NotificationCategory.OTP, signals = setOf(SensitiveSignal.OTP)),
            listOf(rule(action = DecisionAction.SILENCE)),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("OTP_PROTECTED", result.reasonCode)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
    }

    @Test
    fun `matched archive rule is overridden when a bank card signal is present`() {
        val result = service.decide(
            envelope(signals = setOf(SensitiveSignal.BANK_CARD)),
            listOf(rule()),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("FINANCE_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.CRITICAL, result.risk)
    }

    @Test
    fun `safety override keeps the overridden rule id for explanation`() {
        val result = service.decide(
            envelope(title = "", content = ""),
            listOf(rule()),
        )

        // 最终动作由安全层给出，但被覆盖的那条规则仍记在 matchedRuleId 上，
        // 界面才能解释「本来要归档，因为字段缺失被拦下」。改这个语义要先动 IF-03。
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("delivery-archive", result.matchedRuleId)
    }
}
