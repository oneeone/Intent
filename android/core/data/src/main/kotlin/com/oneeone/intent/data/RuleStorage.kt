package com.oneeone.intent.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

@Entity(tableName = "rules", primaryKeys = ["id"])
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

@Database(entities = [RuleEntity::class], version = 1, exportSchema = true)
abstract class IntentDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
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
    private val rules = MutableStateFlow(initial)

    /** 当前规则快照，落盘时用，避免 Flow 还没同步 */
    val snapshot: List<Rule> get() = rules.value
    override fun observeRules(): Flow<List<Rule>> = rules.asStateFlow()

    override suspend fun save(rule: Rule) {
        rules.value = (rules.value.filterNot { it.id == rule.id } + rule)
            .sortedWith(compareByDescending<Rule> { it.priority }.thenBy { it.name })
    }

    override suspend fun delete(id: String) {
        rules.value = rules.value.filterNot { it.id == id }
    }
}

private fun Rule.toEntity() = RuleEntity(
    id = id,
    name = name,
    enabled = enabled,
    packageNamesCsv = packageNames.sorted().joinToString(","),
    keywordsCsv = keywords.sorted().joinToString(","),
    categoriesCsv = categories.map { it.name }.sorted().joinToString(","),
    action = action.name,
    priority = priority,
    version = version,
)

private fun RuleEntity.toDomain() = Rule(
    id = id,
    name = name,
    enabled = enabled,
    packageNames = packageNamesCsv.toSetValue(),
    keywords = keywordsCsv.toSetValue(),
    categories = categoriesCsv.toSetValue().map(NotificationCategory::valueOf).toSet(),
    action = DecisionAction.valueOf(action),
    priority = priority,
    version = version,
)

private fun String.toSetValue(): Set<String> = split(',').filter(String::isNotBlank).toSet()
