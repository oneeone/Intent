package com.oneeone.intent.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.SensitiveSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 通知记录的持久化实体，对应 [NotificationRecord]。
 *
 * 主键用 [notificationKey] 而不是 [eventId]：去重语义是「同一条通知只保留一条记录」，
 * 系统重投同一通知时 eventId 可能变化，notificationKey 才是稳定标识。
 * [eventId] 另建索引，供后续按事件追溯决策。
 *
 * 枚举一律存 name 字符串而不是序号，加枚举值不会让存量数据读串。
 */
@Entity(
    tableName = "notifications",
    primaryKeys = ["notificationKey"],
    indices = [
        Index("decidedAtEpochMillis"),
        Index("eventId"),
        Index("matchedRuleId"),
    ],
)
data class NotificationEntity(
    val notificationKey: String,
    val eventId: String,
    val packageName: String,
    val channelId: String?,
    val postedAtEpochMillis: Long,
    val title: String,
    val content: String,
    val categoryHint: String,
    val sensitiveSignalsCsv: String,
    val hasOpenAction: Boolean,
    val action: String,
    val decisionSource: String,
    val risk: String,
    val confidence: String,
    val reasonCode: String,
    val matchedRuleId: String?,
    val decidedAtEpochMillis: Long,
    val latencyMillis: Long,
)

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY decidedAtEpochMillis DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE notificationKey = :key LIMIT 1")
    suspend fun findByKey(key: String): NotificationEntity?

    /**
     * 与 [findByKey] 同义，只回一个布尔值。去重链路上每条通知都要问一次，
     * 不要把整行读回来再判空。
     */
    @Query("SELECT EXISTS(SELECT 1 FROM notifications WHERE notificationKey = :key)")
    suspend fun hasKey(key: String): Boolean

    /**
     * 按 eventId 反查。eventId 不唯一（同一事件理论上可能对应多条被覆盖的记录），
     * 取决策时间最新的一条，避免详情页拿到旧数据。
     */
    @Query("SELECT * FROM notifications WHERE eventId = :eventId ORDER BY decidedAtEpochMillis DESC LIMIT 1")
    suspend fun findByEventId(eventId: String): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: NotificationEntity)

    @Query("DELETE FROM notifications")
    suspend fun clear()

    @Query("DELETE FROM notifications WHERE notificationKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM notifications WHERE postedAtEpochMillis < :cutoff")
    suspend fun deletePostedBefore(cutoff: Long)
}

/**
 * Room 版通知仓储。排序与 [InMemoryNotificationRepository] 对齐：
 * 决策时间倒序，最新在前。
 */
class RoomNotificationRepository(private val dao: NotificationDao) : NotificationRepository {
    override fun observeRecords(): Flow<List<NotificationRecord>> =
        dao.observeAll().map { entities -> entities.map(NotificationEntity::toDomain) }

    override suspend fun getByEventId(eventId: String): NotificationRecord? =
        dao.findByEventId(eventId)?.toDomain()

    override suspend fun containsNotification(notificationKey: String): Boolean = dao.hasKey(notificationKey)

    override suspend fun save(record: NotificationRecord) = dao.upsert(record.toEntity())

    override suspend fun clear() = dao.clear()

    override suspend fun deletePostedBefore(cutoff: Long) = dao.deletePostedBefore(cutoff)
}

internal fun NotificationRecord.toEntity() = NotificationEntity(
    notificationKey = envelope.notificationKey,
    eventId = envelope.eventId,
    packageName = envelope.packageName,
    channelId = envelope.channelId,
    postedAtEpochMillis = envelope.postedAtEpochMillis,
    title = envelope.title,
    content = envelope.content,
    categoryHint = envelope.categoryHint.name,
    sensitiveSignalsCsv = envelope.sensitiveSignals.map { it.name }.sorted().joinToString(","),
    hasOpenAction = envelope.hasOpenAction,
    action = decision.action.name,
    decisionSource = decision.source.name,
    risk = decision.risk.name,
    confidence = decision.confidence.name,
    reasonCode = decision.reasonCode,
    matchedRuleId = decision.matchedRuleId,
    decidedAtEpochMillis = decision.decidedAtEpochMillis,
    latencyMillis = decision.latencyMillis,
)

/**
 * 枚举解析失败时退回安全默认值，不让一条脏数据卡住整张列表。
 * 分类退回 [NotificationCategory.UNKNOWN]，风险退回 [RiskLevel.MEDIUM]，
 * 动作退回 [DecisionAction.PROTECT]——读不出来的记录按保护处理，符合本地安全优先。
 */
internal fun NotificationEntity.toDomain(): NotificationRecord {
    val envelope = NotificationEnvelope(
        eventId = eventId,
        notificationKey = notificationKey,
        packageName = packageName,
        channelId = channelId?.takeIf { it.isNotBlank() },
        postedAtEpochMillis = postedAtEpochMillis,
        title = title,
        content = content,
        categoryHint = enumOrDefault(categoryHint, NotificationCategory.UNKNOWN),
        sensitiveSignals = sensitiveSignalsCsv.toSetValue().mapNotNull { name ->
            SensitiveSignal.entries.firstOrNull { it.name == name }
        }.toSet(),
        hasOpenAction = hasOpenAction,
    )

    val decision = DecisionResult(
        eventId = eventId,
        action = enumOrDefault(action, DecisionAction.PROTECT),
        source = enumOrDefault(decisionSource, DecisionSource.DEFAULT_POLICY),
        risk = enumOrDefault(risk, RiskLevel.MEDIUM),
        confidence = enumOrDefault(confidence, ConfidenceLevel.LOW),
        reasonCode = reasonCode,
        matchedRuleId = matchedRuleId?.takeIf { it.isNotBlank() },
        decidedAtEpochMillis = decidedAtEpochMillis,
        latencyMillis = latencyMillis,
    )

    return NotificationRecord(envelope, decision)
}

private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
    T::class.java.enumConstants?.firstOrNull { it.name == name } ?: fallback
