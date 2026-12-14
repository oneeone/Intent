package com.oneeone.intent

import android.content.Context
import androidx.room.Room
import com.oneeone.intent.data.IntentDatabase
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.data.RoomNotificationRepository
import com.oneeone.intent.data.RoomRuleRepository
import com.oneeone.intent.data.RuleRepository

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

    /** 同一个身份只开一次库，切回来复用同一个实例，不做重复的打开与关闭。 */
    fun forAccount(accountId: String): AccountRepositories = synchronized(opened) {
        opened.getOrPut(accountId) {
            val database = Room.databaseBuilder(
                appContext,
                IntentDatabase::class.java,
                accountDatabaseName(accountId),
            )
                // 数据库版本 3 的迁移排在 B-W3-02，补齐前按版本重建，宁可丢数据也不要在启动时崩。
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            AccountRepositories(
                rules = RoomRuleRepository(database.ruleDao()),
                notifications = RoomNotificationRepository(database.notificationDao()),
            )
        }
    }
}