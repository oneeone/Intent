package com.oneeone.intent.decision

import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.rule.RuleEngine
import com.oneeone.intent.safety.RiskGuard

/**
 * 本地裁决入口：规则引擎给出候选结论，安全层按高风险与字段缺失兜底。
 *
 * 这两层必须串起来看才有意义。单独测 [RuleEngine] 只能证明「命中哪条规则」，
 * 单独测 [RiskGuard] 只能证明「给定结论会被抬高成什么」，而产品行为是两者的组合：
 * 一条促销归档规则遇到验证码通知时，最终必须是 PROTECT，而不是 ARCHIVE。
 *
 * 排序、例外、时间窗的判定留在 [RuleEngine]；风险与字段的安全策略留在 [RiskGuard]。
 * 本类只做编排，不新增判定规则。
 */
class LocalDecisionService(
    private val ruleEngine: RuleEngine = RuleEngine(),
    private val riskGuard: RiskGuard = RiskGuard(),
) {
    fun decide(envelope: NotificationEnvelope, rules: List<Rule>): DecisionResult =
        riskGuard.apply(envelope, ruleEngine.decide(envelope, rules))
}
