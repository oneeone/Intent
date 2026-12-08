package com.oneeone.intent.rule

import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RuleEngineTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private val envelope = NotificationEnvelope(
        eventId = "event-1",
        notificationKey = "key-1",
        packageName = "com.example.delivery",
        postedAtEpochMillis = 1,
        title = "包裹已到站",
        content = "请准备取件",
        categoryHint = NotificationCategory.LOGISTICS,
    )

    /** 把固定时刻换成毫秒，供 clock 注入。 */
    private fun at(hour: Int, minute: Int, day: Int = 7): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun engineAt(hour: Int, minute: Int, day: Int = 7) = RuleEngine({ at(hour, minute, day) }, zone)

    @Test
    fun `highest priority matching rule wins`() {
        val result = RuleEngine(clock = { 100 }, zoneId = zone).decide(
            envelope,
            listOf(
                Rule("low", "低优先级", categories = setOf(NotificationCategory.LOGISTICS), action = DecisionAction.ARCHIVE, priority = 20),
                Rule("high", "高优先级", keywords = setOf("取件"), action = DecisionAction.ALERT, priority = 80),
            ),
        )

        assertEquals("high", result.matchedRuleId)
        assertEquals(DecisionAction.ALERT, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
    }

    @Test
    fun `no match defaults to protect`() {
        val result = RuleEngine(clock = { 100 }, zoneId = zone).decide(envelope, emptyList())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    // region 时间窗

    @Test
    fun `time window inside hits`() {
        val rule = Rule(
            "night",
            "夜间静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            timeWindow = TimeWindow(startMinute = 22 * 60, endMinute = 23 * 60),
        )

        val result = engineAt(22, 30).decide(envelope, listOf(rule))

        assertEquals("night", result.matchedRuleId)
        assertEquals(DecisionAction.SILENCE, result.action)
    }

    @Test
    fun `time window outside skips the rule`() {
        val rule = Rule(
            "night",
            "夜间静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            timeWindow = TimeWindow(startMinute = 22 * 60, endMinute = 23 * 60),
        )

        val result = engineAt(12, 0).decide(envelope, listOf(rule))

        assertNull(result.matchedRuleId)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `cross midnight window covers both sides`() {
        val rule = Rule(
            "cross",
            "跨午夜静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            timeWindow = TimeWindow(startMinute = 22 * 60, endMinute = 7 * 60),
        )

        assertEquals("cross", engineAt(2, 0).decide(envelope, listOf(rule)).matchedRuleId)
        assertEquals("cross", engineAt(23, 59).decide(envelope, listOf(rule)).matchedRuleId)
        assertNull(engineAt(12, 0).decide(envelope, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `empty days means every day`() {
        val rule = Rule(
            "always",
            "每天都生效",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(startMinute = 9 * 60, endMinute = 18 * 60),
        )

        // 2026-12-07 是周一，2026-12-13 是周日
        assertEquals("always", engineAt(10, 0, day = 7).decide(envelope, listOf(rule)).matchedRuleId)
        assertEquals("always", engineAt(10, 0, day = 13).decide(envelope, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `days filter only allows listed weekdays`() {
        val rule = Rule(
            "workday",
            "仅工作日",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(
                startMinute = 9 * 60,
                endMinute = 18 * 60,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
            ),
        )

        // 2026-12-07 周一 / 2026-12-13 周日
        assertEquals("workday", engineAt(10, 0, day = 7).decide(envelope, listOf(rule)).matchedRuleId)
        assertNull(engineAt(10, 0, day = 13).decide(envelope, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `window start is inclusive and end is exclusive`() {
        val rule = Rule(
            "edge",
            "边界测试",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(startMinute = 9 * 60, endMinute = 18 * 60),
        )

        assertEquals("edge", engineAt(9, 0).decide(envelope, listOf(rule)).matchedRuleId)
        assertNull(engineAt(18, 0).decide(envelope, listOf(rule)).matchedRuleId)
    }

    // endregion

    // region 例外条件

    @Test
    fun `exception package name excludes the rule`() {
        val rule = Rule(
            "silence",
            "促销静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            exceptions = RuleExceptions(packageNames = setOf("com.example.delivery")),
        )

        val result = engineAt(12, 0).decide(envelope, listOf(rule))

        assertNull(result.matchedRuleId)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }

    @Test
    fun `exception keyword excludes the rule`() {
        val rule = Rule(
            "silence",
            "促销静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            exceptions = RuleExceptions(keywords = setOf("取件")),
        )

        assertNull(engineAt(12, 0).decide(envelope, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `exception title keyword excludes the rule`() {
        val familyMessage = NotificationEnvelope(
            eventId = "event-family",
            notificationKey = "key-family",
            packageName = "com.example.chat",
            postedAtEpochMillis = 1,
            title = "妈妈：今晚回来吃饭吗",
            content = "好的",
            categoryHint = NotificationCategory.HUMAN_MESSAGE,
        )
        val rule = Rule(
            "night-chat",
            "夜间聊天静默",
            packageNames = setOf("com.example.chat"),
            action = DecisionAction.SILENCE,
            exceptions = RuleExceptions(titleKeywords = setOf("妈妈")),
        )

        assertNull(engineAt(23, 0).decide(familyMessage, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `exception beats higher priority rule ordering`() {
        val excluded = Rule(
            "high-but-excluded",
            "高优先级但被排除",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            priority = 95,
            exceptions = RuleExceptions(keywords = setOf("取件")),
        )
        val fallback = Rule(
            "low-fallback",
            "低优先级兜底",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            priority = 10,
        )

        val result = engineAt(12, 0).decide(envelope, listOf(excluded, fallback))

        assertEquals("low-fallback", result.matchedRuleId)
        assertEquals(DecisionAction.ALERT, result.action)
    }

    @Test
    fun `exception category excludes the rule`() {
        val rule = Rule(
            "silence",
            "物流静默",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            exceptions = RuleExceptions(categories = setOf(NotificationCategory.LOGISTICS)),
        )

        assertNull(engineAt(12, 0).decide(envelope, listOf(rule)).matchedRuleId)
    }

    // endregion
}
