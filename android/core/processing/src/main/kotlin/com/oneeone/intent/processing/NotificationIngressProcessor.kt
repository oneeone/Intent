package com.oneeone.intent.processing

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.decision.LocalDecisionService
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 真实通知进入本地决策链路的唯一入口。
 *
 * 同一 [NotificationEnvelope.notificationKey] 只处理一次：先查内存中的近期键，再查 Repository
 * 已保存记录，因此处理器或进程重建后仍能识别重复通知。互斥区只保护“检查并占用键”和缓存维护，
 * 不包住规则判断与仓储写入，不同通知可以并行处理。保存失败会撤销占用，使下一次回调可以重试。
 */
class NotificationIngressProcessor(
    private val notificationRepository: NotificationRepository,
    private val rulesProvider: suspend () -> List<Rule>,
    private val decide: (NotificationEnvelope, List<Rule>) -> DecisionResult = LocalDecisionService()::decide,
    private val maxRecentKeys: Int = DEFAULT_MAX_RECENT_KEYS,
) {
    private val mutex = Mutex()
    private val recentKeys = LinkedHashSet<String>()

    init {
        require(maxRecentKeys > 0) { "maxRecentKeys must be positive" }
    }

    suspend fun process(envelope: NotificationEnvelope): IngressProcessingResult {
        val notificationKey = envelope.notificationKey
        if (isAlreadyProcessed(notificationKey) || !reserve(notificationKey)) {
            return IngressProcessingResult.Duplicate(notificationKey)
        }

        return try {
            val decision = decide(envelope, rulesProvider())
            val record = NotificationRecord(envelope, decision)
            notificationRepository.save(record)
            mutex.withLock { trimRecentKeys() }
            IngressProcessingResult.Processed(record)
        } catch (error: Throwable) {
            mutex.withLock { recentKeys -= notificationKey }
            throw error
        }
    }

    private suspend fun isAlreadyProcessed(notificationKey: String): Boolean {
        if (mutex.withLock { notificationKey in recentKeys }) return true

        val persisted = notificationRepository.observeRecords().first().any {
            it.envelope.notificationKey == notificationKey
        }
        if (persisted) {
            mutex.withLock {
                recentKeys += notificationKey
                trimRecentKeys()
            }
        }
        return persisted
    }

    private suspend fun reserve(notificationKey: String): Boolean = mutex.withLock {
        if (notificationKey in recentKeys) return@withLock false
        recentKeys += notificationKey
        true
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
