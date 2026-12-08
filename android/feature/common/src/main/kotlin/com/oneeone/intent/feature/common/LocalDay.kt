package com.oneeone.intent.feature.common

import java.util.Calendar

/**
 * 自然日的统一口径。
 *
 * 「今天几条」「哪天归到哪一组」这类判断以前在页面和 ViewModel 里各写一套，
 * 两边的边界算法稍有出入就会对不上数，所以统一收在这里，只认本机时区。
 */
object LocalDay {

    /** 某条时间落在哪一天，格式 `2026-342`（年 + 年内第几天）。 */
    fun keyOf(epochMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    /** 是否同一天。 */
    fun isSameDay(a: Long, b: Long): Boolean {
        val left = Calendar.getInstance().apply { timeInMillis = a }
        val right = Calendar.getInstance().apply { timeInMillis = b }
        return left.get(Calendar.YEAR) == right.get(Calendar.YEAR) &&
            left.get(Calendar.DAY_OF_YEAR) == right.get(Calendar.DAY_OF_YEAR)
    }

    /** 那一天零点，用于日历选中和按天分组。 */
    fun startOf(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return Calendar.getInstance().apply {
            clear()
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
