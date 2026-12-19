package com.oneeone.intent

import android.app.NotificationManager
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.DecisionExecutionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NotificationBatchTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val prefs = context.getSharedPreferences("intent_user", Context.MODE_PRIVATE)
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val listener = "${context.packageName}/com.oneeone.intent.notification.IntentNotificationListenerService"

    @Test
    fun batchOfTwentyNotificationsIsProcessedWithoutDuplicateRecords() {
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
                compose.onNodeWithText("开启保护").performClick()
                waitForLabel("降级运行")

                val nonce = UUID.randomUUID().toString().take(8)
                val titles = (0 until 20).map { "W3D3-$nonce-otp-$it" }
                val startedAt = System.currentTimeMillis()
                titles.forEach { title -> post(title, "otp batch fixture") }

                compose.waitUntil(timeoutMillis = 30_000) {
                    records().count { record -> record.envelope.title in titles } == titles.size
                }
                val elapsed = System.currentTimeMillis() - startedAt
                val batchRecords = records().filter { it.envelope.title in titles }
                assertEquals(titles.size, batchRecords.size)
                assertEquals(titles.size, batchRecords.map { it.envelope.notificationKey }.toSet().size)
                assertTrue(batchRecords.all { it.decision.action == DecisionAction.PROTECT })
                assertTrue(batchRecords.all { executions()[it.envelope.eventId]?.status == DecisionExecutionStatus.PUBLISHED })
                println("INTENT_BATCH_DIAGNOSTICS count=${titles.size} elapsedMs=$elapsed")
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    private fun records() = LocalStore.decodeRecords(prefs.getString("store_guest_records", "[]").orEmpty())
    private fun executions() = LocalStore.decodeDecisionExecutions(prefs.getString("store_guest_records", "[]").orEmpty())

    private fun waitForLabel(label: String) {
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun post(title: String, text: String) {
        val output = shell("cmd notification post -t '$title' $title '$text'")
        assertTrue(output, output.contains("posting:"))
    }

    private fun shell(command: String): String {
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
