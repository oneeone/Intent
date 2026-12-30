package com.oneeone.intent.system

import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.VerificationLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformCapabilityTest {
    private fun snapshot(enabled: Boolean = false) = SystemCapabilitySnapshot(
        protectionEnabled = enabled,
        notificationAccessGranted = true,
        policyAccessGranted = true,
        notificationPostingGranted = true,
        listenerConnected = true,
        preSilenceAvailable = false,
        proxyAlertAvailable = true,
        verificationLevel = VerificationLevel.FAKE_ONLY,
    )

    @Test
    fun `fake capability toggles protection through shared reducer`() = runBlocking {
        val capability = FakePlatformCapability(snapshot())

        assertEquals(AppRunState.READY_PAUSED, capability.healthState.value.appState)
        capability.setProtectionEnabled(true)

        assertTrue(capability.protectionEnabled.value)
        assertEquals(AppRunState.DEGRADED, capability.healthState.value.appState)
    }

    @Test
    fun `fake snapshot can simulate listener failure`() = runBlocking {
        val capability = FakePlatformCapability(snapshot(enabled = true))

        capability.updateSnapshot(snapshot(enabled = true).copy(listenerConnected = false))

        assertEquals(AppRunState.DANGER_PAUSED, capability.healthState.value.appState)
    }

    @Test
    fun `fake publisher records proxy alert`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val capability = FakePlatformCapability(snapshot(), publisher)
        val request = ProxyAlertRequest(7, "重要通知", "验证码即将过期")

        val result = capability.publishProxyAlert(request)

        assertEquals(CapabilityResult.Success, result)
        assertEquals(listOf(request), publisher.published)
    }

    @Test
    fun `fake capability rejects invalid proxy alert before publisher`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val capability = FakePlatformCapability(snapshot(), publisher)

        val result = capability.publishProxyAlert(ProxyAlertRequest(8, " ", "验证码即将过期"))

        assertTrue(result is CapabilityResult.Failure && result.recoverable)
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `fake capability does not invoke publisher when proxy alert is unavailable`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val capability = FakePlatformCapability(
            snapshot().copy(proxyAlertAvailable = false),
            publisher,
        )

        val result = capability.publishProxyAlert(ProxyAlertRequest(9, "重要通知", "验证码即将过期"))

        assertTrue(result is CapabilityResult.Unsupported)
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `android implementation accepts replaceable probe and publisher`() = runBlocking {
        var current = snapshot(enabled = false)
        val publisher = FakeProxyAlertPublisher()
        val capability = AndroidPlatformCapability(
            probe = SystemCapabilityProbe { enabled -> current.copy(protectionEnabled = enabled) },
            proxyAlertPublisher = publisher,
        )

        capability.setProtectionEnabled(true)
        assertTrue(capability.protectionEnabled.value)
        assertEquals(AppRunState.DEGRADED, capability.healthState.value.appState)

        current = current.copy(notificationAccessGranted = false, listenerConnected = false)
        capability.refreshHealth()
        assertFalse(capability.healthState.value.notificationAccessGranted)
        assertEquals(AppRunState.UNCONFIGURED, capability.healthState.value.appState)
    }

    @Test
    fun `android implementation rejects invalid proxy alert before publisher`() = runBlocking {
        val publisher = FakeProxyAlertPublisher()
        val capability = AndroidPlatformCapability(
            probe = SystemCapabilityProbe { enabled -> snapshot(enabled) },
            proxyAlertPublisher = publisher,
        )

        val result = capability.publishProxyAlert(ProxyAlertRequest(10, "重要通知", ""))

        assertTrue(result is CapabilityResult.Failure && result.recoverable)
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun `android implementation does not arm protection before access is granted`() {
        val unavailable = snapshot(enabled = true).copy(
            notificationAccessGranted = false,
            listenerConnected = false,
        )
        val capability = AndroidPlatformCapability(
            probe = SystemCapabilityProbe { unavailable },
            proxyAlertPublisher = FakeProxyAlertPublisher(),
            initialProtectionEnabled = true,
        )

        assertFalse(capability.protectionEnabled.value)
        assertEquals(AppRunState.UNCONFIGURED, capability.healthState.value.appState)
    }

    @Test
    fun `disconnected listener keeps armed intent but reports recoverable failure`() = runBlocking {
        val disconnected = snapshot().copy(listenerConnected = false)
        val capability = AndroidPlatformCapability(
            probe = SystemCapabilityProbe { enabled -> disconnected.copy(protectionEnabled = enabled) },
            proxyAlertPublisher = FakeProxyAlertPublisher(),
        )

        val result = capability.setProtectionEnabled(true)

        assertTrue(capability.protectionEnabled.value)
        assertEquals(AppRunState.DANGER_PAUSED, capability.healthState.value.appState)
        assertTrue(result is CapabilityResult.Failure && result.recoverable)
    }

    @Test
    fun `transient disconnect resumes but permission revoke requires a new opt in`() = runBlocking {
        var detected = snapshot(enabled = true)
        var persisted = true
        val capability = AndroidPlatformCapability(
            probe = SystemCapabilityProbe { enabled -> detected.copy(protectionEnabled = enabled) },
            proxyAlertPublisher = FakeProxyAlertPublisher(),
            initialProtectionEnabled = persisted,
            persistProtection = { persisted = it },
            readProtection = { persisted },
        )
        detected = detected.copy(listenerConnected = false)
        capability.refreshHealth()
        assertEquals(AppRunState.DANGER_PAUSED, capability.healthState.value.appState)
        assertTrue(persisted)

        detected = detected.copy(listenerConnected = true)
        capability.refreshHealth()
        assertEquals(AppRunState.DEGRADED, capability.healthState.value.appState)

        // Revocation can be observed before the listener disconnect callback arrives.
        detected = detected.copy(notificationAccessGranted = false)
        capability.refreshHealth()
        assertEquals(AppRunState.UNCONFIGURED, capability.healthState.value.appState)
        assertFalse(capability.healthState.value.listenerConnected)
        assertFalse(persisted)

        detected = detected.copy(notificationAccessGranted = true)
        capability.refreshHealth()
        assertEquals(AppRunState.READY_PAUSED, capability.healthState.value.appState)
        assertEquals(CapabilityResult.Success, capability.setProtectionEnabled(true))
        assertTrue(persisted)
        assertEquals(AppRunState.DEGRADED, capability.healthState.value.appState)
    }

    @Test
    fun `diagnostics report preserves state and explicit device boundary`() {
        val report = SystemDiagnostics.capture(
            healthState = HealthStateReducer.reduce(snapshot(enabled = true)),
            protectionEnabled = true,
            generatedAtEpochMillis = 123L,
        )

        assertEquals(AppRunState.DEGRADED, report.appState)
        assertEquals(VerificationLevel.FAKE_ONLY, report.verificationLevel)
        assertTrue(report.protectionEnabled)
        assertTrue(report.asText().contains("verificationLevel=FAKE_ONLY"))
    }
}
