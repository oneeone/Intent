package com.oneeone.intent.rule

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule

class RuleEngine(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun decide(envelope: NotificationEnvelope, rules: List<Rule>): DecisionResult {
        val startedAt = clock()
        val winningRule = rules
            .asSequence()
            .filter(Rule::enabled)
            .filter { it.matches(envelope) }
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
