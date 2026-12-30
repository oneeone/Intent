package com.oneeone.intent

import android.content.Context
import androidx.room.withTransaction
import com.oneeone.intent.data.IntentDatabase
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.data.RoomNotificationRepository
import com.oneeone.intent.data.RoomRuleRepository
import com.oneeone.intent.data.RoomRuleSnapshotRepository
import com.oneeone.intent.data.RuleRepository
import com.oneeone.intent.data.RuleSnapshotRepository
import com.oneeone.intent.data.SnapshottingRuleRepository
import com.oneeone.intent.data.buildIntentDatabase

/**
 * 一个账号对应一套仓储和一个独立的数据库文件。
 *
 * 表结构里没有账号列（`notifications` 主键是 notificationKey，`rules` 主键是 id），
 * 所以账号隔离只能落在文件层面：每个身份开自己的 `intent_<身份>.db`，
 * 切身份等于换一套仓储，彼此看不见。
 */
internal data class AccountRepositories(
    val rules: RuleRepository,
    val notifications: NotificationRepository,
    /** 规则快照：解释页要按决策时刻还原当时的规则名，不能只看当前规则。 */
    val snapshots: RuleSnapshotRepository,
    val persistent: Boolean = true,
    /**
     * 同一账号库的事务执行器：Room 装配时走 `database.withTransaction`，
     * 内存兜底没有事务，直接执行。演示数据清空重建要整体原子，不能清到一半失败。
     */
    val inTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
)

/**
 * 身份到库文件名的映射。
 *
 * 手机号原样做文件名；带路径分隔符或中文的身份会把非法字符换成下划线，
 * 换过就补一小段哈希，保证两个不同身份不会落到同一个文件里。
 */
internal fun accountDatabaseName(accountId: String): String {
    val trimmed = accountId.trim()
    if (trimmed.isEmpty() || trimmed == "guest") return "intent_guest.db"
    val safe = trimmed.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_')
    if (safe == trimmed) return "intent_$safe.db"
    val suffix = Integer.toHexString(trimmed.hashCode())
    return if (safe.isEmpty()) "intent_user_$suffix.db" else "intent_${safe}_$suffix.db"
}

internal class AccountStores(context: Context) {
    private val appContext = context.applicationContext
    private val opened = mutableMapOf<String, AccountRepositories>()
    private val databases = mutableMapOf<String, IntentDatabase>()

    /** 同一个身份只开一次库，切回来复用同一个实例，不做重复的打开与关闭。 */
    fun forAccount(accountId: String): AccountRepositories = synchronized(opened) {
        opened.getOrPut(accountId) { open(accountId) }
    }

    /**
     * 重新打开这个身份的库：先把缓存里的旧实例关掉、拿掉，再重新建一份。
     *
     * Room 是懒打开，坏掉的库要等到第一次查询才抛异常；不关旧实例的话，
     * 重试拿到的还是同一个已经坏掉的库，只能等进程重启才恢复。
     */
    fun reopen(accountId: String): AccountRepositories = synchronized(opened) {
        closeLocked(accountId)
        open(accountId).also { opened[accountId] = it }
    }

    /** 把这个身份的库从缓存里拿掉并关掉，下次 forAccount 会重新建一份。 */
    fun discard(accountId: String) {
        synchronized(opened) { closeLocked(accountId) }
    }

    private fun closeLocked(accountId: String) {
        opened.remove(accountId)
        databases.remove(accountId)?.let { database ->
            runCatching { database.close() }
        }
    }

    private fun open(accountId: String): AccountRepositories {
        // 建库走 core:data 的统一入口，迁移由它一次性挂上；这里不再自己开破坏性回退，
        // 否则版本号和 core:data 对不上，用户升级时整个账号库会被重建。
        val database = buildIntentDatabase(appContext, accountDatabaseName(accountId))
        databases[accountId] = database
        val snapshots = RoomRuleSnapshotRepository(database.ruleSnapshotDao())
        return AccountRepositories(
            // 快照写入挂在保存规则的同一处：手填规则和 AI 生成的规则都只调 save，历史不会漏记。
            // 两次写放进同一个 Room 事务：规则表与 rule_snapshots 表要么一起成功、要么一起回滚。
            rules = SnapshottingRuleRepository(
                delegate = RoomRuleRepository(database.ruleDao()),
                snapshots = snapshots,
                inTransaction = { block -> database.withTransaction { block() } },
            ),
            notifications = RoomNotificationRepository(database.notificationDao()),
            snapshots = snapshots,
            // 演示数据恢复、规则与快照等跨表写入都走同一账号库的事务。
            inTransaction = { block -> database.withTransaction { block() } },
        )
    }
}
