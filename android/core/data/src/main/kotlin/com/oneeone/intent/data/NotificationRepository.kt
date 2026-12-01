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
    suspend fun save(record: NotificationRecord)
    suspend fun clear()
}

class InMemoryNotificationRepository(initial: List<NotificationRecord> = emptyList()) : NotificationRepository {
    private val records = MutableStateFlow(initial)
    override fun observeRecords(): Flow<List<NotificationRecord>> = records.asStateFlow()

    override suspend fun save(record: NotificationRecord) {
        records.value = listOf(record) + records.value.filterNot {
            it.envelope.notificationKey == record.envelope.notificationKey
        }
    }

    override suspend fun clear() {
        records.value = emptyList()
    }
}
