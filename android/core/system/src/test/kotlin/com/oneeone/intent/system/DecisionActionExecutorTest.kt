package com.oneeone.intent.system

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.RiskLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionActionExecutorTest {
    private val ready = FakePlatformCapability.defaultFakeSnapshot().copy(protectionEnabled = true)

    @Test
    fun `protect and alert publish a generic reminder and retain the decision source`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val executor = DecisionActionExecutor(FakePlatformCapability(ready, publisher))

        val protect = executor.execute("android|protect", decision(DecisionAction.PROTECT, DecisionSource.SAFETY_POLICY))
        val alert = executor.execute("android|alert", decision(DecisionAction.ALERT))

        assertEquals(DecisionExecutionStatus.PUBLISHED, protect.status)
        assertEquals(DecisionExecutionStatus.PUBLISHED, alert.status)
        assertEquals(DecisionSource.SAFETY_POLICY, protect.source)
        assertEquals(DecisionSource.LOCAL_RULE, alert.source)
        assertEquals(listOf("android|protect", "android|alert"), publisher.published.map { it.notificationTag })
        assertEquals("event-PROTECT", protect.eventId)
        assertTrue(publisher.published.all { it.content == "请查看原应用通知。" })
    }

    @Test
    fun `silence archive and defer do not publish a reminder`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val executor = DecisionActionExecutor(FakePlatformCapability(ready, publisher))

        for (action in listOf(DecisionAction.SILENCE, DecisionAction.ARCHIVE, DecisionAction.DEFER)) {
            val outcome = executor.execute("android|fixture", decision(action))
            assertEquals(action, outcome.action)
            assertEquals(DecisionExecutionStatus.SKIPPED, outcome.status)
        }
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `paused detached and revoked listeners never publish`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val blockedStates = listOf(
            ready.copy(protectionEnabled = false),
            ready.copy(listenerConnected = false),
            ready.copy(notificationAccessGranted = false),
        )
        for (snapshot in blockedStates) {
            val executor = DecisionActionExecutor(FakePlatformCapability(snapshot, publisher))
            assertEquals(
                DecisionExecutionStatus.SKIPPED,
                executor.execute("android|fixture", decision(DecisionAction.ALERT)).status,
            )
        }
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `denied posting and unsupported proxy are recorded separately`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val denied = DecisionActionExecutor(
            FakePlatformCapability(ready.copy(notificationPostingGranted = false), publisher),
        ).execute("android|fixture", decision(DecisionAction.ALERT))
        val unsupported = DecisionActionExecutor(
            FakePlatformCapability(ready.copy(proxyAlertAvailable = false), publisher),
        ).execute("android|fixture", decision(DecisionAction.ALERT))

        assertEquals(DecisionExecutionStatus.FAILED, denied.status)
        assertEquals(DecisionExecutionStatus.UNSUPPORTED, unsupported.status)
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `publisher failure is retained in the execution result`() = runBlocking {
        val publisher = FakeProxyAlertPublisher(CapabilityResult.Failure("代理提醒通道已关闭", recoverable = true))
        val executor = DecisionActionExecutor(FakePlatformCapability(ready, publisher))

        val result = executor.execute("android|fixture", decision(DecisionAction.ALERT))

        assertEquals(DecisionExecutionStatus.FAILED, result.status)
        assertEquals("代理提醒通道已关闭", result.reason)
    }

    private fun decision(action: DecisionAction, source: DecisionSource = DecisionSource.LOCAL_RULE) = DecisionResult(
        eventId = "event-${action.name}",
        action = action,
        source = source,
        risk = RiskLevel.LOW,
        confidence = ConfidenceLevel.HIGH,
        reasonCode = "TEST",
        decidedAtEpochMillis = 1,
    )
}
