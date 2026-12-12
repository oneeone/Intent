package com.oneeone.intent.processing

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.rule.RuleEngine
import com.oneeone.intent.safety.RiskGuard
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 真实通知进入本地决策链路的唯一入口。
 *
 * 同一 [NotificationEnvelope.notificationKey] 在最近窗口内只处理一次。去重检查、规则判断、
 * 安全保护和保存处于同一个互斥区，避免监听服务短时间重复回调时并发穿透。保存失败会撤销
 * 去重标记，使同一通知可以在下一次回调中重试，而不是永久丢失。
 */
class NotificationIngressProcessor(
    private val notificationRepository: NotificationRepository,
    private val rulesProvider: () -> List<Rule>,
    private val decide: (NotificationEnvelope, List<Rule>) -> DecisionResult = RuleEngine()::decide,
    private val applySafety: (NotificationEnvelope, DecisionResult) -> DecisionResult = RiskGuard()::apply,
    private val maxRecentKeys: Int = DEFAULT_MAX_RECENT_KEYS,
) {
    private val mutex = Mutex()
    private val recentKeys = LinkedHashSet<String>()

    init {
        require(maxRecentKeys > 0) { "maxRecentKeys must be positive" }
    }

    suspend fun process(envelope: NotificationEnvelope): IngressProcessingResult = mutex.withLock {
        if (envelope.notificationKey in recentKeys) {
            return@withLock IngressProcessingResult.Duplicate(envelope.notificationKey)
        }

        recentKeys += envelope.notificationKey
        try {
            val candidate = decide(envelope, rulesProvider())
            val decision = applySafety(envelope, candidate)
            val record = NotificationRecord(envelope, decision)
            notificationRepository.save(record)
            trimRecentKeys()
            IngressProcessingResult.Processed(record)
        } catch (error: Throwable) {
            recentKeys -= envelope.notificationKey
            throw error
        }
    }

    private fun trimRecentKeys() {
        while (recentKeys.size > maxRecentKeys) {
            val oldest = recentKeys.iterator()
            oldest.next()
            oldest.remove()
        }
    }

    companion object {
        const val DEFAULT_MAX_RECENT_KEYS = 512
    }
}

sealed interface IngressProcessingResult {
    data class Processed(val record: NotificationRecord) : IngressProcessingResult
    data class Duplicate(val notificationKey: String) : IngressProcessingResult
}
