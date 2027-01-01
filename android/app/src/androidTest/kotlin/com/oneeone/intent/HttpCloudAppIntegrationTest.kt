package com.oneeone.intent

import android.app.NotificationManager
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.Rule as NotificationRule
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.DecisionExecutionStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Runs only against the real Spring process controlled by verify_android_http_cloud.sh. */
@RunWith(AndroidJUnit4::class)
class HttpCloudAppIntegrationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app get() = context.applicationContext as IntentApplication
    private val stores = NotificationTestStores(context)
    private val runtime get() = app.cloudRuntime
    private val listener get() = "${context.packageName}/com.oneeone.intent.notification.IntentNotificationListenerService"
    private val marker = "/data/local/tmp/intent-http-cloud-phase"

    @Test fun pagesAndSystemIngressUseTheRealHttpSessionAcrossServiceRecovery() {
        assumeTrue(BuildConfig.HTTP_CLOUD_ENABLED)
        stores.reset(rules = listOf(NotificationRule(
            id = "http-local", name = "本地优先", keywords = setOf("local-match"),
            action = DecisionAction.ALERT, priority = 70,
        )))
        // A temporary synthetic account remains in this instrumentation process only.
        val username = "fixture-" + UUID.randomUUID().toString().take(8)
        val password = UUID.randomUUID().toString()
        assertTrue(runBlocking { runtime.connect(username, password, true) }.connected)
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("cmd notification allow_listener $listener")
        val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(20_000) { NotificationEventBus.connectionState.value }
                compose.onNodeWithText("开启保护").performClick()
                val vm = app.mainViewModel()
                compose.waitUntil(20_000) {
                    context.getSharedPreferences("intent_user", android.content.Context.MODE_PRIVATE)
                        .getBoolean("protection", false) && vm.healthState.value.listenerConnected
                }
                // The page callback and listener both receive the Application's production assembly.
                compose.runOnIdle { vm.setCloudAi(false) }
                val off = callCount()
                post("http-off", "unclassified fixture")
                waitRecord("http-off")
                assertEquals(off, callCount())

                compose.runOnIdle { vm.setCloudAi(true); vm.proposeRule("把促销通知收起来") }
                compose.waitUntil(15_000) { vm.draft.value != null || vm.compileFailure.value != null }
                assertNull(vm.compileFailure.value)
                val draft = checkNotNull(vm.draft.value)
                assertTrue(draft.requiresConfirmation)
                assertTrue(vm.rules.value.none { it.id != "http-local" })
                assertTrue(runtime.calls.value.any { it.operation == "compile" && it.code == "OK" && it.requestId != null })
                // A rule draft remains pending until the actual confirmation callback is invoked.
                compose.runOnIdle { vm.saveDraft(draft) }
                compose.waitUntil(15_000) { vm.draft.value == null && !vm.savingDraft.value }

                post("http-online", "包裹配送中")
                waitRecord("http-online")
                assertEquals(DecisionSource.CLOUD_SUGGESTION, record("http-online").decision.source)
                assertEquals(DecisionAction.ARCHIVE, record("http-online").decision.action)
                post("http-otp", "验证码 135790")
                waitRecord("http-otp")
                assertEquals(DecisionAction.PROTECT, record("http-otp").decision.action)
                assertEquals("OTP_PROTECTED", record("http-otp").decision.reasonCode)
                assertTrue(stores.executions().values.any {
                    it.eventId == record("http-otp").envelope.eventId && it.status == DecisionExecutionStatus.PUBLISHED
                })

                shell("echo offline-ready > $marker")
                awaitMarker("offline")
                post("http-down-local", "local-match fixture")
                post("http-down-default", "unclassified fixture")
                waitRecord("http-down-local")
                waitRecord("http-down-default")
                assertEquals(DecisionSource.LOCAL_RULE, record("http-down-local").decision.source)
                assertEquals(DecisionAction.ALERT, record("http-down-local").decision.action)
                assertEquals(DecisionAction.PROTECT, record("http-down-default").decision.action)
                assertTrue(runtime.calls.value.any { it.code in setOf("NETWORK_UNREACHABLE", "TIMEOUT") })
                val before = listOf(record("http-down-local"), record("http-down-default"))
                val oldExecutions = stores.executions()
                shell("echo recovery-ready > $marker")
                awaitMarker("recovered")

                // A restarted demo service has a new signing key. The old token must be rejected and cleared.
                post("http-expired", "unclassified fixture")
                waitRecord("http-expired")
                assertFalse(runtime.state.value.connected)
                assertTrue(runtime.calls.value.any { it.code == "UNAUTHORIZED" })
                assertEquals(DecisionAction.PROTECT, record("http-expired").decision.action)
                assertTrue(runBlocking { runtime.connect(username, password, true) }.connected)
                val count = callCount()
                post("http-down-local", "local-match updated")
                post("http-down-default", "unclassified updated")
                // A new event is used as a barrier after the two repeated notifications.
                post("http-recovered", "包裹配送中")
                waitRecord("http-recovered")
                assertEquals(count + 1, callCount())
                assertEquals(before, listOf(record("http-down-local"), record("http-down-default")))
                for (old in before) {
                    val key = old.envelope.notificationKey
                    assertEquals(oldExecutions[key], stores.executions()[key])
                }
                assertEquals(DecisionSource.CLOUD_SUGGESTION, record("http-recovered").decision.source)
                assertEquals(stores.records().size, stores.records().map { it.envelope.notificationKey }.distinct().size)
                shell("echo unavailable-ready > $marker")
                awaitMarker("unavailable")
                assertTrue(runBlocking { runtime.connect(username, password, true) }.connected)
                compose.runOnIdle { vm.proposeRule("把促销通知收起来") }
                compose.waitUntil(15_000) { vm.compileFailure.value != null }
                assertTrue(checkNotNull(vm.compileFailure.value).retryable)
                post("http-503-local", "local-match fixture")
                waitRecord("http-503-local")
                assertEquals(DecisionSource.LOCAL_RULE, record("http-503-local").decision.source)
                assertTrue(runtime.calls.value.any { it.code == "SERVICE_UNAVAILABLE" })

                shell("echo rate-ready > $marker")
                awaitMarker("rate")
                assertTrue(runBlocking { runtime.connect(username, password, true) }.connected)
                post("http-rate-first", "包裹配送中")
                waitRecord("http-rate-first")
                assertEquals(DecisionSource.CLOUD_SUGGESTION, record("http-rate-first").decision.source)
                post("http-rate-second", "unclassified fixture")
                waitRecord("http-rate-second")
                assertEquals(DecisionAction.PROTECT, record("http-rate-second").decision.action)
                assertTrue(runtime.calls.value.any { it.code == "RATE_LIMITED" && (it.retryAfterSeconds ?: 0) > 0 })
                val evidence = buildString {
                    appendLine("INTENT_HTTP_CLOUD compile=OK cloudOff=ZERO_CALLS offline=LOCAL_FALLBACK recovery=OK duplicate=UNCHANGED auth401=CLEARED unavailable503=FALLBACK rate429=RETRY_AFTER")
                    runtime.calls.value.forEach { c ->
                        appendLine("INTENT_HTTP_CALL operation=${c.operation} code=${c.code} requestId=${c.requestId ?: "none"}")
                    }
                }
                instrumentation.sendStatus(0, android.os.Bundle().apply {
                    putString("stream", "\n$evidence")
                })
            }
        } finally {
            runtime.disconnect()
            notifications.cancelAll()
            shell("cmd notification disallow_listener $listener")
        }
    }

    private fun callCount() = runtime.calls.value.count { it.operation == "classify" }
    private fun record(title: String) = stores.records().single { it.envelope.title == title }
    private fun waitRecord(title: String) {
        compose.waitUntil(20_000) {
            val row = stores.records().firstOrNull { it.envelope.title == title }
            row != null && stores.executions()[row.envelope.notificationKey]?.eventId == row.envelope.eventId
        }
    }
    private fun awaitMarker(value: String) {
        val deadline = System.currentTimeMillis() + 90_000
        while (System.currentTimeMillis() < deadline) {
            if (shell("cat $marker").trim() == value) return
            Thread.sleep(300)
        }
        error("Host phase did not arrive")
    }
    private fun post(tag: String, content: String) {
        val output = shell("cmd notification post -t '$tag' '$tag' '$content'")
        assertTrue(output, output.contains("posting:"))
    }
    private fun shell(command: String): String {
        // UiAutomation does not interpret quotes or redirection in a direct command.
        val (stdout, stdin) = instrumentation.uiAutomation.executeShellCommandRw("sh")
        return ParcelFileDescriptor.AutoCloseInputStream(stdout).bufferedReader().use { input ->
            ParcelFileDescriptor.AutoCloseOutputStream(stdin).bufferedWriter().use { output ->
                output.write(command)
                output.newLine()
            }
            input.readText()
        }
    }
}
