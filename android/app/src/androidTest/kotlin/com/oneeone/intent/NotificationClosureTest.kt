package com.oneeone.intent

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule as NotificationRule
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.AndroidProxyAlertPublisher
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class NotificationClosureTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val prefs = context.getSharedPreferences("intent_user", Context.MODE_PRIVATE)
    private val stores = NotificationTestStores(context)
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val listener = "${context.packageName}/com.oneeone.intent.notification.IntentNotificationListenerService"

    @Test
    fun threeRoundsPostDecideExecutePersistAndShow() {
        val promotionRule = NotificationRule(
            id = "w2d4-promotion",
            name = "W2D4 promotion",
            categories = setOf(NotificationCategory.PROMOTION),
            keywords = setOf("promotion"),
            action = DecisionAction.ARCHIVE,
            priority = 40,
        )
        stores.reset(rules = listOf(promotionRule))
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                enableProtection()
                val nonce = UUID.randomUUID().toString().take(8)
                repeat(3) { index ->
                    val otp = "W2D4-$nonce-otp-$index"
                    val promo = "W2D4-$nonce-promotion-$index"
                    post(otp, "otp test message")
                    post(promo, "promotion test message")

                    compose.waitUntil(timeoutMillis = 15_000) {
                        completedExecution(otp) && completedExecution(promo)
                    }
                    val (otpKey, otpExecution) = storedExecution(otp)
                    val (_, promoExecution) = storedExecution(promo)
                    assertEquals(DecisionAction.PROTECT, otpExecution.action)
                    assertEquals(DecisionSource.SAFETY_POLICY, otpExecution.source)
                    assertEquals(DecisionExecutionStatus.PUBLISHED, otpExecution.status)
                    assertEquals(DecisionAction.ARCHIVE, promoExecution.action)
                    assertEquals(DecisionSource.LOCAL_RULE, promoExecution.source)
                    assertEquals(DecisionExecutionStatus.SKIPPED, promoExecution.status)
                    assertEquals("OTP_PROTECTED", storedRecords().single { it.envelope.title == otp }.decision.reasonCode)
                    assertEquals(promotionRule.id, storedRecords().single { it.envelope.title == promo }.decision.matchedRuleId)
                    assertTrue(notifications.activeNotifications.any {
                        it.tag == otpKey && it.notification.channelId == AndroidProxyAlertPublisher.CHANNEL_ID
                    })

                    if (index == 0) compose.onNodeWithText("收纳箱").performClick()
                    compose.onNodeWithText(otp).performClick()
                    compose.onNodeWithText("代理提醒：已提交系统").assertIsDisplayed()
                    compose.onNodeWithText(otp).assertIsDisplayed()
                    compose.onNodeWithText("通知详情").assertIsDisplayed()
                    compose.onNodeWithContentDescription("返回").performClick()
                }
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    @Test
    fun revokeAndGrantAgainKeepsProtectionPausedUntilUserEnables() {
        stores.reset()
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                enableProtection()
                val nonce = UUID.randomUUID().toString().take(8)
                val before = "W2D5-$nonce-otp-before"
                post(before, "otp test message")
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(before) }

                shell("cmd notification disallow_listener $listener")
                waitForLabel("未授权")
                assertFalse(prefs.getBoolean("protection", true))
                val revoked = "W2D5-$nonce-otp-revoked"
                post(revoked, "otp test message")

                shell("cmd notification allow_listener $listener")
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                assertFalse(prefs.getBoolean("protection", true))
                val paused = "W2D5-$nonce-otp-paused"
                post(paused, "otp test message")
                compose.waitForIdle()

                enableProtection()
                val recovered = "W2D5-$nonce-otp-recovered"
                post(recovered, "otp test message")
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(recovered) }
                assertEquals(DecisionExecutionStatus.PUBLISHED, storedExecution(recovered).second.status)
                val storedTitles = storedRecords()
                    .map { it.envelope.title }
                assertFalse("A notification posted without access was stored", revoked in storedTitles)
                assertFalse("A notification posted during the pause was stored", paused in storedTitles)
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    @Test
    fun disconnectedListenerShowsRecoveryOnHealthScreen() {
        stores.reset()
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                enableProtection()

                // Feed the same connection states as the listener callbacks while access stays granted.
                activity.onActivity { NotificationEventBus.setConnected(false) }
                waitForLabel("已自动暂停")
                compose.onNodeWithText("查看原因").performClick()
                waitForLabel("尝试重连监听")
                compose.onNodeWithText("监听服务已断开，连接恢复后继续保护。").assertIsDisplayed()
                assertTrue(prefs.getBoolean("protection", false))

                activity.onActivity { NotificationEventBus.setConnected(true) }
                waitForLabel("降级运行")
                compose.onNodeWithText("尝试重连监听").assertDoesNotExist()
            }
        } finally {
            shell("cmd notification disallow_listener $listener")
        }
    }

    @Test
    fun duplicateSystemNotificationKeepsOneRecordAndExecution() {
        val nonce = UUID.randomUUID().toString().take(8)
        withEnabledProtection {
            val key = "W3D2-$nonce-otp-repeat"
            post(key, "otp initial")
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution(key) }
            val (_, execution) = storedExecution(key)
            assertEquals(DecisionExecutionStatus.PUBLISHED, execution.status)
            repeat(3) { index -> post(key, "otp update $index") }
            val control = "W3D2-$nonce-otp-fresh"
            post(control, "otp new notice after the updates")
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution(control) }

            val repeatedRecord = storedRecords().single { key in it.envelope.notificationKey }
            assertEquals(execution.eventId, repeatedRecord.envelope.eventId)
            assertEquals("otp initial", repeatedRecord.envelope.content)
            assertEquals(execution, storedExecution(key).second)
        }
    }

    @Test
    fun switchedAccountUsesItsOwnRulesRecordsAndExecutions() {
        val secondAccount = "notification-fixture"
        stores.reset(accountIds = listOf("guest", secondAccount))
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                enableProtection()
                val tag = "account-${UUID.randomUUID().toString().take(8)}"
                val guestTitle = "$tag-otp-guest"
                post(tag, "otp guest fixture", guestTitle)
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(guestTitle) }
                val (key, guestExecution) = storedExecution(guestTitle)

                activity.onActivity {
                    (context.applicationContext as IntentApplication).mainViewModel().loginWithPhone(secondAccount)
                }
                val secondTitle = "$tag-otp-second"
                post(tag, "otp second account fixture", secondTitle)
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(secondTitle) }
                val (secondKey, secondExecution) = storedExecution(secondTitle)
                assertEquals(key, secondKey)
                assertTrue(guestExecution.eventId != secondExecution.eventId)
                assertEquals(guestExecution, stores.executions("guest")[key])
                assertEquals(guestTitle, stores.records("guest").single().envelope.title)
                assertEquals(secondTitle, stores.records(secondAccount).single().envelope.title)

                activity.onActivity {
                    (context.applicationContext as IntentApplication).mainViewModel().clearRecords()
                }
                compose.waitUntil(timeoutMillis = 15_000) {
                    stores.records(secondAccount).isEmpty() && stores.executions(secondAccount).isEmpty()
                }
                assertEquals(guestExecution, stores.executions("guest")[key])
                assertEquals(guestTitle, stores.records("guest").single().envelope.title)
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun groupSummaryIsFilteredButItsChildrenAreStored() {
        withEnabledProtection {
            fun grouped(id: Int, summary: Boolean): StatusBarNotification {
                val notification = Notification.Builder(context, "test-group")
                    .setGroup("fixture")
                    .setGroupSummary(summary)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .apply { if (!summary) setContentTitle("child-$id") }
                    .build()
                return StatusBarNotification(
                    "com.example.fixture", "com.example.fixture", id, "group-$id",
                    Process.myUid(), Process.myPid(), 0, notification, Process.myUserHandle(),
                    System.currentTimeMillis(),
                )
            }

            assertTrue(NotificationEventBus.publishPosted(grouped(1, false)))
            assertFalse(NotificationEventBus.publishPosted(grouped(2, true)))
            assertTrue(NotificationEventBus.publishPosted(grouped(3, false)))
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution("child-3") }
            val rows = storedRecords().filter { it.envelope.packageName == "com.example.fixture" }
            assertEquals(listOf("child-1", "child-3"), rows.map { it.envelope.title }.sorted())
            assertTrue(rows.all { stores.executions().forRecord(it) != null })

            // Also exercise the actual listener. Android may auto-group these four shell posts.
            val prefix = "group-" + UUID.randomUUID().toString().take(8)
            val titles = (1..4).map { "$prefix-otp-$it" }
            titles.forEach { post(it, "otp child") }
            compose.waitUntil(timeoutMillis = 15_000) { titles.all(::completedExecution) }
            val shellRows = storedRecords().filter { it.envelope.packageName == "com.android.shell" }
            assertEquals(titles, shellRows.map { it.envelope.title }.sorted())
        }
    }

    @Test
    fun rejectedDraftStaysEditableAndDoubleSubmitCommitsOneRule() {
        stores.reset()
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            lateinit var model: MainViewModel
            activity.onActivity {
                model = (context.applicationContext as IntentApplication).mainViewModel()
                model.markDraftFromAssistant("促销收纳")
                model.proposeRule("促销收纳")
            }
            compose.waitUntil(timeoutMillis = 10_000) { model.draft.value != null }
            val draft = requireNotNull(model.draft.value)
            activity.onActivity { model.saveDraft(draft.copy(requiresConfirmation = false)) }
            compose.waitUntil(timeoutMillis = 10_000) { model.draftSaveError.value != null }
            assertEquals(draft, model.draft.value)
            assertTrue(model.customEntries.value.isEmpty())
            activity.onActivity {
                model.saveDraft(draft)
                model.saveDraft(draft)
            }
            compose.waitUntil(timeoutMillis = 15_000) {
                model.draft.value == null && !model.savingDraft.value &&
                    model.rules.value.singleOrNull()?.id == model.customEntries.value.singleOrNull()?.id &&
                    model.customEntries.value.size == 1
            }
            assertEquals(null, model.draftSaveError.value)
            assertEquals(model.customEntries.value.single().id, model.rules.value.single().id)
        }
    }

    @Test
    fun scheduledDigestRunsWithoutAnotherIncomingNotification() {
        withEnabledProtection {
            val app = context.applicationContext as IntentApplication
            instrumentation.runOnMainSync {
                app.mainViewModel().apply {
                    setDailyDigest(false)
                    addManualRecord("private title", "private message")
                }
            }
            compose.waitUntil(timeoutMillis = 15_000) { storedRecords().any { it.envelope.title == "private title" } }
            assertFalse(storedRecords().any { it.decision.reasonCode == "DAILY_DIGEST" })
            instrumentation.runOnMainSync {
                app.mainViewModel().apply {
                    val time = java.time.LocalTime.now().plusSeconds(5).withNano(0)
                    setRememberTime(time.toString())
                    setDailyDigest(true)
                }
            }
            compose.waitUntil(timeoutMillis = 20_000) {
                storedRecords().any { it.decision.reasonCode == "DAILY_DIGEST" && completedExecution(it.envelope.title) }
            }
            val digest = storedRecords().single { it.decision.reasonCode == "DAILY_DIGEST" }
            assertEquals("今天收纳 1 条通知，来自 1 个应用。", digest.envelope.content)
            assertEquals(DecisionExecutionStatus.PUBLISHED, storedExecution(digest.envelope.title).second.status)
        }
    }

    @Test
    fun missingSystemNotificationFieldsUseProtectionAndKeepListenerRunning() {
        val nonce = UUID.randomUUID().toString().take(8)
        withEnabledProtection {
            val noFields = "W3D2-$nonce-empty"
            post(noFields, text = "", title = "")
            compose.waitUntil(timeoutMillis = 15_000) {
                storedRecords().any { noFields in it.envelope.notificationKey }
            }
            val missingRecord = storedRecords().single { noFields in it.envelope.notificationKey }
            assertEquals("", missingRecord.envelope.title)
            assertEquals("", missingRecord.envelope.content)
            assertEquals(DecisionAction.PROTECT, missingRecord.decision.action)
            assertEquals(DecisionSource.SAFETY_POLICY, missingRecord.decision.source)
            assertEquals("FIELDS_MISSING_PROTECTED", missingRecord.decision.reasonCode)

            val control = "W3D2-$nonce-otp-control"
            post(control, "otp new notice after the blank one")
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution(control) }
            assertEquals(DecisionExecutionStatus.PUBLISHED, storedExecution(control).second.status)
        }
    }

    private fun withEnabledProtection(test: () -> Unit) {
        stores.reset()
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                enableProtection()
                test()
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    private fun enableProtection() {
        compose.onNodeWithText("开启保护").performClick()
        waitForLabel("降级运行")
        assertTrue(prefs.getBoolean("protection", false))
    }

    private fun waitForLabel(text: String) {
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun completedExecution(title: String): Boolean = lookupExecution(title) != null

    private fun storedExecution(title: String) = checkNotNull(lookupExecution(title)) {
        "Missing persisted execution for $title"
    }

    private fun lookupExecution(title: String): Pair<String, DecisionExecutionResult>? {
        val record = storedRecords().singleOrNull { it.envelope.title == title } ?: return null
        val execution = stores.executions().forRecord(record) ?: return null
        return record.envelope.notificationKey to execution
    }

    private fun storedRecords(): List<NotificationRecord> = stores.records()

    private fun post(tag: String, text: String, title: String = tag) {
        val output = shell("cmd notification post -t '$title' $tag '$text'")
        assertTrue(output, output.contains("posting:"))
    }

    private fun shell(command: String): String {
        // UiAutomation does not parse shell quoting when passed a command directly.
        val (stdout, stdin) = instrumentation.uiAutomation.executeShellCommandRw("sh")
        ParcelFileDescriptor.AutoCloseInputStream(stdout).bufferedReader().use { input ->
            ParcelFileDescriptor.AutoCloseOutputStream(stdin).bufferedWriter().use { output ->
                output.write(command)
                output.newLine()
            }
            return input.readText()
        }
    }
}
