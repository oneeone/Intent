package com.oneeone.intent

import com.oneeone.intent.data.NotificationRepository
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
import com.oneeone.intent.processing.NotificationIngressProcessor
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
    internal fun ingress(
        notifications: NotificationRepository,
        rulesProvider: suspend () -> List<Rule>,
        cloudEnabled: () -> Boolean,
    ) = NotificationIngressProcessor(
        notificationRepository = notifications,
        rulesProvider = rulesProvider,
        decide = { envelope, rules -> decide(envelope, rules, cloudEnabled()) },
    )

    suspend fun decide(
        envelope: NotificationEnvelope,
        rules: List<Rule>,
        cloudEnabled: Boolean,
    ): DecisionResult {
        if (!cloudEnabled) return decision.decide(envelope, rules, suggestion = null)

        return decision.decide(envelope, rules, classify(envelope))
    }

    internal suspend fun classify(envelope: NotificationEnvelope): CloudClassificationOutcome {
        val startedAt = nanoTime()
        val result = try {
            gateway.classify(envelope)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return when (result) {
            is CloudResult.Success -> CloudClassificationOutcome.Suggested(
                suggestion = result.value.toCloudSuggestion(),
                latencyMillis = ((nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(0L),
            )
            is CloudResult.Failure -> CloudClassificationOutcome.Failed(result.code)
            null -> CloudClassificationOutcome.Failed("NETWORK_UNREACHABLE")
        }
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

/** 确认草稿落库的结果；只有 [Saved] 才允许调用方追加自定义项并清理草稿。 */
internal sealed interface ConfirmedDraftSaveResult {
    data class Saved(val rule: Rule) : ConfirmedDraftSaveResult
    data class Rejected(val message: String) : ConfirmedDraftSaveResult
    data class Failed(val message: String) : ConfirmedDraftSaveResult
}

/**
 * 确认页保存的提交顺序：先过确认门并写入规则，**成功之后**才执行 [onCommitted]。
 *
 * 草稿被确认门拒绝或仓储写入失败时不会调用 [onCommitted]，因此调用方不会提前新增
 * 「自定义」记录、清掉 `draftFromAssistant` 或丢弃页面上的草稿。
 */
internal class ConfirmedDraftCommitter(
    private val saveRule: suspend (Rule) -> Unit,
) {
    suspend fun commit(
        draft: RuleDraft,
        id: String,
        customEntry: CustomEntry?,
        onCommitted: suspend (CustomEntry?) -> Unit = {},
    ): ConfirmedDraftSaveResult {
        val rule = try {
            assembleConfirmedRule(draft, id)
        } catch (_: IllegalArgumentException) {
            return ConfirmedDraftSaveResult.Rejected("草稿未通过确认校验，规则没有保存，请重新生成草稿。")
        }

        try {
            saveRule(rule)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return ConfirmedDraftSaveResult.Failed("规则保存失败，草稿已保留，请重试。")
        }

        onCommitted(customEntry)
        return ConfirmedDraftSaveResult.Saved(rule)
    }
}
