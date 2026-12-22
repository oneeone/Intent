package com.oneeone.intent.decision

import com.oneeone.intent.model.CloudSuggestion
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.safety.RiskGuard

/**
 * 云端建议进入本地裁决的入口。
 *
 * 本地规则命中时以规则为准，云端建议不覆盖；没有规则命中时才把云端建议当候选，
 * 且候选仍要过 [RiskGuard]。云端失败（[suggestion] 为 null）时维持本地默认保护，
 * 不改变 [LocalDecisionService] 给出的任何结论。
 *
 * `RiskGuard` 只读通知本身的分类与敏感信号，不看云端建议；所以云端说「这是验证码/金融」时
 * 这里要把两端的保护信号合并后交给安全层，否则云端给个 ARCHIVE 就能绕过本地保护。
 * 合并按本地保护优先级：任一端是 OTP 就按 OTP，否则任一端是 FINANCE 就按 FINANCE。
 *
 * [cloudLatencyMillis] 是云端 classify 的耗时，由调用方传入；本地这条链不填耗时，
 * 不能再拿本地结果的值顶，否则云端候选落库后耗时永远是 0。
 */
class CloudSuggestionDecision(
    private val localDecision: LocalDecisionService = LocalDecisionService(),
    private val riskGuard: RiskGuard = RiskGuard(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun decide(
        envelope: NotificationEnvelope,
        rules: List<Rule>,
        suggestion: CloudSuggestion?,
        cloudLatencyMillis: Long = 0,
    ): DecisionResult {
        val local = localDecision.decide(envelope, rules)
        if (local.source == DecisionSource.LOCAL_RULE || suggestion == null) {
            return local
        }

        val candidate = DecisionResult(
            eventId = envelope.eventId,
            action = suggestion.suggestedAction,
            source = DecisionSource.CLOUD_SUGGESTION,
            risk = suggestion.risk,
            confidence = suggestion.confidence,
            reasonCode = suggestion.reasonCode,
            decidedAtEpochMillis = clock(),
            latencyMillis = cloudLatencyMillis,
        )
        return riskGuard.apply(envelope.withSuggestionProtection(suggestion), candidate)
    }

    /**
     * 云端这一次调用的整体结果。
     *
     * 网络层把超时、限流、服务不可用、输出非法、网络不通都归并成固定失败码
     * （`CloudResult.Failure(code)`）；[CloudClassificationOutcome.Failed] 把它们统一
     * 收口到「没有云端建议」这条路径，不产生任何云端候选，本地结论原样保留。
     */
    fun decide(
        envelope: NotificationEnvelope,
        rules: List<Rule>,
        outcome: CloudClassificationOutcome,
    ): DecisionResult = when (outcome) {
        is CloudClassificationOutcome.Failed -> decide(envelope, rules, suggestion = null)
        is CloudClassificationOutcome.Suggested -> decide(
            envelope,
            rules,
            outcome.suggestion,
            outcome.latencyMillis,
        )
    }

    /**
     * 把云端建议里的保护分类并进通知副本，供 `RiskGuard` 读取。
     *
     * 本地分类是 OTP/FINANCE 时保留本地；本地不是、云端是时按云端的来；
     * 两端都给保护时按 `RiskGuard` 的检查顺序（OTP 先于 FINANCE）。
     * 本地通知对象本身不改，只有这一次安全层判定看合并后的副本。
     */
    private fun NotificationEnvelope.withSuggestionProtection(
        suggestion: CloudSuggestion,
    ): NotificationEnvelope {
        val cloud = suggestion.category
        if (cloud != NotificationCategory.OTP && cloud != NotificationCategory.FINANCE) return this
        val merged = when {
            categoryHint == NotificationCategory.OTP || cloud == NotificationCategory.OTP -> NotificationCategory.OTP
            categoryHint == NotificationCategory.FINANCE || cloud == NotificationCategory.FINANCE -> NotificationCategory.FINANCE
            else -> return this
        }
        return if (merged == categoryHint) this else copy(categoryHint = merged)
    }
}

/**
 * 用户确认云端规则草稿之后，在本地把草稿组装成 [Rule]。
 *
 * `id` 与 `version` 一律本地生成，模型给不出也不该给出；草稿必须带
 * `requiresConfirmation = true`，没经过用户确认的草稿进不来。
 *
 * 确认门由 [confirmedByUser] 这一类显式入参来守：`requiresConfirmation` 默认就是 `true`，
 * 云端草稿不设它也能过 `require`，拿它当门等于没有门（MockCloudGateway.compileRule
 * 的草稿走默认值直接 assemble 就能落成规则）。所以确认页必须显式传 `confirmedByUser = true`。
 */
object RuleDraftAssembler {

    fun assemble(
        draft: RuleDraft,
        id: String,
        version: Int = 1,
        enabled: Boolean = true,
        confirmedByUser: Boolean,
    ): Rule {
        require(draft.requiresConfirmation && confirmedByUser) {
            "RuleDraft must be confirmed by the user before it can become a Rule"
        }
        return Rule(
            id = id,
            name = draft.name,
            enabled = enabled,
            packageNames = draft.packageNames,
            keywords = draft.keywords,
            categories = draft.categories,
            action = draft.action,
            priority = draft.priority,
            version = version,
            timeWindow = draft.timeWindow,
            exceptions = draft.exceptions,
        )
    }
}
