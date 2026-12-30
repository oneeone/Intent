package com.oneeone.intent

import android.app.NotificationManager
import android.os.Bundle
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
import com.oneeone.intent.notification.NotificationProtectionPreference
import com.oneeone.intent.system.SystemDiagnostics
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
    private val stores = NotificationTestStores(context)
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val listener = "${context.packageName}/com.oneeone.intent.notification.IntentNotificationListenerService"

    @Test
    fun batchOfTwentyNotificationsIsProcessedWithoutDuplicateRecords() {
        stores.reset()
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                compose.waitUntil(timeoutMillis = 20_000) { NotificationEventBus.connectionState.value }
                waitForLabel("已暂停")
                compose.onNodeWithText("开启保护").performClick()
                waitForLabel("降级运行")

                val nonce = UUID.randomUUID().toString().take(8)
                val titles = (0 until 20).map { "W3D3-$nonce-otp-$it" }
                val startedAt = System.currentTimeMillis()
                titles.forEach { title -> post(title, "otp batch fixture") }

                compose.waitUntil(timeoutMillis = 30_000) {
                    val executions = stores.executions()
                    stores.records().count { record ->
                        record.envelope.title in titles &&
                            executions.forRecord(record)?.status == DecisionExecutionStatus.PUBLISHED
                    } == titles.size
                }
                val elapsed = System.currentTimeMillis() - startedAt
                val batchRecords = stores.records().filter { it.envelope.title in titles }
                assertEquals(titles.size, batchRecords.size)
                assertEquals(titles.size, batchRecords.map { it.envelope.notificationKey }.toSet().size)
                assertTrue(batchRecords.all { it.decision.action == DecisionAction.PROTECT })
                activity.onActivity {
                    val viewModel = (context.applicationContext as IntentApplication).mainViewModel()
                    val enabled = NotificationProtectionPreference(context).enabled
                    val diagnostics = SystemDiagnostics.capture(viewModel.healthState.value, enabled).asText()
                    instrumentation.sendStatus(0, Bundle().apply {
                        putString("stream", "\nINTENT_BATCH_DIAGNOSTICS count=${titles.size} elapsedMs=$elapsed\n$diagnostics")
                    })
                }
            }
        } finally {
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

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
