package com.oneeone.intent.decision

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.safety.RiskGuard

/**
 * 云端分类建议，字段与 D 的 classify 响应一一对应。
 *
 * 建议本身不携带 eventId：它描述的是「这类通知该怎么处理」的判断，最终挂到哪条事件上由本地决定。
 */
data class CloudSuggestion(
    val category: NotificationCategory,
    val risk: RiskLevel,
    val confidence: ConfidenceLevel,
    val suggestedAction: DecisionAction,
    val reasonCode: String,
)

/**
 * 云端建议进入本地裁决的入口。
 *
 * 本地规则命中时以规则为准，云端建议不覆盖；没有规则命中时才把云端建议当候选，
 * 且候选仍要过 [RiskGuard]。云端失败（[suggestion] 为 null）时维持本地默认保护，
 * 不改变 [LocalDecisionService] 给出的任何结论。
 *
 * 本地裁决那一层已经过了一次安全层，这里只对云端候选再套一次，不会重复改写本地结果。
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
            latencyMillis = local.latencyMillis,
        )
        return riskGuard.apply(envelope, candidate)
    }
}

/**
 * 用户确认云端规则草稿之后，在本地把草稿组装成 [Rule]。
 *
 * `id` 与 `version` 一律本地生成，模型给不出也不该给出；草稿必须带
 * `requiresConfirmation = true`，没经过用户确认的草稿进不来。
 */
object RuleDraftAssembler {

    fun assemble(
        draft: RuleDraft,
        id: String,
        version: Int = 1,
        enabled: Boolean = true,
    ): Rule {
        require(draft.requiresConfirmation) {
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
