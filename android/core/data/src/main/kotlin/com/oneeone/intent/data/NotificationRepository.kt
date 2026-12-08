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
    private val records = MutableStateFlow(initial)
    override fun observeRecords(): Flow<List<NotificationRecord>> = records.asStateFlow()

    override suspend fun getByEventId(eventId: String): NotificationRecord? =
        records.value.firstOrNull { it.envelope.eventId == eventId }

    override suspend fun save(record: NotificationRecord) {
        records.value = listOf(record) + records.value.filterNot {
            it.envelope.notificationKey == record.envelope.notificationKey
        }
    }

    override suspend fun clear() {
        records.value = emptyList()
    }
}
