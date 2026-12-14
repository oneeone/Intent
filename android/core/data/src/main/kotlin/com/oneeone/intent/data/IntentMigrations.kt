package com.oneeone.intent.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库版本迁移。
 *
 * 版本历史：
 * - v1：只有 `rules` 表，九列，不含 timeWindow 与 exceptions
 * - v2：`rules` 加七列，承载 timeWindow 与 exceptions
 * - v3：新增 `notifications` 表；`rules` 补 priority、enabled 两个索引
 * - v4：新增 `rule_snapshots` 表，记录规则版本历史
 *
 * 迁移只做「让旧库能开到新版本」这一件事，不修数据语义。
 * 逐级串联即可，从 v1 升到 v4 由 [MIGRATION_1_2]、[MIGRATION_2_3]、[MIGRATION_3_4] 依次完成，
 * 不需要单独写跨级迁移。
 */
object IntentMigrations {

    /**
     * v1 → v2：规则表补时间窗与例外条件。
     *
     * 时间窗拆成三列而不是嵌套对象：起止分钟可空，星期存逗号分隔的枚举名。
     * 例外四列与之对应，空串表示没有该类条件。
     *
     * 新列一律给默认值，v1 存量规则升上来仍是「无时间窗、无例外」，
     * 语义与升级前一致，不会因为多了列而改变任何一条现有规则的判定。
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `timeWindowStartMinute` INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `timeWindowEndMinute` INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `timeWindowDaysCsv` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `exceptionPackageNamesCsv` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `exceptionKeywordsCsv` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `exceptionCategoriesCsv` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `rules` ADD COLUMN `exceptionTitleKeywordsCsv` TEXT NOT NULL DEFAULT ''")
        }
    }

    /**
     * v2 → v3：通知记录落库，规则表补索引。
     *
     * `notifications` 是全新表，直接建。主键取 `notificationKey` 而不是 `eventId`，
     * 因为系统重投同一通知时 eventId 会变而 notificationKey 不变。
     *
     * 索引名必须是 `index_<表名>_<列名>`，与 Room 由 `@Entity(indices = ...)`
     * 生成的名称一致，否则开库时 schema 校验会报不一致。
     */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `notifications` (" +
                    "`notificationKey` TEXT NOT NULL, " +
                    "`eventId` TEXT NOT NULL, " +
                    "`packageName` TEXT NOT NULL, " +
                    "`channelId` TEXT, " +
                    "`postedAtEpochMillis` INTEGER NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`content` TEXT NOT NULL, " +
                    "`categoryHint` TEXT NOT NULL, " +
                    "`sensitiveSignalsCsv` TEXT NOT NULL, " +
                    "`hasOpenAction` INTEGER NOT NULL, " +
                    "`action` TEXT NOT NULL, " +
                    "`decisionSource` TEXT NOT NULL, " +
                    "`risk` TEXT NOT NULL, " +
                    "`confidence` TEXT NOT NULL, " +
                    "`reasonCode` TEXT NOT NULL, " +
                    "`matchedRuleId` TEXT, " +
                    "`decidedAtEpochMillis` INTEGER NOT NULL, " +
                    "`latencyMillis` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`notificationKey`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_decidedAtEpochMillis` ON `notifications` (`decidedAtEpochMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_eventId` ON `notifications` (`eventId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_matchedRuleId` ON `notifications` (`matchedRuleId`)")

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rules_priority` ON `rules` (`priority`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rules_enabled` ON `rules` (`enabled`)")
        }
    }

    /**
     * v3 → v4：新增规则快照表。
     *
     * 表结构与 [RuleSnapshotEntity] 一一对应，主键 `(ruleId, version)`。
     * 已有规则不补历史快照：升级前没有记录，凭空补一条等于伪造「规则一直是这个样子」，
     * 历史从第一次保存开始积累。
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `rule_snapshots` (" +
                    "`ruleId` TEXT NOT NULL, " +
                    "`version` INTEGER NOT NULL, " +
                    "`savedAtEpochMillis` INTEGER NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, " +
                    "`packageNamesCsv` TEXT NOT NULL, " +
                    "`keywordsCsv` TEXT NOT NULL, " +
                    "`categoriesCsv` TEXT NOT NULL, " +
                    "`action` TEXT NOT NULL, " +
                    "`priority` INTEGER NOT NULL, " +
                    "`timeWindowStartMinute` INTEGER DEFAULT NULL, " +
                    "`timeWindowEndMinute` INTEGER DEFAULT NULL, " +
                    "`timeWindowDaysCsv` TEXT NOT NULL DEFAULT '', " +
                    "`exceptionPackageNamesCsv` TEXT NOT NULL DEFAULT '', " +
                    "`exceptionKeywordsCsv` TEXT NOT NULL DEFAULT '', " +
                    "`exceptionCategoriesCsv` TEXT NOT NULL DEFAULT '', " +
                    "`exceptionTitleKeywordsCsv` TEXT NOT NULL DEFAULT '', " +
                    "PRIMARY KEY(`ruleId`, `version`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_rule_snapshots_savedAtEpochMillis` " +
                    "ON `rule_snapshots` (`savedAtEpochMillis`)",
            )
        }
    }

    /** 按版本顺序排列，交给 Room 的 addMigrations 使用。 */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}

/**
 * 数据库构建入口。
 *
 * 之前没有统一入口，谁要用谁自己 `Room.databaseBuilder`，迁移容易漏注册。
 * 这里收口成一个函数，[IntentMigrations.ALL] 总是被挂上。
 *
 * [allowDestructiveFallback] 只给单元测试与调试包用。正式路径必须走迁移，
 * 否则用户升级后规则和通知记录会一起消失。
 */
fun buildIntentDatabase(
    context: Context,
    name: String = "intent.db",
    allowDestructiveFallback: Boolean = false,
): IntentDatabase {
    val builder = Room.databaseBuilder(context, IntentDatabase::class.java, name)
        .addMigrations(*IntentMigrations.ALL)
    if (allowDestructiveFallback) {
        builder.fallbackToDestructiveMigration(dropAllTables = true)
    }
    return builder.build()
}
