package com.oneeone.intent.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * 规则的持久化实体。
 *
 * 集合字段一律存成逗号分隔字符串，保持与 [Rule] 一一对应；
 * [timeWindow] 与 [exceptions] 为可空或可空字段，空串与 null 都表示未设置，
 * 读出时统一还原成 null 与 [RuleExceptions] 空对象，避免两条仓储实现行为分歧。
 */
@Entity(
    tableName = "rules",
    primaryKeys = ["id"],
    indices = [
        Index("priority"),
        Index("enabled"),
    ],
)
data class RuleEntity(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val packageNamesCsv: String,
    val keywordsCsv: String,
    val categoriesCsv: String,
    val action: String,
    val priority: Int,
    val version: Int,
    val timeWindowStartMinute: Int? = null,
    val timeWindowEndMinute: Int? = null,
    val timeWindowDaysCsv: String = "",
    val exceptionPackageNamesCsv: String = "",
    val exceptionKeywordsCsv: String = "",
    val exceptionCategoriesCsv: String = "",
    val exceptionTitleKeywordsCsv: String = "",
)

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY priority DESC, name ASC")
    fun observeAll(): Flow<List<RuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [RuleEntity::class, NotificationEntity::class, RuleSnapshotEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class IntentDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun notificationDao(): NotificationDao
    abstract fun ruleSnapshotDao(): RuleSnapshotDao
}

interface RuleRepository {
    fun observeRules(): Flow<List<Rule>>
    suspend fun save(rule: Rule)
    suspend fun delete(id: String)
}

class RoomRuleRepository(private val dao: RuleDao) : RuleRepository {
    override fun observeRules(): Flow<List<Rule>> = dao.observeAll().map { entities -> entities.map(RuleEntity::toDomain) }
    override suspend fun save(rule: Rule) = dao.upsert(rule.toEntity())
    override suspend fun delete(id: String) = dao.delete(id)
}

class InMemoryRuleRepository(initial: List<Rule> = emptyList()) : RuleRepository {
    private val rules = MutableStateFlow(ordered(initial))
    override fun observeRules(): Flow<List<Rule>> = rules.asStateFlow()

    override suspend fun save(rule: Rule) {
        rules.value = ordered(rules.value.filterNot { it.id == rule.id } + rule)
    }

    /**
     * 与 [RuleDao.observeAll] 的 `ORDER BY priority DESC, name ASC` 保持一致。
     *
     * 构造入参也要过一遍，否则初始数据没排序、写入后才有序，C 在 Fake 上看到的顺序
     * 会随「是否保存过」变化，切到 Room 后行为就对不上。
     */
    private fun ordered(list: List<Rule>): List<Rule> =
        list.sortedWith(compareByDescending<Rule> { it.priority }.thenBy { it.name })

    override suspend fun delete(id: String) {
        rules.value = rules.value.filterNot { it.id == id }
    }
}

internal fun Rule.toEntity() = RuleEntity(
    id = id,
    name = name,
    enabled = enabled,
    packageNamesCsv = packageNames.sorted().joinToString(","),
    keywordsCsv = keywords.sorted().joinToString(","),
    categoriesCsv = categories.map { it.name }.sorted().joinToString(","),
    action = action.name,
    priority = priority,
    version = version,
    timeWindowStartMinute = timeWindow?.startMinute,
    timeWindowEndMinute = timeWindow?.endMinute,
    timeWindowDaysCsv = timeWindow?.days?.map { it.name }?.sorted()?.joinToString(",") ?: "",
    exceptionPackageNamesCsv = exceptions.packageNames.sorted().joinToString(","),
    exceptionKeywordsCsv = exceptions.keywords.sorted().joinToString(","),
    exceptionCategoriesCsv = exceptions.categories.map { it.name }.sorted().joinToString(","),
    exceptionTitleKeywordsCsv = exceptions.titleKeywords.sorted().joinToString(","),
)

internal fun RuleEntity.toDomain() = Rule(
    id = id,
    name = name,
    enabled = enabled,
    packageNames = packageNamesCsv.toSetValue(),
    keywords = keywordsCsv.toSetValue(),
    categories = categoriesCsv.toSetValue().map(NotificationCategory::valueOf).toSet(),
    action = DecisionAction.valueOf(action),
    priority = priority,
    version = version,
    timeWindow = toTimeWindow(),
    exceptions = RuleExceptions(
        packageNames = exceptionPackageNamesCsv.toSetValue(),
        keywords = exceptionKeywordsCsv.toSetValue(),
        categories = exceptionCategoriesCsv.toSetValue().map(NotificationCategory::valueOf).toSet(),
        titleKeywords = exceptionTitleKeywordsCsv.toSetValue(),
    ),
)

/**
 * 起止分钟任一为空或相等都视为没有时间窗。
 * [TimeWindow] 的构造约束不允许 startMinute 与 endMinute 相等，
 * 存量数据里若出现这种组合，按「未设置」处理而不是让整条规则读不出来。
 */
private fun RuleEntity.toTimeWindow(): TimeWindow? {
    val start = timeWindowStartMinute ?: return null
    val end = timeWindowEndMinute ?: return null
    if (start == end) return null
    return TimeWindow(
        startMinute = start,
        endMinute = end,
        days = timeWindowDaysCsv.toSetValue().mapNotNull { name ->
            DayOfWeek.entries.firstOrNull { it.name == name }
        }.toSet(),
    )
}

/**
 * 逗号分隔字符串还原成集合。
 * 空串与纯分隔符都还原成空集合，因此可以同时承担「字段未设置」与「字段存在但为空」两种情况。
 */
internal fun String.toSetValue(): Set<String> = split(',').filter(String::isNotBlank).toSet()
