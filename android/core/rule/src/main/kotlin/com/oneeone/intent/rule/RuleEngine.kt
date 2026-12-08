package com.oneeone.intent.rule

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 本地规则引擎。
 *
 * 判定顺序固定为三步，任何一步不通过该规则就被跳过：
 * 1. 例外优先：[RuleExceptions] 命中即不生效，压过普通条件。
 * 2. 时间窗：[Rule.timeWindow] 为 null 表示全天生效，[TimeWindow.days] 为空表示每天。
 * 3. 普通条件：包名、类别、关键词三者同时满足；三者全空视为不匹配。
 *
 * 时间窗按 [zoneId] 换算成当日分钟数与星期，默认跟随系统时区。
 */
class RuleEngine(
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    fun decide(envelope: NotificationEnvelope, rules: List<Rule>): DecisionResult {
        val startedAt = clock()
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAt), zoneId)
        val nowMinute = now.hour * 60 + now.minute
        val today = DayOfWeek.valueOf(now.dayOfWeek.name)

        val winningRule = rules
            .asSequence()
            .filter(Rule::enabled)
            .filter { rule ->
                !rule.exceptions.hits(envelope) &&
                    rule.isActiveAt(nowMinute, today) &&
                    rule.matches(envelope)
            }
            .sortedWith(compareByDescending<Rule> { it.priority }.thenByDescending { it.version }.thenBy { it.id })
            .firstOrNull()

        val decidedAt = clock()
        return if (winningRule == null) {
            DecisionResult(
                eventId = envelope.eventId,
                action = DecisionAction.PROTECT,
                source = DecisionSource.DEFAULT_POLICY,
                risk = RiskLevel.MEDIUM,
                confidence = ConfidenceLevel.LOW,
                reasonCode = "NO_RULE_PROTECTED",
                decidedAtEpochMillis = decidedAt,
                latencyMillis = (decidedAt - startedAt).coerceAtLeast(0),
            )
        } else {
            DecisionResult(
                eventId = envelope.eventId,
                action = winningRule.action,
                source = DecisionSource.LOCAL_RULE,
                risk = RiskLevel.LOW,
                confidence = ConfidenceLevel.HIGH,
                reasonCode = "LOCAL_RULE_MATCHED",
                matchedRuleId = winningRule.id,
                decidedAtEpochMillis = decidedAt,
                latencyMillis = (decidedAt - startedAt).coerceAtLeast(0),
            )
        }
    }

    /**
     * 时间窗判定。
     *
     * 跨午夜时结束点落在同日 00:00 之后，例如 22:00 至次日 07:00 记作 1320 到 420，
     * 命中 1320..1439 与 0..419 两段。不跨午夜时左闭右开，避免相邻时间窗首尾重叠。
     */
    private fun Rule.isActiveAt(nowMinute: Int, today: DayOfWeek): Boolean {
        val window = timeWindow ?: return true
        if (!window.coversMinute(nowMinute)) return false
        if (window.days.isEmpty()) return true
        return today in window.days
    }

    private fun TimeWindow.coversMinute(nowMinute: Int): Boolean = if (crossesMidnight) {
        nowMinute >= startMinute || nowMinute < endMinute
    } else {
        nowMinute in startMinute until endMinute
    }

    /**
     * 例外判定。命中任意一项返回 true，表示该规则被排除。
     * [RuleExceptions.keywords] 匹配标题与正文，[RuleExceptions.titleKeywords] 只匹配标题，
     * 用于「家人消息除外」这类拿不到联系人姓名但能从标题看出来的场景。
     */
    private fun RuleExceptions.hits(envelope: NotificationEnvelope): Boolean {
        if (packageNames.isNotEmpty() && envelope.packageName in packageNames) return true
        if (categories.isNotEmpty() && envelope.categoryHint in categories) return true

        if (keywords.isNotEmpty()) {
            val searchable = "${envelope.title} ${envelope.content}".lowercase()
            if (keywords.any { searchable.contains(it.lowercase()) }) return true
        }

        if (titleKeywords.isNotEmpty()) {
            val title = envelope.title.lowercase()
            if (titleKeywords.any { title.contains(it.lowercase()) }) return true
        }

        return false
    }

    private fun Rule.matches(envelope: NotificationEnvelope): Boolean {
        if (packageNames.isNotEmpty() && envelope.packageName !in packageNames) return false
        if (categories.isNotEmpty() && envelope.categoryHint !in categories) return false
        if (keywords.isNotEmpty()) {
            val searchable = "${envelope.title} ${envelope.content}".lowercase()
            if (keywords.none { searchable.contains(it.lowercase()) }) return false
        }
        return packageNames.isNotEmpty() || categories.isNotEmpty() || keywords.isNotEmpty()
    }
}
