package com.oneeone.intent.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room 迁移测试：v1 / v2 / v3 的旧库逐级升到 v4，数据不能丢。
 *
 * 每个用例先用 [MigrationTestHelper.createDatabase] 在指定版本建库并按那个版本的列写入存量数据，
 * 再用 [IntentMigrations.ALL] 升到 v4 —— 升完 [MigrationTestHelper.runMigrationsAndValidate]
 * 会拿 `schemas/` 下导出的 4.json 校验最终表结构，对不上直接失败。
 *
 * 只在 Android 设备/模拟器上跑（`:core:data:connectedDebugAndroidTest`）。
 */
@RunWith(AndroidJUnit4::class)
class IntentDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        IntentDatabase::class.java,
    )

    @Test
    fun migrateFrom1To4KeepsLegacyRuleAndFillsDefaults() {
        val name = "migration-1-4.db"
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                "INSERT INTO `rules` (`id`, `name`, `enabled`, `packageNamesCsv`, `keywordsCsv`, " +
                    "`categoriesCsv`, `action`, `priority`, `version`) VALUES " +
                    "('legacy-1', '旧版物流提醒', 1, 'com.example.delivery', '快递', 'LOGISTICS', 'ALERT', 60, 1)",
            )
        }

        helper.runMigrationsAndValidate(name, 4, true, *IntentMigrations.ALL).use { db ->
            db.query("SELECT * FROM `rules` WHERE `id` = 'legacy-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.count)
                assertEquals("旧版物流提醒", cursor.getString(cursor.getColumnIndexOrThrow("name")))
                assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("enabled")))
                assertEquals("com.example.delivery", cursor.getString(cursor.getColumnIndexOrThrow("packageNamesCsv")))
                assertEquals("快递", cursor.getString(cursor.getColumnIndexOrThrow("keywordsCsv")))
                assertEquals("LOGISTICS", cursor.getString(cursor.getColumnIndexOrThrow("categoriesCsv")))
                assertEquals("ALERT", cursor.getString(cursor.getColumnIndexOrThrow("action")))
                assertEquals(60, cursor.getInt(cursor.getColumnIndexOrThrow("priority")))
                assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("version")))
                // v2 新加的七列：存量规则升上来是「无时间窗、无例外」
                assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("timeWindowStartMinute")))
                assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("timeWindowEndMinute")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("timeWindowDaysCsv")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("exceptionPackageNamesCsv")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("exceptionKeywordsCsv")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("exceptionCategoriesCsv")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("exceptionTitleKeywordsCsv")))
            }
            assertEquals(0, countRows(db, "notifications"))
            assertEquals(0, countRows(db, "rule_snapshots"))
        }
    }

    @Test
    fun migrateFrom2To4KeepsTimeWindowAndExceptions() {
        val name = "migration-2-4.db"
        helper.createDatabase(name, 2).use { db ->
            db.execSQL(
                "INSERT INTO `rules` (`id`, `name`, `enabled`, `packageNamesCsv`, `keywordsCsv`, " +
                    "`categoriesCsv`, `action`, `priority`, `version`, `timeWindowStartMinute`, " +
                    "`timeWindowEndMinute`, `timeWindowDaysCsv`, `exceptionPackageNamesCsv`, " +
                    "`exceptionKeywordsCsv`, `exceptionCategoriesCsv`, `exceptionTitleKeywordsCsv`) VALUES " +
                    "('legacy-2', '夜间促销安静', 1, 'com.example.shop', '促销', 'PROMOTION', 'SILENCE', 70, 3, " +
                    "1320, 420, 'FRIDAY', 'com.example.family', '家人', '', '家人')",
            )
        }

        helper.runMigrationsAndValidate(name, 4, true, *IntentMigrations.ALL).use { db ->
            db.query("SELECT * FROM `rules` WHERE `id` = 'legacy-2'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.count)
                assertEquals("夜间促销安静", cursor.getString(cursor.getColumnIndexOrThrow("name")))
                assertEquals(3, cursor.getInt(cursor.getColumnIndexOrThrow("version")))
                assertEquals(1320, cursor.getInt(cursor.getColumnIndexOrThrow("timeWindowStartMinute")))
                assertEquals(420, cursor.getInt(cursor.getColumnIndexOrThrow("timeWindowEndMinute")))
                assertEquals("FRIDAY", cursor.getString(cursor.getColumnIndexOrThrow("timeWindowDaysCsv")))
                assertEquals("com.example.family", cursor.getString(cursor.getColumnIndexOrThrow("exceptionPackageNamesCsv")))
                assertEquals("家人", cursor.getString(cursor.getColumnIndexOrThrow("exceptionKeywordsCsv")))
                assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow("exceptionCategoriesCsv")))
                assertEquals("家人", cursor.getString(cursor.getColumnIndexOrThrow("exceptionTitleKeywordsCsv")))
            }
            assertEquals(0, countRows(db, "notifications"))
            assertEquals(0, countRows(db, "rule_snapshots"))
        }
    }

    @Test
    fun migrateFrom3To4KeepsNotificationsAndStartsEmptySnapshotHistory() {
        val name = "migration-3-4.db"
        helper.createDatabase(name, 3).use { db ->
            db.execSQL(
                "INSERT INTO `rules` (`id`, `name`, `enabled`, `packageNamesCsv`, `keywordsCsv`, `categoriesCsv`, " +
                    "`action`, `priority`, `version`, `timeWindowStartMinute`, `timeWindowEndMinute`, " +
                    "`timeWindowDaysCsv`, `exceptionPackageNamesCsv`, `exceptionKeywordsCsv`, `exceptionCategoriesCsv`, " +
                    "`exceptionTitleKeywordsCsv`) VALUES ('legacy-3', '物流提醒', 1, 'com.example.delivery', '', " +
                    "'LOGISTICS', 'ALERT', 60, 2, NULL, NULL, '', '', '', '', '')",
            )
            db.execSQL(
                "INSERT INTO `notifications` (`notificationKey`, `eventId`, `packageName`, `channelId`, " +
                    "`postedAtEpochMillis`, `title`, `content`, `categoryHint`, `sensitiveSignalsCsv`, " +
                    "`hasOpenAction`, `action`, `decisionSource`, `risk`, `confidence`, `reasonCode`, " +
                    "`matchedRuleId`, `decidedAtEpochMillis`, `latencyMillis`) VALUES " +
                    "('android|com.example.delivery|1', 'evt-legacy-1', 'com.example.delivery', NULL, " +
                    "1764599400000, '包裹已到站', '请准备取件', 'LOGISTICS', 'ORDER_ID', 1, 'ALERT', 'LOCAL_RULE', " +
                    "'LOW', 'HIGH', 'LOCAL_RULE_MATCHED', 'legacy-3', 1764599400500, 3)",
            )
        }

        helper.runMigrationsAndValidate(name, 4, true, *IntentMigrations.ALL).use { db ->
            assertEquals(1, countRows(db, "rules"))
            db.query("SELECT * FROM `notifications` WHERE `notificationKey` = 'android|com.example.delivery|1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.count)
                assertEquals("evt-legacy-1", cursor.getString(cursor.getColumnIndexOrThrow("eventId")))
                assertEquals("com.example.delivery", cursor.getString(cursor.getColumnIndexOrThrow("packageName")))
                assertEquals("包裹已到站", cursor.getString(cursor.getColumnIndexOrThrow("title")))
                assertEquals("请准备取件", cursor.getString(cursor.getColumnIndexOrThrow("content")))
                assertEquals("LOGISTICS", cursor.getString(cursor.getColumnIndexOrThrow("categoryHint")))
                assertEquals("ORDER_ID", cursor.getString(cursor.getColumnIndexOrThrow("sensitiveSignalsCsv")))
                assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("hasOpenAction")))
                assertEquals("ALERT", cursor.getString(cursor.getColumnIndexOrThrow("action")))
                assertEquals("LOCAL_RULE", cursor.getString(cursor.getColumnIndexOrThrow("decisionSource")))
                assertEquals("LOW", cursor.getString(cursor.getColumnIndexOrThrow("risk")))
                assertEquals("HIGH", cursor.getString(cursor.getColumnIndexOrThrow("confidence")))
                assertEquals("LOCAL_RULE_MATCHED", cursor.getString(cursor.getColumnIndexOrThrow("reasonCode")))
                assertEquals("legacy-3", cursor.getString(cursor.getColumnIndexOrThrow("matchedRuleId")))
                assertEquals(1764599400500L, cursor.getLong(cursor.getColumnIndexOrThrow("decidedAtEpochMillis")))
                assertEquals(3L, cursor.getLong(cursor.getColumnIndexOrThrow("latencyMillis")))
            }
            // 升级前没有快照记录，v4 不补历史，从第一次保存开始积累
            assertEquals(0, countRows(db, "rule_snapshots"))
        }
    }

    private fun countRows(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Int =
        db.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getInt(0)
        }
}
