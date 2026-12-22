package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.flow.first

/**
 * 「恢复演示数据」的库内部分：清空现有规则和通知，再写回种子规则与初始通知。
 *
 * 所有写操作放进账号库的同一个事务（[AccountRepositories.inTransaction]）：
 * 只要中途有任何一次写入失败，整批改动都会回滚，原来的规则和通知保持不动；
 * 偏好与界面状态由调用方在事务成功之后再更新，避免库回滚了但界面已经变成空数据。
 *
 * 现有规则 id 在事务外先读出来，避免在 Room 写事务里去等 Flow 查询。
 */
internal suspend fun restoreDemoDataInStores(
    stores: AccountRepositories,
    seedRules: List<Rule>,
    initialRecords: List<NotificationRecord>,
) {
    val existingRuleIds = stores.rules.observeRules().first().map { it.id }
    stores.inTransaction {
        stores.notifications.clear()
        existingRuleIds.forEach { stores.rules.delete(it) }
        seedRules.forEach { stores.rules.save(it) }
        initialRecords.forEach { stores.notifications.save(it) }
    }
}