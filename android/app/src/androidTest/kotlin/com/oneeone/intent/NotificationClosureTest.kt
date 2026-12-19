package com.oneeone.intent

import android.app.NotificationManager
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule as NotificationRule
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.AndroidProxyAlertPublisher
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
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

    private fun completedExecution(title: String): Boolean = lookupExecution(title) != null

    private fun storedExecution(title: String) = checkNotNull(lookupExecution(title)) {
        "Missing persisted execution for $title"
    }

    private fun lookupExecution(title: String): Pair<String, DecisionExecutionResult>? {
        val json = prefs.getString("store_guest_records", null) ?: return null
        val record = LocalStore.decodeRecords(json).singleOrNull { it.envelope.title == title } ?: return null
        val execution = LocalStore.decodeDecisionExecutions(json)[record.envelope.notificationKey] ?: return null
        return record.envelope.notificationKey to execution
    }

    private fun post(tag: String, text: String) {
        val output = shell("cmd notification post -t $tag $tag '$text'")
        assertTrue(output, output.contains("posting:"))
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }
}
