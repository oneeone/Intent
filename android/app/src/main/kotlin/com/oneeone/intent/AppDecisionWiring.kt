package com.oneeone.intent

import com.oneeone.intent.decision.CloudClassificationOutcome
import com.oneeone.intent.decision.CloudSuggestionDecision
import com.oneeone.intent.decision.RuleDraftAssembler
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.toCloudSuggestion
import kotlinx.coroutines.CancellationException

/**
 * 应用层到 B 侧云端建议裁决的唯一适配入口。
 *
 * 云端只负责给建议：成功带耗时转成 Suggested，失败码原样转成 Failed；调用抛异常时按
 * NETWORK_UNREACHABLE 回退。是否采纳、保护如何抬升、耗时怎么记录都由
 * [CloudSuggestionDecision] 决定，调用方不自行拼 DecisionResult。
 */
class CloudSuggestionRouter(
    private val gateway: CloudGateway,
    private val decision: CloudSuggestionDecision = CloudSuggestionDecision(),
    private val nanoTime: () -> Long = { System.nanoTime() },
) {
    suspend fun decide(
        envelope: NotificationEnvelope,
        rules: List<Rule>,
        cloudEnabled: Boolean,
    ): DecisionResult {
        if (!cloudEnabled) return decision.decide(envelope, rules, suggestion = null)

        val startedAt = nanoTime()
        val result = try {
            gateway.classify(envelope)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val outcome = when (result) {
            is CloudResult.Success -> CloudClassificationOutcome.Suggested(
                suggestion = result.value.toCloudSuggestion(),
                latencyMillis = ((nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(0L),
            )
            is CloudResult.Failure -> CloudClassificationOutcome.Failed(result.code)
            null -> CloudClassificationOutcome.Failed("NETWORK_UNREACHABLE")
        }
        return decision.decide(envelope, rules, outcome)
    }
}

/**
 * 确认页按「保存」后把草稿组装成可落库的规则。
 *
 * 仅由 [MainViewModel.saveDraft]（确认按钮回调）调用，因此显式提供 confirmedByUser=true；
 * requiresConfirmation=false 的草稿仍会被 RuleDraftAssembler 拒绝。
 */
internal fun assembleConfirmedRule(draft: RuleDraft, id: String): Rule =
    RuleDraftAssembler.assemble(
        draft = draft,
        id = id,
        version = 1,
        enabled = true,
        confirmedByUser = true,
    )
