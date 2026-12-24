package com.oneeone.intent.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAccessControllerTest {
    @Test
    fun `access is granted only when this application package is enabled`() {
        assertTrue(
            hasNotificationAccess(
                packageName = "com.oneeone.intent",
                enabledPackages = setOf("com.example.other", "com.oneeone.intent"),
            ),
        )
        assertFalse(
            hasNotificationAccess(
                packageName = "com.oneeone.intent",
                enabledPackages = setOf("com.example.other"),
            ),
        )
    }

    @Test
    fun `blank package name never reports notification access`() {
        assertFalse(hasNotificationAccess("", setOf("")))
        assertFalse(hasNotificationAccess("   ", setOf("   ")))
    }

    @Test
    fun `listener status is ready only when permission and connection are both available`() {
        assertTrue(NotificationListenerStatus(accessGranted = true, listenerConnected = true).ready)
        assertFalse(NotificationListenerStatus(accessGranted = true, listenerConnected = false).ready)
        assertFalse(NotificationListenerStatus(accessGranted = false, listenerConnected = true).ready)
        assertFalse(NotificationListenerStatus(accessGranted = false, listenerConnected = false).ready)
    }

    @Test
    fun `event bus retains the latest listener connection state`() {
        try {
            NotificationEventBus.setConnected(false)
            assertFalse(NotificationEventBus.connectionState.value)

            NotificationEventBus.setConnected(true)
            assertTrue(NotificationEventBus.connectionState.value)
        } finally {
            NotificationEventBus.setConnected(false)
        }
    }
}
