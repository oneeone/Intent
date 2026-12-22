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
        notificationKey = "fake|test|1",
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
    fun `cross midnight window with days covers the next day early hours`() {
        val rule = Rule(
            "friday-night",
            "周五夜间促销静默",
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.SILENCE,
            timeWindow = TimeWindow(
                startMinute = 22 * 60,
                endMinute = 7 * 60,
                days = setOf(DayOfWeek.FRIDAY),
            ),
        )
        val promotion = envelope.copy(categoryHint = NotificationCategory.PROMOTION)

        // 2026-12-11 是周五：22:00 起命中，原因码标出时间窗
        val fridayLate = engineAt(23, 0, day = 11).decide(promotion, listOf(rule))
        assertEquals("friday-night", fridayLate.matchedRuleId)
        assertEquals("LOCAL_RULE_TIME_WINDOW", fridayLate.reasonCode)

        // 2026-12-12 是周六：后半天按窗口开始日（周五）判定，06:59 仍是周五这场的尾部
        assertEquals("friday-night", engineAt(3, 0, day = 12).decide(promotion, listOf(rule)).matchedRuleId)
        assertEquals("friday-night", engineAt(6, 59, day = 12).decide(promotion, listOf(rule)).matchedRuleId)

        // 07:00 是结束边界（不含），周六 23:00 的开始日不是周五，周日 03:00 也不是
        assertNull(engineAt(7, 0, day = 12).decide(promotion, listOf(rule)).matchedRuleId)
        assertNull(engineAt(23, 0, day = 12).decide(promotion, listOf(rule)).matchedRuleId)
        assertNull(engineAt(3, 0, day = 13).decide(promotion, listOf(rule)).matchedRuleId)
    }

    @Test
    fun `sunday to monday window covers monday early hours`() {
        val rule = Rule(
            "sunday-night",
            "周日夜间接管",
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.ARCHIVE,
            timeWindow = TimeWindow(
                startMinute = 22 * 60,
                endMinute = 7 * 60,
                days = setOf(DayOfWeek.SUNDAY),
            ),
        )
        val promotion = envelope.copy(categoryHint = NotificationCategory.PROMOTION)

        // 2026-12-13 是周日，23:30 命中
        assertEquals("sunday-night", engineAt(23, 30, day = 13).decide(promotion, listOf(rule)).matchedRuleId)

        // 2026-12-14 是周一，凌晨 03:00 是周日这场窗口的后半天，命中；周一 23:30 不再命中
        assertEquals("sunday-night", engineAt(3, 0, day = 14).decide(promotion, listOf(rule)).matchedRuleId)
        assertNull(engineAt(23, 30, day = 14).decide(promotion, listOf(rule)).matchedRuleId)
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
            notificationKey = "fake|test|family",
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

    // region 排序与确定性

    @Test
    fun `same priority prefers the newer version`() {
        val older = Rule(
            "rule",
            "旧版本",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ARCHIVE,
            priority = 50,
            version = 1,
        )
        val newer = older.copy(action = DecisionAction.ALERT, version = 2)

        val result = engineAt(12, 0).decide(envelope, listOf(older, newer))

        assertEquals("rule", result.matchedRuleId)
        assertEquals(DecisionAction.ALERT, result.action)
    }

    @Test
    fun `same priority and version falls back to id order`() {
        val a = Rule(
            "rule-a",
            "甲",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ARCHIVE,
            priority = 50,
        )
        val b = Rule(
            "rule-b",
            "乙",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            priority = 50,
        )

        // 输入顺序反过来，结果也必须一样
        assertEquals("rule-a", engineAt(12, 0).decide(envelope, listOf(a, b)).matchedRuleId)
        assertEquals("rule-a", engineAt(12, 0).decide(envelope, listOf(b, a)).matchedRuleId)
    }

    @Test
    fun `disabled rule never wins`() {
        val disabled = Rule(
            "disabled",
            "已停用",
            enabled = false,
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            priority = 100,
        )

        val result = engineAt(12, 0).decide(envelope, listOf(disabled))

        assertNull(result.matchedRuleId)
        assertEquals(RuleEngine.NO_RULE_PROTECTED, result.reasonCode)
    }

    // endregion

    // region 原因码

    @Test
    fun `plain rule reports the generic reason code`() {
        val rule = Rule(
            "plain",
            "朴素规则",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
        )

        assertEquals(RuleEngine.RULE_MATCHED, engineAt(12, 0).decide(envelope, listOf(rule)).reasonCode)
    }

    @Test
    fun `rule with time window reports the time window reason code`() {
        val rule = Rule(
            "timed",
            "限时规则",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(startMinute = 9 * 60, endMinute = 18 * 60),
        )

        assertEquals(RuleEngine.RULE_TIME_WINDOW, engineAt(12, 0).decide(envelope, listOf(rule)).reasonCode)
    }

    @Test
    fun `rule with exceptions reports the exception reason code`() {
        val rule = Rule(
            "narrow",
            "带例外规则",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            exceptions = RuleExceptions(titleKeywords = setOf("妈妈")),
        )

        assertEquals(RuleEngine.RULE_WITH_EXCEPTIONS, engineAt(12, 0).decide(envelope, listOf(rule)).reasonCode)
    }

    @Test
    fun `time window wins over exceptions when both present`() {
        val rule = Rule(
            "both",
            "时间窗加例外",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(startMinute = 9 * 60, endMinute = 18 * 60),
            exceptions = RuleExceptions(titleKeywords = setOf("妈妈")),
        )

        assertEquals(RuleEngine.RULE_TIME_WINDOW, engineAt(12, 0).decide(envelope, listOf(rule)).reasonCode)
    }

    @Test
    fun `explain reports the same winner as decide`() {
        val rules = listOf(
            Rule("low", "低优先级", categories = setOf(NotificationCategory.LOGISTICS), action = DecisionAction.ARCHIVE, priority = 20),
            Rule("high", "高优先级", keywords = setOf("取件"), action = DecisionAction.ALERT, priority = 80),
        )
        val engine = engineAt(12, 0)

        val matches = engine.explain(envelope, rules)

        assertEquals(listOf("high", "low"), matches.map { it.ruleId })
        assertEquals(RuleMatchReason.HIT, matches.first().reason)
        assertEquals(engine.decide(envelope, rules).matchedRuleId, matches.first { it.matched }.ruleId)
    }

    @Test
    fun `explain marks rules blocked by exceptions`() {
        val rule = Rule(
            "narrow",
            "带例外规则",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            exceptions = RuleExceptions(titleKeywords = setOf("包裹")),
        )

        val matches = engineAt(12, 0).explain(envelope, listOf(rule))

        assertEquals(RuleMatchReason.EXCEPTION_BLOCKED, matches.single().reason)
    }

    @Test
    fun `explain marks rules outside the time window`() {
        val rule = Rule(
            "night",
            "夜间规则",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.SILENCE,
            timeWindow = TimeWindow(startMinute = 22 * 60, endMinute = 23 * 60),
        )

        val matches = engineAt(12, 0).explain(envelope, listOf(rule))

        assertEquals(RuleMatchReason.OUT_OF_TIME_WINDOW, matches.single().reason)
    }

    @Test
    fun `explain marks disabled rules so the UI can explain silence`() {
        val rule = Rule(
            "off",
            "停用规则",
            enabled = false,
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ARCHIVE,
        )

        val matches = engineAt(12, 0).explain(envelope, listOf(rule))

        assertEquals(RuleMatchReason.DISABLED, matches.single().reason)
        assertEquals(false, matches.single().matched)
    }

    // endregion
}
