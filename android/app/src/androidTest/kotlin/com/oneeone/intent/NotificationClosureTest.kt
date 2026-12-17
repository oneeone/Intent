package com.oneeone.intent

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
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
import com.oneeone.intent.notification.NotificationAccessController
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
        assertTrue(prefs.edit().clear()
            .putBoolean("onboarded", true)
            .putBoolean("protection", true)
            .putBoolean("store_guest_cleared", true)
            .putString("store_guest_rules", LocalStore.encodeRules(listOf(promotionRule)))
            .commit())
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                val nonce = UUID.randomUUID().toString().take(8)
                repeat(3) { index ->
                    val otp = "W2D4-$nonce-otp-$index"
                    val promo = "W2D4-$nonce-promotion-$index"
                    post(otp, "otp test message")
                    post(promo, "promotion test message")

                    compose.waitUntil(timeoutMillis = 15_000) {
                        completedExecution(otp) && completedExecution(promo)
                    }
                    val (otpId, otpExecution) = storedExecution(otp)
                    val (_, promoExecution) = storedExecution(promo)
                    assertEquals(DecisionAction.PROTECT, otpExecution.action)
                    assertEquals(DecisionSource.SAFETY_POLICY, otpExecution.source)
                    assertEquals(DecisionExecutionStatus.PUBLISHED, otpExecution.status)
                    assertEquals(DecisionAction.ARCHIVE, promoExecution.action)
                    assertEquals(DecisionSource.LOCAL_RULE, promoExecution.source)
                    assertEquals(DecisionExecutionStatus.SKIPPED, promoExecution.status)
                    assertTrue(notifications.activeNotifications.any {
                        it.tag == otpId && it.notification.channelId == AndroidProxyAlertPublisher.CHANNEL_ID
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
        assertTrue(prefs.edit().clear()
            .putBoolean("onboarded", true)
            .putBoolean("store_guest_cleared", true)
            .commit())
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
                val storedTitles = LocalStore.decodeRecords(prefs.getString("store_guest_records", "[]") ?: "[]")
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
        assertTrue(prefs.edit().clear()
            .putBoolean("onboarded", true)
            .putBoolean("store_guest_cleared", true)
            .commit())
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
    fun androidListenerServiceRebindsWithAccessStillGranted() {
        val component = requireNotNull(ComponentName.unflattenFromString(listener))
        val packages = context.packageManager
        val previousState = packages.getComponentEnabledSetting(component)
        val access = NotificationAccessController(context)
        val nonce = UUID.randomUUID().toString().take(8)

        withEnabledProtection {
            try {
                val before = "W3D1-$nonce-otp-before-service-stop"
                post(before, "otp fixture")
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(before) }

                packages.setComponentEnabledSetting(
                    component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
                )
                compose.waitUntil(timeoutMillis = 25_000) { !NotificationEventBus.connectionState.value }
                waitForLabel("已自动暂停")
                assertTrue("Listener access must survive the service stop", access.isAccessGranted())
                assertTrue(prefs.getBoolean("protection", false))
                val disconnected = "W3D1-$nonce-otp-during-service-stop"
                post(disconnected, "otp fixture")

                packages.setComponentEnabledSetting(component, previousState, PackageManager.DONT_KILL_APP)
                access.requestReconnect()
                compose.waitUntil(timeoutMillis = 25_000) { NotificationEventBus.connectionState.value }
                waitForLabel("降级运行")
                val after = "W3D1-$nonce-otp-after-service-start"
                post(after, "otp fixture")
                compose.waitUntil(timeoutMillis = 15_000) { completedExecution(after) }

                assertEquals(DecisionExecutionStatus.PUBLISHED, storedExecution(after).second.status)
                assertFalse(storedRecords().any { it.envelope.title == disconnected })
            } finally {
                packages.setComponentEnabledSetting(component, previousState, PackageManager.DONT_KILL_APP)
            }
        }
    }

    @Test
    fun duplicateSystemNotificationKeepsOneRecordAndExecution() {
        val nonce = UUID.randomUUID().toString().take(8)
        withEnabledProtection {
            val key = "W3D2-$nonce-otp-repeat"
            post(key, "otp initial")
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution(key) }
            val (eventId, execution) = storedExecution(key)
            assertEquals(DecisionExecutionStatus.PUBLISHED, execution.status)
            repeat(3) { index -> post(key, "otp update $index") }
            val control = "W3D2-$nonce-otp-fresh"
            post(control, "otp new notice after the updates")
            compose.waitUntil(timeoutMillis = 15_000) { completedExecution(control) }

            val repeatedRecord = storedRecords().single { key in it.envelope.notificationKey }
            assertEquals(eventId, repeatedRecord.envelope.eventId)
            assertEquals("otp initial", repeatedRecord.envelope.content)
            assertEquals(execution, storedExecution(key).second)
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
        assertTrue(prefs.edit().clear()
            .putBoolean("onboarded", true)
            .putBoolean("store_guest_cleared", true)
            .commit())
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
        val json = prefs.getString("store_guest_records", null) ?: return null
        val eventId = LocalStore.decodeRecords(json).singleOrNull { it.envelope.title == title }
            ?.envelope?.eventId ?: return null
        val execution = LocalStore.decodeDecisionExecutions(json)[eventId] ?: return null
        return eventId to execution
    }

    private fun storedRecords(): List<NotificationRecord> =
        LocalStore.decodeRecords(prefs.getString("store_guest_records", "[]").orEmpty())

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
