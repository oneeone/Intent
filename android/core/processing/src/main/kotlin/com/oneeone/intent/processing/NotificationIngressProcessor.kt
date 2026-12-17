package com.oneeone.intent.processing

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.decision.LocalDecisionService
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 真实通知进入本地决策链路的唯一入口。
 *
 * 同一 [NotificationEnvelope.notificationKey] 先占用处理权，再检查 Repository 已保存记录。
 * 正在处理的键独立于有上限的近期缓存，其他通知完成时也不会淘汰它。不同键仍可并行判断和写入，
 * 保存失败或取消时释放占用，使后续回调可以重试。
 */
class NotificationIngressProcessor(
    private val notificationRepository: NotificationRepository,
    private val rulesProvider: suspend () -> List<Rule>,
    private val decide: (NotificationEnvelope, List<Rule>) -> DecisionResult = LocalDecisionService()::decide,
    private val maxRecentKeys: Int = DEFAULT_MAX_RECENT_KEYS,
) {
    private val mutex = Mutex()
    private val recentKeys = LinkedHashSet<String>()
    private val inFlightKeys = mutableSetOf<String>()

    init {
        require(maxRecentKeys > 0) { "maxRecentKeys must be positive" }
    }

    suspend fun process(envelope: NotificationEnvelope): IngressProcessingResult {
        val notificationKey = envelope.notificationKey
        if (!reserve(notificationKey)) {
            return IngressProcessingResult.Duplicate(notificationKey)
        }

        var persisted = false
        return try {
            persisted = notificationRepository.observeRecords().first().any {
                it.envelope.notificationKey == notificationKey
            }
            if (persisted) return IngressProcessingResult.Duplicate(notificationKey)

            val decision = decide(envelope, rulesProvider())
            val record = NotificationRecord(envelope, decision)
            notificationRepository.save(record)
            persisted = true
            IngressProcessingResult.Processed(record)
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    inFlightKeys -= notificationKey
                    if (persisted) {
                        recentKeys += notificationKey
                        trimRecentKeys()
                    }
                }
            }
        }
    }

    private suspend fun reserve(notificationKey: String): Boolean = mutex.withLock {
        notificationKey !in recentKeys && inFlightKeys.add(notificationKey)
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
