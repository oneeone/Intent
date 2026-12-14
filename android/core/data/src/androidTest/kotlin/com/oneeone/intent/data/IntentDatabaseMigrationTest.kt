package com.oneeone.intent.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库迁移验证。
 *
 * 用 Room 的 [MigrationTestHelper] 按 schema 快照逐版本建库、写入旧数据、跑到最新版本，
 * 再比对开库后的实际表结构。这条测试跑在 Android 设备或模拟器上（androidTest 目录），
 * 不是 JVM 单测——SQLite 的行为要真机才准。
 */
@RunWith(AndroidJUnit4::class)
class IntentDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        IntentDatabase::class.java,
    )

    /** 每个用例开始前清掉同名库，避免上一条用例残留导致建库失败。 */
    @Before
    fun cleanUp() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(TEST_DB)
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(TEST_DB)
    }

    @Test
    fun migrate1To2KeepsExistingRules() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version) VALUES " +
                    "('r1', '物流提醒', 1, 'com.example.delivery', '', 'LOGISTICS', 'ALERT', 60, 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 2, true, IntentMigrations.MIGRATION_1_2)

        migrated.query("SELECT id, name, action, priority, timeWindowStartMinute, timeWindowDaysCsv FROM rules").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("r1", c.getString(0))
            assertEquals("物流提醒", c.getString(1))
            assertEquals("ALERT", c.getString(2))
            assertEquals(60, c.getInt(3))
            // 存量规则升级后没有时间窗
            assertTrue(c.isNull(4))
            assertEquals("", c.getString(5))
        }
    }

    @Test
    fun migrate1To2PreservesAllOriginalColumns() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version) VALUES " +
                    "('r2', '促销收纳', 0, 'com.example.chat', '优惠,促销', 'PROMOTION', 'ARCHIVE', 40, 3)",
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 2, true, IntentMigrations.MIGRATION_1_2)

        val db = helper.createDatabase(TEST_DB, 2)
        db.query("SELECT * FROM rules WHERE id = 'r2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(c.getColumnIndexOrThrow("enabled")))
            assertEquals("com.example.chat", c.getString(c.getColumnIndexOrThrow("packageNamesCsv")))
            assertEquals("优惠,促销", c.getString(c.getColumnIndexOrThrow("keywordsCsv")))
            assertEquals("PROMOTION", c.getString(c.getColumnIndexOrThrow("categoriesCsv")))
            assertEquals("ARCHIVE", c.getString(c.getColumnIndexOrThrow("action")))
            assertEquals(40, c.getInt(c.getColumnIndexOrThrow("priority")))
            assertEquals(3, c.getInt(c.getColumnIndexOrThrow("version")))
        }
        db.close()
    }
    @Test
    fun migrate2To3CreatesNotificationsTable() {
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version, timeWindowDaysCsv, " +
                    "exceptionPackageNamesCsv, exceptionKeywordsCsv, " +
                    "exceptionCategoriesCsv, exceptionTitleKeywordsCsv) VALUES " +
                    "('r3', '夜间静默', 1, 'com.example.news', '', 'PROMOTION', 'SILENCE', 60, 1, " +
                    "'MONDAY,TUESDAY', '', '', '', '')",
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 3, true, IntentMigrations.MIGRATION_2_3)

        // 通知表存在且可写
        migrated.execSQL(
            "INSERT INTO notifications (notificationKey, eventId, packageName, channelId, " +
                "postedAtEpochMillis, title, content, categoryHint, sensitiveSignalsCsv, " +
                "hasOpenAction, action, decisionSource, risk, confidence, reasonCode, " +
                "matchedRuleId, decidedAtEpochMillis, latencyMillis) VALUES " +
                "('com.example.delivery|42', 'evt-1', 'com.example.delivery', NULL, 1764561600000, " +
                "'包裹状态更新', '您的包裹已到达配送站', 'LOGISTICS', 'ORDER_ID', 1, " +
                "'ARCHIVE', 'LOCAL_RULE', 'LOW', 'HIGH', 'LOCAL_RULE_MATCHED', 'r3', 1764561600100, 8)",
        )

        migrated.query("SELECT COUNT(*) FROM notifications").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
    }

    @Test
    fun migrate2To3AddsRuleIndices() {
        helper.createDatabase(TEST_DB, 2).use { }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 3, true, IntentMigrations.MIGRATION_2_3)

        val indices = mutableSetOf<String>()
        migrated.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.let(indices::add)
            }
        }

        assertTrue(indices.contains("index_rules_priority"))
        assertTrue(indices.contains("index_rules_enabled"))
        assertTrue(indices.contains("index_notifications_decidedAtEpochMillis"))
        assertTrue(indices.contains("index_notifications_eventId"))
        assertTrue(indices.contains("index_notifications_matchedRuleId"))
    }

    @Test
    fun migrate1To3Chains() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version) VALUES " +
                    "('legacy', '老规则', 1, 'com.example.legacy', '', 'SYSTEM', 'ARCHIVE', 30, 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            3,
            true,
            IntentMigrations.MIGRATION_1_2,
            IntentMigrations.MIGRATION_2_3,
        )

        // 老数据仍在
        migrated.query("SELECT COUNT(*) FROM rules WHERE id = 'legacy'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        // 新表也在
        migrated.query("SELECT COUNT(*) FROM notifications").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    @Test
    fun migrate3To4CreatesRuleSnapshotsTable() {
        helper.createDatabase(TEST_DB, 3).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version) VALUES " +
                    "('r4', '夜间静默', 1, 'com.example.news', '', 'PROMOTION', 'SILENCE', 60, 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 4, true, IntentMigrations.MIGRATION_3_4)

        migrated.execSQL(
            "INSERT INTO rule_snapshots (ruleId, version, savedAtEpochMillis, name, enabled, " +
                "packageNamesCsv, keywordsCsv, categoriesCsv, action, priority) VALUES " +
                "('r4', 1, 1764600000000, '夜间静默', 1, 'com.example.news', '', 'PROMOTION', 'SILENCE', 60)",
        )

        // 主键是 (ruleId, version)，同版本重复写入应被 REPLACE 而不是并存
        migrated.execSQL(
            "INSERT OR REPLACE INTO rule_snapshots (ruleId, version, savedAtEpochMillis, name, enabled, " +
                "packageNamesCsv, keywordsCsv, categoriesCsv, action, priority) VALUES " +
                "('r4', 1, 1764600009999, '夜间静默', 1, 'com.example.news', '', 'PROMOTION', 'SILENCE', 60)",
        )

        migrated.query("SELECT COUNT(*), MAX(savedAtEpochMillis) FROM rule_snapshots").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals(1764600009999L, c.getLong(1))
        }
        // 升级不补历史，存量规则不会凭空多出快照
        migrated.query("SELECT COUNT(*) FROM rules WHERE id = 'r4'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
    }

    @Test
    fun migrate1To4Chains() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, packageNamesCsv, keywordsCsv, " +
                    "categoriesCsv, action, priority, version) VALUES " +
                    "('legacy4', '老规则', 1, 'com.example.legacy', '', 'SYSTEM', 'ARCHIVE', 30, 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            IntentMigrations.MIGRATION_1_2,
            IntentMigrations.MIGRATION_2_3,
            IntentMigrations.MIGRATION_3_4,
        )

        migrated.query("SELECT COUNT(*) FROM rules WHERE id = 'legacy4'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM rule_snapshots").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    private companion object {
        const val TEST_DB = "intent-migration-test.db"
    }
}
