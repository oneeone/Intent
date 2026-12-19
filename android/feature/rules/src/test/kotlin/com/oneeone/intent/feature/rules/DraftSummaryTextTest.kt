package com.oneeone.intent.feature.rules

import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 确认草稿页上「生效时段」和「例外」的文字口径。
 *
 * 这两块以前只在草案里藏着、界面上看不到，D 的编译接口把 timeWindow 与 exceptions 补回来以后，
 * 用户必须能在确认前看懂模型到底说了什么，所以展示文案单独测，避免改动时说不清。
 */
class DraftSummaryTextTest {

    @Test
    fun `时间输入接受两位时分`() {
        assertEquals(480, parseMinute("08:00"))
        assertEquals(1439, parseMinute("23:59"))
        assertEquals(0, parseMinute("00:00"))
    }

    @Test
    fun `时间输入格式不对时返回 null`() {
        assertNull(parseMinute(""))
        assertNull(parseMinute("8"))
        assertNull(parseMinute("8:0"))
        assertNull(parseMinute("24:00"))
        assertNull(parseMinute("08:60"))
        assertNull(parseMinute("八点"))
    }

    @Test
    fun `不限星期时说每天`() {
        val window = TimeWindow(startMinute = 23 * 60, endMinute = 7 * 60)
        assertEquals("每天 23:00-07:00", timeWindowSummary(window))
    }

    @Test
    fun `七个星期都选时也说每天`() {
        val window = TimeWindow(
            startMinute = 8 * 60,
            endMinute = 22 * 60,
            days = DayOfWeek.entries.toSet(),
        )
        assertEquals("每天 08:00-22:00", timeWindowSummary(window))
    }

    @Test
    fun `连续星期说成区间`() {
        val window = TimeWindow(
            startMinute = 9 * 60,
            endMinute = 18 * 60,
            days = setOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            ),
        )
        assertEquals("周一至周五 09:00-18:00", timeWindowSummary(window))
    }

    @Test
    fun `跳着的星期逐个列出`() {
        val window = TimeWindow(
            startMinute = 8 * 60,
            endMinute = 9 * 60,
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
        )
        assertEquals("周一、周三 08:00-09:00", timeWindowSummary(window))
    }

    @Test
    fun `只有两天且相邻时不写成区间`() {
        val window = TimeWindow(
            startMinute = 8 * 60,
            endMinute = 9 * 60,
            days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
        )
        assertEquals("周六、周日 08:00-09:00", timeWindowSummary(window))
    }

    @Test
    fun `没有例外时不显示内容`() {
        assertEquals("", exceptionsSummary(RuleExceptions()))
    }

    @Test
    fun `例外按应用关键词分类分别说明`() {
        val exceptions = RuleExceptions(
            packageNames = setOf("com.tencent.mm", "com.tencent.mobileqq"),
            keywords = setOf("验证码", "取件码"),
            categories = setOf(NotificationCategory.OTP),
        )
        assertEquals(
            "排除 2 个应用；排除关键词 验证码、取件码；排除 1 个分类",
            exceptionsSummary(exceptions),
        )
    }
}
