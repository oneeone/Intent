package com.oneeone.intent.system

import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.VerificationLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthStateReducerTest {
    private val ready = SystemCapabilitySnapshot(
        protectionEnabled = true,
        notificationAccessGranted = true,
        policyAccessGranted = true,
        notificationPostingGranted = true,
        listenerConnected = true,
        preSilenceAvailable = true,
        proxyAlertAvailable = true,
        verificationLevel = VerificationLevel.FAKE_ONLY,
    )

    @Test
    fun `missing notification access is unconfigured`() {
        val state = HealthStateReducer.reduce(
            ready.copy(notificationAccessGranted = false, listenerConnected = false),
        )

        assertEquals(AppRunState.UNCONFIGURED, state.appState)
    }

    @Test
    fun `disabled protection is ready paused`() {
        val state = HealthStateReducer.reduce(ready.copy(protectionEnabled = false))

        assertEquals(AppRunState.READY_PAUSED, state.appState)
    }

    @Test
    fun `enabled protection with disconnected listener is danger paused`() {
        val state = HealthStateReducer.reduce(ready.copy(listenerConnected = false))

        assertEquals(AppRunState.DANGER_PAUSED, state.appState)
    }

    @Test
    fun `missing auxiliary capability is degraded`() {
        val state = HealthStateReducer.reduce(ready.copy(preSilenceAvailable = false))

        assertEquals(AppRunState.DEGRADED, state.appState)
    }

    @Test
    fun `missing notification posting permission is degraded`() {
        val state = HealthStateReducer.reduce(
            ready.copy(notificationPostingGranted = false, proxyAlertAvailable = false),
        )

        assertEquals(AppRunState.DEGRADED, state.appState)
    }

    @Test
    fun `all capabilities available is running`() {
        val state = HealthStateReducer.reduce(ready)

        assertEquals(AppRunState.RUNNING, state.appState)
    }

    @Test
    fun `limitations are de-duplicated without changing order`() {
        val state = HealthStateReducer.reduce(ready.copy(limitations = listOf("A", "B", "A")))

        assertEquals(listOf("A", "B"), state.limitations)
    }
}
