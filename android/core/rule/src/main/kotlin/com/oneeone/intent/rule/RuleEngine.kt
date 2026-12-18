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
                reasonCode = NO_RULE_PROTECTED,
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
                reasonCode = winningRule.reasonCode(),
                matchedRuleId = winningRule.id,
                decidedAtEpochMillis = decidedAt,
                latencyMillis = (decidedAt - startedAt).coerceAtLeast(0),
            )
        }
    }

    /**
     * 逐条给出规则的命中结论，用于回答「为什么是这条规则、其他几条为什么没中」。
     *
     * 返回顺序与 [decide] 的取舍顺序一致（priority 降序、version 降序、id 升序），
     * 因此结果里第一个 [RuleMatchReason.HIT] 就是 [decide] 实际选中的那条。
     * 停用的规则也会返回并标记 [RuleMatchReason.DISABLED]，便于解释「我建了规则却没生效」。
     *
     * 这是只读查询，不写 [DecisionResult]。IF-03 已冻结，解释信息不进决策结果字段。
     */
    fun explain(envelope: NotificationEnvelope, rules: List<Rule>): List<RuleMatch> {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(clock()), zoneId)
        val nowMinute = now.hour * 60 + now.minute
        val today = DayOfWeek.valueOf(now.dayOfWeek.name)

        return rules
            .sortedWith(compareByDescending<Rule> { it.priority }.thenByDescending { it.version }.thenBy { it.id })
            .map { rule ->
                val reason = when {
                    !rule.enabled -> RuleMatchReason.DISABLED
                    rule.exceptions.hits(envelope) -> RuleMatchReason.EXCEPTION_BLOCKED
                    !rule.isActiveAt(nowMinute, today) -> RuleMatchReason.OUT_OF_TIME_WINDOW
                    !rule.matches(envelope) -> RuleMatchReason.CONDITION_NOT_MET
                    else -> RuleMatchReason.HIT
                }
                RuleMatch(ruleId = rule.id, ruleName = rule.name, reason = reason)
            }
    }

    /**
     * 命中规则时给出的原因码。
     *
     * 带时间窗的规则单独标出，便于后续排查「为什么这条通知在白天没被收纳」；
     * 有例外条件的规则也单独标出，因为它的生效范围比普通规则窄，
     * 冲突解释需要区分「整条规则都没命中」和「只有例外那部分没命中」。
     * 两者同时存在时按时间窗归类，时间窗是更外层的门。
     */
    private fun Rule.reasonCode(): String = when {
        timeWindow != null -> RULE_TIME_WINDOW
        !exceptions.isEmpty -> RULE_WITH_EXCEPTIONS
        else -> RULE_MATCHED
    }

    companion object {
        const val RULE_MATCHED = "LOCAL_RULE_MATCHED"
        const val RULE_TIME_WINDOW = "LOCAL_RULE_TIME_WINDOW"
        const val RULE_WITH_EXCEPTIONS = "LOCAL_RULE_WITH_EXCEPTIONS"
        const val NO_RULE_PROTECTED = "NO_RULE_PROTECTED"
    }

    /**
     * 时间窗判定。
     *
     * 跨午夜时结束点落在同日 00:00 之后，例如 22:00 至次日 07:00 记作 1320 到 420，
     * 命中 1320..1439 与 0..419 两段。不跨午夜时左闭右开，避免相邻时间窗首尾重叠。
     *
     * `days` 表示时间窗开始那一天：跨午夜窗口的后半天（nowMinute < endMinute）按前一天
     * 判定，所以 days = [FRIDAY] 的 22:00–07:00 覆盖周五 22:00 到周六 06:59。
     */
    private fun Rule.isActiveAt(nowMinute: Int, today: DayOfWeek): Boolean {
        val window = timeWindow ?: return true
        if (!window.coversMinute(nowMinute)) return false
        if (window.days.isEmpty()) return true
        val windowDay = if (window.crossesMidnight && nowMinute < window.endMinute) {
            today.previous()
        } else {
            today
        }
        return windowDay in window.days
    }

    private fun DayOfWeek.previous(): DayOfWeek {
        val days = DayOfWeek.values()
        return days[(ordinal + days.size - 1) % days.size]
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

/**
 * 一条规则在单次判定中的结论。只服务于解释与排查，不进入 IF-03 的 DecisionResult。
 */
data class RuleMatch(
    val ruleId: String,
    val ruleName: String,
    val reason: RuleMatchReason,
) {
    val matched: Boolean get() = reason == RuleMatchReason.HIT
}

/**
 * 规则的落选原因。顺序即判定顺序：停用、例外、时间窗、普通条件，最后才是命中。
 */
enum class RuleMatchReason {
    /** 命中，且优先级最高，会被 [RuleEngine.decide] 选中。 */
    HIT,

    /** 例外条件命中，整条规则不生效。 */
    EXCEPTION_BLOCKED,

    /** 当前时刻不在时间窗内。 */
    OUT_OF_TIME_WINDOW,

    /** 包名、类别、关键词没有同时满足，或三者全空。 */
    CONDITION_NOT_MET,

    /** 规则被停用。 */
    DISABLED,
}
