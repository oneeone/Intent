package com.oneeone.intent.decision

import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import com.oneeone.intent.rule.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * B-W3-01：规则冲突、时间窗与高风险通知组合时，最终裁决仍要守住本地保护。
 *
 * 这一层把 [RuleEngine] 与 [RiskGuard] 串起来测，锁的是「命中什么规则」之外的结果。
 */
class ConflictAndTimeSafetyTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, 7, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun serviceAt(hour: Int, minute: Int) = LocalDecisionService(
        ruleEngine = RuleEngine(clock = { at(hour, minute) }, zoneId = zone),
    )

    private fun envelope(
        title: String = "包裹已到站",
        content: String = "请准备取件",
        category: NotificationCategory = NotificationCategory.LOGISTICS,
        packageName: String = "com.example.delivery",
    ) = NotificationEnvelope(
        eventId = "event-1",
        notificationKey = "fake|test|1",
        packageName = packageName,
        postedAtEpochMillis = 1,
        title = title,
        content = content,
        categoryHint = category,
    )

    private fun rule(
        id: String,
        action: DecisionAction,
        priority: Int = 50,
        version: Int = 1,
        enabled: Boolean = true,
        categories: Set<NotificationCategory> = setOf(NotificationCategory.LOGISTICS),
        timeWindow: TimeWindow? = null,
        exceptions: RuleExceptions = RuleExceptions(),
    ) = Rule(
        id = id,
        name = "规则 $id",
        enabled = enabled,
        categories = categories,
        action = action,
        priority = priority,
        version = version,
        timeWindow = timeWindow,
        exceptions = exceptions,
    )

    @Test
    fun `higher priority rule wins`() {
        val result = serviceAt(12, 0).decide(
            envelope(),
            listOf(
                rule("low", DecisionAction.ARCHIVE, priority = 20),
                rule("high", DecisionAction.SILENCE, priority = 80),
            ),
        )

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals("high", result.matchedRuleId)
    }

    @Test
    fun `same priority prefers the newer version`() {
        val result = serviceAt(12, 0).decide(
            envelope(),
            listOf(
                rule("same", DecisionAction.ALERT, priority = 50, version = 1),
                rule("same", DecisionAction.SILENCE, priority = 50, version = 2),
            ),
        )

        assertEquals(DecisionAction.SILENCE, result.action)
    }

    @Test
    fun `same priority and version falls back to id order`() {
        val result = serviceAt(12, 0).decide(
            envelope(),
            listOf(
                rule("rule-b", DecisionAction.SILENCE),
                rule("rule-a", DecisionAction.ALERT),
            ),
        )

        assertEquals(DecisionAction.ALERT, result.action)
        assertEquals("rule-a", result.matchedRuleId)
    }

    @Test
    fun `disabled rule is ignored`() {
        val result = serviceAt(12, 0).decide(
            envelope(),
            listOf(rule("off", DecisionAction.SILENCE, enabled = false)),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `exception blocks the rule`() {
        val result = serviceAt(12, 0).decide(
            envelope(),
            listOf(
                rule(
                    "blocked",
                    DecisionAction.SILENCE,
                    exceptions = RuleExceptions(packageNames = setOf("com.example.delivery")),
                ),
            ),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `cross midnight window covers evening and stops at its end boundary`() {
        val window = TimeWindow(startMinute = 22 * 60, endMinute = 7 * 60)
        val rules = listOf(rule("night", DecisionAction.SILENCE, timeWindow = window))

        assertEquals(DecisionAction.SILENCE, serviceAt(23, 30).decide(envelope(), rules).action)
        assertEquals(DecisionAction.SILENCE, serviceAt(6, 59).decide(envelope(), rules).action)
        assertEquals(DecisionAction.PROTECT, serviceAt(7, 0).decide(envelope(), rules).action)
        assertEquals(DecisionAction.PROTECT, serviceAt(12, 0).decide(envelope(), rules).action)
    }

    @Test
    fun `cross midnight window with days covers the next day early hours`() {
        val window = TimeWindow(
            startMinute = 22 * 60,
            endMinute = 7 * 60,
            days = setOf(DayOfWeek.MONDAY),
        )
        val rules = listOf(rule("monday-night", DecisionAction.SILENCE, timeWindow = window))

        // 2026-12-07 是周一，23:30 命中；次日（周二）06:59 是这场窗口的后半天，仍命中
        assertEquals(DecisionAction.SILENCE, serviceAt(23, 30).decide(envelope(), rules).action)
        val tuesdayEarly = RuleEngine(
            clock = { LocalDateTime.of(2026, 12, 8, 6, 59).atZone(zone).toInstant().toEpochMilli() },
            zoneId = zone,
        )
        assertEquals(
            DecisionAction.SILENCE,
            LocalDecisionService(ruleEngine = tuesdayEarly).decide(envelope(), rules).action,
        )

        // 07:00 是结束边界（不含）；周二 23:30 的开始日不是周一
        val tuesdayAtEnd = RuleEngine(
            clock = { LocalDateTime.of(2026, 12, 8, 7, 0).atZone(zone).toInstant().toEpochMilli() },
            zoneId = zone,
        )
        assertEquals(
            DecisionAction.PROTECT,
            LocalDecisionService(ruleEngine = tuesdayAtEnd).decide(envelope(), rules).action,
        )
        val tuesdayLate = RuleEngine(
            clock = { LocalDateTime.of(2026, 12, 8, 23, 30).atZone(zone).toInstant().toEpochMilli() },
            zoneId = zone,
        )
        assertEquals(
            DecisionAction.PROTECT,
            LocalDecisionService(ruleEngine = tuesdayLate).decide(envelope(), rules).action,
        )
    }

    @Test
    fun `otp notification cannot be silenced by a local rule`() {
        val result = serviceAt(12, 0).decide(
            envelope(category = NotificationCategory.OTP),
            listOf(rule("otp-silence", DecisionAction.SILENCE, categories = setOf(NotificationCategory.OTP))),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.HIGH, result.risk)
    }

    @Test
    fun `finance notification cannot be archived by a local rule`() {
        val result = serviceAt(12, 0).decide(
            envelope(category = NotificationCategory.FINANCE),
            listOf(rule("finance-archive", DecisionAction.ARCHIVE, categories = setOf(NotificationCategory.FINANCE))),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("FINANCE_PROTECTED", result.reasonCode)
        assertEquals(RiskLevel.CRITICAL, result.risk)
    }

    @Test
    fun `blank fields block a matching rule`() {
        val result = serviceAt(12, 0).decide(
            envelope(title = "", content = ""),
            listOf(rule("match", DecisionAction.SILENCE)),
        )

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("FIELDS_MISSING_PROTECTED", result.reasonCode)
    }
}
