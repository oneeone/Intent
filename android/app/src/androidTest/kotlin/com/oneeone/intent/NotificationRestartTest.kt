package com.oneeone.intent

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule as NotificationRule
import com.oneeone.intent.notification.NotificationAccessController
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.AndroidProxyAlertPublisher
import com.oneeone.intent.system.DecisionExecutionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Each method runs in its own instrumentation process, in the order set by the CI script. */
@RunWith(AndroidJUnit4::class)
class NotificationRestartTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val prefs = context.getSharedPreferences("intent_user", Context.MODE_PRIVATE)
    private val stores = NotificationTestStores(context)
    private val checkpoints = context.getSharedPreferences("restart_test", Context.MODE_PRIVATE)

    @Test
    fun storeEnabledProtectionAndProcessedNotification() {
        val archivePromotion = NotificationRule(
            id = "restart-promotion",
            name = "Restart promotion",
            keywords = setOf("promotion"),
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.ARCHIVE,
            priority = 40,
        )
        stores.reset(rules = listOf(archivePromotion))
        check(prefs.edit().putString("remember_time", "00:00").commit())
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener ${context.packageName}/com.oneeone.intent.notification.IntentNotificationListenerService")

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForListener()
            waitForLabel("已暂停")
            compose.onNodeWithText("开启保护").performClick()
            waitForLabel("降级运行")
            post(FIRST_TITLE, "promotion fixture")
            assertArchive(FIRST_TITLE)
            post(FIRST_OTP, "otp fixture")
            compose.waitUntil(timeoutMillis = 20_000) {
                execution(FIRST_OTP)?.status == DecisionExecutionStatus.PUBLISHED
            }
            val firstOtpExecution = checkNotNull(execution(FIRST_OTP))
            compose.waitUntil(timeoutMillis = 15_000) {
                execution(DIGEST)?.status == DecisionExecutionStatus.PUBLISHED
            }
            val digestKey = checkNotNull(record(DIGEST)).envelope.notificationKey
            val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
            val alert = manager.activeNotifications.single { it.tag == digestKey }
            assertEquals(DIGEST, alert.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("今天收纳 1 条通知，来自 1 个应用。",
                alert.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            // Leave a Room record without an execution to exercise recovery in the next process.
            manager.cancel(digestKey, digestKey.hashCode())
            DecisionExecutionStore(prefs, "guest").write(stores.executions() - digestKey)
            check(prefs.edit().putBoolean("restart_fixture", true).commit())
            assertTrue(checkpoints.edit().putInt("seed_pid", Process.myPid())
                .putString("digest_event_id", eventId(DIGEST))
                .putString("first_event_id", eventId(FIRST_TITLE))
                .putString("first_otp_event_id", firstOtpExecution.eventId)
                .putLong("first_otp_execution_time", firstOtpExecution.finishedAtEpochMillis)
                .commit())
        }
    }

    @Test
    fun restoreEnabledAfterProcessRestartThenPause() {
        assertNotEquals(checkpoints.getInt("seed_pid", -1), Process.myPid())
        val originalEventId = checkNotNull(checkpoints.getString("first_event_id", null))
        assertTrue(prefs.getBoolean("protection", false))
        val access = NotificationAccessController(context)
        assertTrue("Listener permission must survive the process restart", access.isAccessGranted())

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForListener()
            assertTrue("Android must reconnect the restarted listener", access.currentStatus().ready)
            waitForLabel("降级运行")
            assertArchive(FIRST_TITLE)
            compose.waitUntil(timeoutMillis = 20_000) {
                execution(DIGEST)?.status == DecisionExecutionStatus.PUBLISHED
            }
            val restoredDigest = checkNotNull(execution(DIGEST))
            assertEquals(checkpoints.getString("digest_event_id", null), restoredDigest.eventId)
            val originalOtp = checkNotNull(record(FIRST_OTP))
            val originalOtpKey = originalOtp.envelope.notificationKey
            val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
            notifications.cancel(originalOtpKey, originalOtpKey.hashCode())
            post(FIRST_TITLE, "promotion fixture updated")
            post(FIRST_OTP, "otp fixture updated")
            post(SECOND_TITLE, "promotion fixture")
            assertArchive(SECOND_TITLE)
            assertEquals(restoredDigest, execution(DIGEST))
            assertEquals(originalEventId, eventId(FIRST_TITLE))
            val originalExecution = checkNotNull(execution(FIRST_OTP))
            assertEquals(checkpoints.getString("first_otp_event_id", null), originalExecution.eventId)
            assertEquals(checkpoints.getLong("first_otp_execution_time", -1), originalExecution.finishedAtEpochMillis)
            assertEquals(originalOtp, record(FIRST_OTP))
            assertFalse(notifications.activeNotifications.any { it.tag == originalOtpKey })

            val otp = "W3D1-otp-after-listener-restart"
            post(otp, "otp fixture")
            compose.waitUntil(timeoutMillis = 20_000) {
                execution(otp)?.status == DecisionExecutionStatus.PUBLISHED
            }
            val reminderTag = checkNotNull(record(otp)).envelope.notificationKey
            assertTrue(notifications.activeNotifications.any {
                it.tag == reminderTag && it.notification.channelId == AndroidProxyAlertPublisher.CHANNEL_ID
            })

            compose.onNodeWithText("关闭保护").performClick()
            waitForLabel("已暂停")
            assertFalse(prefs.getBoolean("protection", true))
        }
    }

    @Test
    fun userPauseSurvivesEmulatorRebootAndCanBeReenabled() {
        assertFalse(prefs.getBoolean("protection", true))
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForListener()
            waitForLabel("已暂停")
            val postedWhilePaused = "W2D7-otp-paused"
            post(postedWhilePaused, "otp fixture")
            compose.onNodeWithText("开启保护").performClick()
            waitForLabel("降级运行")
            val postedAfterEnabling = "W2D7-otp-resumed"
            post(postedAfterEnabling, "otp fixture")
            compose.waitUntil(timeoutMillis = 20_000) {
                execution(postedAfterEnabling)?.status == DecisionExecutionStatus.PUBLISHED
            }
            assertFalse(stores.records().any { it.envelope.title == postedWhilePaused })
        }
    }

    private fun assertArchive(title: String) {
        compose.waitUntil(timeoutMillis = 20_000) {
            execution(title) != null
        }
        val execution = checkNotNull(execution(title))
        assertEquals(DecisionAction.ARCHIVE, execution.action)
        assertEquals(DecisionSource.LOCAL_RULE, execution.source)
        assertEquals(DecisionExecutionStatus.SKIPPED, execution.status)
    }

    private fun waitForListener() {
        compose.waitUntil(timeoutMillis = 30_000) { NotificationEventBus.connectionState.value }
    }

    private fun waitForLabel(label: String) {
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun record(title: String) = stores.records().singleOrNull { it.envelope.title == title }
    private fun eventId(title: String): String? = record(title)?.envelope?.eventId
    private fun execution(title: String) = record(title)?.let(stores.executions()::forRecord)

    private fun post(title: String, text: String) {
        val output = shell("cmd notification post -t $title $title '$text'")
        assertTrue(output, output.contains("posting:"))
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    private companion object {
        const val DIGEST = "今日收纳摘要"
        const val FIRST_TITLE = "W2D6-promotion-before-restart"
        const val FIRST_OTP = "W2D6-otp-before-restart"
        const val SECOND_TITLE = "W2D6-promotion-after-restart"
    }
}
