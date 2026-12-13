package com.oneeone.intent.data

import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    suspend fun save(record: NotificationRecord)
    suspend fun clear()
}

class InMemoryNotificationRepository(initial: List<NotificationRecord> = emptyList()) : NotificationRepository {
    private val records = MutableStateFlow(ordered(initial))
    override fun observeRecords(): Flow<List<NotificationRecord>> = records.asStateFlow()

    override suspend fun getByEventId(eventId: String): NotificationRecord? =
        records.value
            .filter { it.envelope.eventId == eventId }
            .maxByOrNull { it.decision.decidedAtEpochMillis }

    override suspend fun save(record: NotificationRecord) {
        records.value = ordered(
            records.value.filterNot { it.envelope.notificationKey == record.envelope.notificationKey } + record,
        )
    }

    override suspend fun clear() {
        records.value = emptyList()
    }

    /**
     * 与 [NotificationDao.observeAll] 的 `ORDER BY decidedAtEpochMillis DESC` 保持一致。
     *
     * [Record.decision] 的时间才是「决策时间」，派发顺序不代表它，所以不能靠插入顺序模拟。
     */
    private fun ordered(list: List<NotificationRecord>): List<NotificationRecord> =
        list.sortedByDescending { it.decision.decidedAtEpochMillis }
}
