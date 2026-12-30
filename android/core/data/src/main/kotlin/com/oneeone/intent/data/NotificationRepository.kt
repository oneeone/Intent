package com.oneeone.intent.data

import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

data class NotificationRecord(
    val envelope: NotificationEnvelope,
    val decision: DecisionResult,
)

interface NotificationRepository {
    fun observeRecords(): Flow<List<NotificationRecord>>

    /**
     * 按事件 ID 反查单条记录，找不到返回 null。
     *
     * 与 [observeRecords] 的区别在于查询键：eventId 标识一次事件，供详情页从列表跳转后
     * 取回原始记录；notificationKey 标识一条通知，用于去重。同一通知重投时 eventId 可能
     * 变化而 notificationKey 不变，因此按 eventId 反查可能查不到已被覆盖的旧事件，
     * 这是预期行为。
     */
    suspend fun getByEventId(eventId: String): NotificationRecord?

    /**
     * 判断某个 [NotificationEnvelope.notificationKey] 是否已经落库。
     *
     * 给去重链路用：监听服务重建、进程重启后内存里的近期键已清空，只有查库才知道这条通知
     * 处理过没有。默认实现扫全量流，语义永远正确；两条正式实现覆盖成按主键的单点查询，
     * 避免每来一条通知就全表扫一遍。
     */
    suspend fun containsNotification(notificationKey: String): Boolean =
        observeRecords().first().any { it.envelope.notificationKey == notificationKey }

    suspend fun save(record: NotificationRecord)
    suspend fun clear()

    suspend fun deletePostedBefore(cutoff: Long) {
        val records = observeRecords().first()
        val kept = records.filter { it.envelope.postedAtEpochMillis >= cutoff }
        if (kept.size != records.size) {
            clear()
            kept.forEach { save(it) }
        }
    }
}

class InMemoryNotificationRepository(initial: List<NotificationRecord> = emptyList()) : NotificationRepository {
    private val records = MutableStateFlow(ordered(initial))
    override fun observeRecords(): Flow<List<NotificationRecord>> = records.asStateFlow()

    override suspend fun getByEventId(eventId: String): NotificationRecord? =
        records.value
            .filter { it.envelope.eventId == eventId }
            .maxByOrNull { it.decision.decidedAtEpochMillis }

    override suspend fun containsNotification(notificationKey: String): Boolean =
        records.value.any { it.envelope.notificationKey == notificationKey }

    override suspend fun save(record: NotificationRecord) {
        records.value = ordered(
            records.value.filterNot { it.envelope.notificationKey == record.envelope.notificationKey } + record,
        )
    }

    override suspend fun clear() {
        records.value = emptyList()
    }

    override suspend fun deletePostedBefore(cutoff: Long) {
        records.value = records.value.filter { it.envelope.postedAtEpochMillis >= cutoff }
    }

    /**
     * 与 [NotificationDao.observeAll] 的 `ORDER BY decidedAtEpochMillis DESC` 保持一致。
     *
     * [Record.decision] 的时间才是「决策时间」，派发顺序不代表它，所以不能靠插入顺序模拟。
     */
    private fun ordered(list: List<NotificationRecord>): List<NotificationRecord> =
        list.sortedByDescending { it.decision.decidedAtEpochMillis }
}
