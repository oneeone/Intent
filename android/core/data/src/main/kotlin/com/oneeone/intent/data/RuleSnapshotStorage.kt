package com.oneeone.intent.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleSnapshot
import com.oneeone.intent.model.RuleSnapshotHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * 规则快照的持久化实体。
 *
 * 与 [RuleEntity] 的区别只有两处：主键是 `(ruleId, version)` 而不是单列 `id`，
 * 并且多一列 `savedAtEpochMillis`。其余列一一对应，映射复用同一套 CSV 编解码，
 * 避免快照读出来和当前规则长得不一样。
 */
@Entity(
    tableName = "rule_snapshots",
    primaryKeys = ["ruleId", "version"],
    indices = [
        Index("savedAtEpochMillis"),
    ],
)
data class RuleSnapshotEntity(
    val ruleId: String,
    val version: Int,
    val savedAtEpochMillis: Long,
    val name: String,
    val enabled: Boolean,
    val packageNamesCsv: String,
    val keywordsCsv: String,
    val categoriesCsv: String,
    val action: String,
    val priority: Int,
    val timeWindowStartMinute: Int? = null,
    val timeWindowEndMinute: Int? = null,
    val timeWindowDaysCsv: String = "",
    val exceptionPackageNamesCsv: String = "",
    val exceptionKeywordsCsv: String = "",
    val exceptionCategoriesCsv: String = "",
    val exceptionTitleKeywordsCsv: String = "",
)

@Dao
interface RuleSnapshotDao {
    @Query("SELECT * FROM rule_snapshots WHERE ruleId = :ruleId ORDER BY version DESC, savedAtEpochMillis DESC")
    fun observeHistory(ruleId: String): Flow<List<RuleSnapshotEntity>>

    @Query("SELECT * FROM rule_snapshots WHERE ruleId = :ruleId ORDER BY version DESC, savedAtEpochMillis DESC")
    suspend fun history(ruleId: String): List<RuleSnapshotEntity>

    @Query("SELECT * FROM rule_snapshots WHERE ruleId = :ruleId ORDER BY version DESC, savedAtEpochMillis DESC LIMIT 1")
    suspend fun latest(ruleId: String): RuleSnapshotEntity?

    @Query("SELECT * FROM rule_snapshots WHERE ruleId = :ruleId AND version = :version LIMIT 1")
    suspend fun find(ruleId: String, version: Int): RuleSnapshotEntity?

    /**
     * 该规则在给定时刻（含）之前最近保存的一条快照。
     * 主序是保存时刻倒序，同一毫秒内再按版本号倒序，与 [RuleSnapshotHistory.latestBefore] 对齐。
     */
    @Query(
        "SELECT * FROM rule_snapshots WHERE ruleId = :ruleId AND savedAtEpochMillis <= :beforeEpochMillis " +
            "ORDER BY savedAtEpochMillis DESC, version DESC LIMIT 1",
    )
    suspend fun latestBefore(ruleId: String, beforeEpochMillis: Long): RuleSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: RuleSnapshotEntity)

    @Query("DELETE FROM rule_snapshots WHERE ruleId = :ruleId")
    suspend fun deleteByRule(ruleId: String)
}

/**
 * 规则快照历史。
 *
 * 方法只覆盖「读历史」和「写一条快照」，不提供改删单条快照的入口：历史一旦写入就不再变动。
 * [deleteByRule] 留给将来的「彻底清除某条规则」使用，当前正常删除规则不调用它。
 */
interface RuleSnapshotRepository {
    fun observeHistory(ruleId: String): Flow<List<RuleSnapshot>>
    suspend fun getSnapshot(ruleId: String, version: Int): RuleSnapshot?
    suspend fun latestSnapshot(ruleId: String): RuleSnapshot?
    suspend fun latestSnapshotBefore(ruleId: String, beforeEpochMillis: Long): RuleSnapshot?
    suspend fun record(snapshot: RuleSnapshot)
}

class RoomRuleSnapshotRepository(private val dao: RuleSnapshotDao) : RuleSnapshotRepository {
    override fun observeHistory(ruleId: String): Flow<List<RuleSnapshot>> =
        dao.observeHistory(ruleId).map { entities -> entities.map(RuleSnapshotEntity::toDomain) }

    override suspend fun getSnapshot(ruleId: String, version: Int): RuleSnapshot? =
        dao.find(ruleId, version)?.toDomain()

    override suspend fun latestSnapshot(ruleId: String): RuleSnapshot? = dao.latest(ruleId)?.toDomain()

    override suspend fun latestSnapshotBefore(ruleId: String, beforeEpochMillis: Long): RuleSnapshot? =
        dao.latestBefore(ruleId, beforeEpochMillis)?.toDomain()

    override suspend fun record(snapshot: RuleSnapshot) = dao.upsert(snapshot.toEntity())
}

/**
 * 内存版快照历史，供 C 的 Fake 基线与单元测试使用。
 *
 * 排序与覆盖规则交给 [RuleSnapshotHistory]，与 Room 的 `ORDER BY version DESC, savedAtEpochMillis DESC`
 * 和 `REPLACE` 对应，两条实现互换时行为一致。
 */
class InMemoryRuleSnapshotRepository(initial: List<RuleSnapshot> = emptyList()) : RuleSnapshotRepository {
    private val snapshots = MutableStateFlow(initial.fold(emptyList<RuleSnapshot>()) { acc, item -> RuleSnapshotHistory.merged(acc, item) })

    override fun observeHistory(ruleId: String): Flow<List<RuleSnapshot>> =
        snapshots.asStateFlow().map { RuleSnapshotHistory.of(it, ruleId) }

    override suspend fun getSnapshot(ruleId: String, version: Int): RuleSnapshot? =
        RuleSnapshotHistory.find(snapshots.value, ruleId, version)

    override suspend fun latestSnapshot(ruleId: String): RuleSnapshot? =
        RuleSnapshotHistory.latest(snapshots.value, ruleId)

    override suspend fun latestSnapshotBefore(ruleId: String, beforeEpochMillis: Long): RuleSnapshot? =
        RuleSnapshotHistory.latestBefore(snapshots.value, ruleId, beforeEpochMillis)

    override suspend fun record(snapshot: RuleSnapshot) {
        snapshots.value = RuleSnapshotHistory.merged(snapshots.value, snapshot)
    }
}

/**
 * 在保存规则的同一处顺带写快照的装饰器。
 *
 * 顺序是先落当前规则、再写快照。[inTransaction] 决定这两次写是否原子：
 * - Room 装配（[AccountStores]）传 `database.withTransaction`，两次写同一事务，要么都成功要么都回滚；
 * - 内存仓储与单元测试走默认实现（直接执行），写快照失败时规则本身仍然有效，
 *   只是历史少一条，比反过来「历史有、当前没有」更容易解释。
 */
class SnapshottingRuleRepository(
    private val delegate: RuleRepository,
    private val snapshots: RuleSnapshotRepository,
    private val now: () -> Long = System::currentTimeMillis,
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) : RuleRepository {

    override fun observeRules(): Flow<List<Rule>> = delegate.observeRules()

    override suspend fun save(rule: Rule) {
        inTransaction {
            delegate.save(rule)
            snapshots.record(RuleSnapshot(rule = rule, savedAtEpochMillis = now()))
        }
    }

    override suspend fun delete(id: String) = delegate.delete(id)
}

internal fun RuleSnapshot.toEntity(): RuleSnapshotEntity {
    val current = rule.toEntity()
    return RuleSnapshotEntity(
        ruleId = current.id,
        version = current.version,
        savedAtEpochMillis = savedAtEpochMillis,
        name = current.name,
        enabled = current.enabled,
        packageNamesCsv = current.packageNamesCsv,
        keywordsCsv = current.keywordsCsv,
        categoriesCsv = current.categoriesCsv,
        action = current.action,
        priority = current.priority,
        timeWindowStartMinute = current.timeWindowStartMinute,
        timeWindowEndMinute = current.timeWindowEndMinute,
        timeWindowDaysCsv = current.timeWindowDaysCsv,
        exceptionPackageNamesCsv = current.exceptionPackageNamesCsv,
        exceptionKeywordsCsv = current.exceptionKeywordsCsv,
        exceptionCategoriesCsv = current.exceptionCategoriesCsv,
        exceptionTitleKeywordsCsv = current.exceptionTitleKeywordsCsv,
    )
}

internal fun RuleSnapshotEntity.toDomain(): RuleSnapshot = RuleSnapshot(
    rule = RuleEntity(
        id = ruleId,
        name = name,
        enabled = enabled,
        packageNamesCsv = packageNamesCsv,
        keywordsCsv = keywordsCsv,
        categoriesCsv = categoriesCsv,
        action = action,
        priority = priority,
        version = version,
        timeWindowStartMinute = timeWindowStartMinute,
        timeWindowEndMinute = timeWindowEndMinute,
        timeWindowDaysCsv = timeWindowDaysCsv,
        exceptionPackageNamesCsv = exceptionPackageNamesCsv,
        exceptionKeywordsCsv = exceptionKeywordsCsv,
        exceptionCategoriesCsv = exceptionCategoriesCsv,
        exceptionTitleKeywordsCsv = exceptionTitleKeywordsCsv,
    ).toDomain(),
    savedAtEpochMillis = savedAtEpochMillis,
)
