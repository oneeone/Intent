package com.oneeone.intent.data

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.SensitiveSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * [RoomNotificationRepository] 与 [InMemoryNotificationRepository] 的行为一致性。
 *
 * 逐条对齐 `IF-06` 契约里写死的四条语义：观察流按决策时间倒序、按 notificationKey 去重、
 * 按 eventId 反查取最新、clear 清空。C 从 Fake 切到 Room 时不该看到任何差异。
 *
 * 这里的 DAO 是替身，SQL 本身由 androidTest 覆盖。
 */
class RoomNotificationRepositoryTest {

    private fun record(
        eventId: String,
        key: String,
        decidedAt: Long,
        title: String = "包裹状态更新",
    ) = NotificationRecord(
        envelope = NotificationEnvelope(
            eventId = eventId,
            notificationKey = key,
            packageName = "com.example.delivery",
            postedAtEpochMillis = 1_764_561_600_000,
            title = title,
            content = "您的包裹已到达配送站",
            categoryHint = NotificationCategory.LOGISTICS,
        ),
        decision = DecisionResult(
            eventId = eventId,
            action = DecisionAction.ARCHIVE,
            source = DecisionSource.LOCAL_RULE,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "LOCAL_RULE_MATCHED",
            decidedAtEpochMillis = decidedAt,
        ),
    )

    @Test
    fun `observeRecords sorts by decided time descending`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())

        repository.save(record("evt-old", "fake|test|1", 100))
        repository.save(record("evt-new", "fake|test|2", 300))
        repository.save(record("evt-mid", "fake|test|3", 200))

        val eventIds = repository.observeRecords().first().map { it.envelope.eventId }

        assert(eventIds == listOf("evt-new", "evt-mid", "evt-old")) { "实际顺序：$eventIds" }
    }

    @Test
    fun `save deduplicates by notification key and keeps the latest`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())

        repository.save(record("evt-1", "fake|test|1", 100, title = "旧标题"))
        repository.save(record("evt-2", "fake|test|1", 200, title = "新标题"))

        val records = repository.observeRecords().first()

        assert(records.size == 1) { "同一 notificationKey 应只留一条，实际 ${records.size} 条" }
        val kept = records.single()
        assert(kept.envelope.eventId == "evt-2") { "保留的不是最新一条：${kept.envelope.eventId}" }
        assert(kept.envelope.title == "新标题") { "保留的是旧内容：${kept.envelope.title}" }
    }

    @Test
    fun `save keeps distinct notification keys apart`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())

        repository.save(record("evt-1", "fake|test|1", 100))
        repository.save(record("evt-2", "fake|test|2", 200))

        assert(repository.observeRecords().first().size == 2)
    }

    @Test
    fun `getByEventId returns the newest record for a duplicated event`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())

        repository.save(record("evt-shared", "fake|test|old", 100, title = "旧"))
        repository.save(record("evt-shared", "fake|test|new", 300, title = "新"))

        val found = repository.getByEventId("evt-shared")

        assert(found?.envelope?.notificationKey == "fake|test|new") {
            "应取决策时间最新的一条，实际 ${found?.envelope?.notificationKey}"
        }
    }

    @Test
    fun `getByEventId returns null when absent`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())
        repository.save(record("evt-1", "fake|test|1", 100))

        assert(repository.getByEventId("evt-missing") == null)
    }

    @Test
    fun `clear empties the repository`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())
        repository.save(record("evt-1", "fake|test|1", 100))

        repository.clear()

        assert(repository.observeRecords().first().isEmpty())
    }

    @Test
    fun `full record survives a save and reload`() = runTest {
        val repository = RoomNotificationRepository(FakeNotificationDao())
        val source = NotificationRecord(
            envelope = NotificationEnvelope(
                eventId = "evt-full",
                notificationKey = "android|com.tencent.mm|37",
                packageName = "com.tencent.mm",
                channelId = "chat",
                postedAtEpochMillis = 1_764_561_600_000,
                title = "妈妈",
                content = "晚上回家吃饭",
                categoryHint = NotificationCategory.HUMAN_MESSAGE,
                sensitiveSignals = setOf(SensitiveSignal.PERSON_NAME, SensitiveSignal.PHONE),
                hasOpenAction = true,
            ),
            decision = DecisionResult(
                eventId = "evt-full",
                action = DecisionAction.PROTECT,
                source = DecisionSource.SAFETY_POLICY,
                risk = RiskLevel.CRITICAL,
                confidence = ConfidenceLevel.HIGH,
                reasonCode = "OTP_PROTECTED",
                matchedRuleId = "rule-family",
                decidedAtEpochMillis = 1_764_561_600_120,
                latencyMillis = 7,
            ),
        )

        repository.save(source)
        val loaded = repository.observeRecords().first().single()

        assert(loaded.envelope == source.envelope) { "信封往返不一致：${loaded.envelope}" }
        assert(loaded.decision == source.decision) { "决策往返不一致：${loaded.decision}" }
    }
}

/**
 * 替身 DAO，语义对齐 [NotificationDao] 的 SQL：按决策时间倒序、按主键 REPLACE。
 * 排序不照抄 SQL 是有意的，这类细节属于 DAO 与 SQLite 的行为，由 androidTest 兜。
 */
private class FakeNotificationDao : NotificationDao {
    private val records = MutableStateFlow<Map<String, NotificationEntity>>(emptyMap())

    override fun observeAll(): Flow<List<NotificationEntity>> = records.asStateFlow().map { snapshot ->
        snapshot.values.sortedByDescending(NotificationEntity::decidedAtEpochMillis)
    }

    override suspend fun findByKey(key: String): NotificationEntity? = records.value[key]

    override suspend fun hasKey(key: String): Boolean = records.value.containsKey(key)

    override suspend fun findByEventId(eventId: String): NotificationEntity? = records.value.values
        .filter { it.eventId == eventId }
        .maxByOrNull(NotificationEntity::decidedAtEpochMillis)

    override suspend fun upsert(record: NotificationEntity) {
        records.value = records.value + (record.notificationKey to record)
    }

    override suspend fun clear() {
        records.value = emptyMap()
    }

    override suspend fun deleteByKey(key: String) {
        records.value = records.value - key
    }

    override suspend fun deletePostedBefore(cutoff: Long) {
        records.value = records.value.filterValues { it.postedAtEpochMillis >= cutoff }
    }
}
