package com.oneeone.intent.data

import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 领域对象与 [RuleEntity] 的往返映射。
 *
 * 这层测试不依赖 Android 运行时，用来锁住 timeWindow 与 exceptions 两个字段
 * 在存取过程中不丢失，避免「前端读得到、存下去就没了」的情况。
 */
class RuleEntityMappingTest {
    @Test
    fun `time window and exceptions survive round trip`() {
        val rule = Rule(
            id = "rule-night",
            name = "工作日晚间娱乐通知静默",
            packageNames = setOf("com.example.news", "com.example.video"),
            keywords = setOf("推荐", "热点"),
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.SILENCE,
            priority = 60,
            version = 3,
            timeWindow = TimeWindow(
                startMinute = 1320,
                endMinute = 420,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            ),
            exceptions = RuleExceptions(
                packageNames = setOf("com.example.chat"),
                keywords = setOf("转账"),
                categories = setOf(NotificationCategory.OTP, NotificationCategory.FINANCE),
                titleKeywords = setOf("妈妈", "爸爸"),
            ),
        )

        val restored = rule.toEntity().toDomain()

        assertEquals(rule, restored)
        assertEquals(1320, restored.timeWindow?.startMinute)
        assertEquals(420, restored.timeWindow?.endMinute)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), restored.timeWindow?.days)
        assertEquals(rule.exceptions, restored.exceptions)
    }

    @Test
    fun `rule without time window or exceptions keeps defaults`() {
        val rule = Rule(
            id = "rule-plain",
            name = "朴素规则",
            categories = setOf(NotificationCategory.LOGISTICS),
            action = DecisionAction.ALERT,
        )

        val entity = rule.toEntity()
        assertNull(entity.timeWindowStartMinute)
        assertNull(entity.timeWindowEndMinute)
        assertEquals("", entity.timeWindowDaysCsv)
        assertEquals("", entity.exceptionTitleKeywordsCsv)

        val restored = entity.toDomain()
        assertNull(restored.timeWindow)
        assertEquals(RuleExceptions(), restored.exceptions)
        assertEquals(rule, restored)
    }

    @Test
    fun `time window without days survives as every day`() {
        val rule = Rule(
            id = "rule-daily",
            name = "每天九点到十八点",
            packageNames = setOf("com.example.delivery"),
            action = DecisionAction.ALERT,
            timeWindow = TimeWindow(startMinute = 540, endMinute = 1080),
        )

        val restored = rule.toEntity().toDomain()

        assertEquals(540, restored.timeWindow?.startMinute)
        assertEquals(1080, restored.timeWindow?.endMinute)
        assertEquals(emptySet<DayOfWeek>(), restored.timeWindow?.days)
    }

    @Test
    fun `equal start and end minutes read back as no time window`() {
        // 存量数据里的异常组合不应让整条规则读不出来
        val entity = RuleEntity(
            id = "rule-legacy",
            name = "历史数据",
            enabled = true,
            packageNamesCsv = "com.example.delivery",
            keywordsCsv = "",
            categoriesCsv = "",
            action = "ALERT",
            priority = 50,
            version = 1,
            timeWindowStartMinute = 600,
            timeWindowEndMinute = 600,
        )

        assertNull(entity.toDomain().timeWindow)
    }
}
