package com.oneeone.intent.system

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import kotlinx.coroutines.CancellationException

enum class DecisionExecutionStatus { PUBLISHED, SKIPPED, UNSUPPORTED, FAILED }

data class DecisionExecutionResult(
    val eventId: String,
    val action: DecisionAction,
    val source: DecisionSource,
    val status: DecisionExecutionStatus,
    val finishedAtEpochMillis: Long,
    val reason: String? = null,
)

/** Only counts and a local date may be rendered in a digest alert. */
data class DigestSummary(val count: Int, val apps: Int, val previousDate: java.time.LocalDate? = null) {
    val title = if (previousDate == null) "今日收纳摘要" else "$previousDate 收纳摘要"
    val content = (previousDate?.toString() ?: "今天") + "收纳 $count 条通知，来自 $apps 个应用。"
}

/** Applies the final local decision after the original notification has been received. */
class DecisionActionExecutor(private val platform: PlatformCapability) {
    suspend fun execute(
        notificationKey: String,
        decision: DecisionResult,
        digest: DigestSummary? = null,
    ): DecisionExecutionResult {
        fun result(status: DecisionExecutionStatus, reason: String? = null) = DecisionExecutionResult(
            eventId = decision.eventId,
            action = decision.action,
            source = decision.source,
            status = status,
            finishedAtEpochMillis = System.currentTimeMillis(),
            reason = reason,
        )

        val title = when (decision.action) {
            DecisionAction.PROTECT -> "Intent · 重要通知"
            DecisionAction.ALERT -> digest?.title ?: "Intent · 通知提醒"
            DecisionAction.SILENCE,
            DecisionAction.ARCHIVE,
            DecisionAction.DEFER -> return result(DecisionExecutionStatus.SKIPPED, "此决策无需即时代理提醒")
        }

        return try {
            platform.refreshHealth()
            val health = platform.healthState.value
            when {
                !health.notificationAccessGranted ->
                    result(DecisionExecutionStatus.SKIPPED, "通知访问权限不可用")
                !health.listenerConnected ->
                    result(DecisionExecutionStatus.SKIPPED, "通知监听服务尚未连接")
                !platform.protectionEnabled.value ->
                    result(DecisionExecutionStatus.SKIPPED, "保护已暂停")
                !health.notificationPostingGranted ->
                    result(DecisionExecutionStatus.FAILED, "通知发送权限不可用")
                !health.proxyAlertAvailable ->
                    result(DecisionExecutionStatus.UNSUPPORTED, "当前环境无法发布代理提醒")
                else -> when (val publication = platform.publishProxyAlert(
                    ProxyAlertRequest(
                        notificationId = notificationKey.hashCode(),
                        title = title,
                        content = digest?.content ?: "请查看原应用通知。",
                        notificationTag = notificationKey,
                    ),
                )) {
                    CapabilityResult.Success -> result(DecisionExecutionStatus.PUBLISHED)
                    is CapabilityResult.Failure -> result(DecisionExecutionStatus.FAILED, publication.reason)
                    is CapabilityResult.Unsupported -> result(DecisionExecutionStatus.UNSUPPORTED, publication.reason)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            result(DecisionExecutionStatus.FAILED, "代理提醒执行失败")
        }
    }
}
