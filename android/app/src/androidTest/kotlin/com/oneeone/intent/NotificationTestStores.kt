package com.oneeone.intent

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.Rule
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.system.DecisionExecutionResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

internal class NotificationTestStores(private val context: Context) {
    private val prefs = context.getSharedPreferences("intent_user", Context.MODE_PRIVATE)
    private val accounts = AccountStores(context)

    fun reset(accountIds: List<String> = listOf("guest"), rules: List<Rule> = emptyList()) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            check(prefs.edit().clear().putBoolean("onboarded", true).apply {
                accountIds.forEach { id ->
                    putBoolean("store_${id}_cleared", true)
                    putBoolean("store_${id}_seeded", true)
                }
            }.commit())
            (context.applicationContext as IntentApplication).viewModelStore.clear()
            NotificationEventBus.discardPending()
        }
        runBlocking {
            for (id in accountIds) {
                val stores = accounts.forAccount(id)
                stores.notifications.clear()
                stores.rules.observeRules().first().forEach { stores.rules.delete(it.id) }
                rules.forEach { stores.rules.save(it) }
            }
        }
    }

    fun records(accountId: String = activeAccount()): List<NotificationRecord> =
        runBlocking { accounts.forAccount(accountId).notifications.observeRecords().first() }

    fun save(record: NotificationRecord, accountId: String = activeAccount()) =
        runBlocking { accounts.forAccount(accountId).notifications.save(record) }

    fun executions(accountId: String = activeAccount()): Map<String, DecisionExecutionResult> =
        DecisionExecutionStore(prefs, accountId).read()

    private fun activeAccount(): String = prefs.getString("identity", "guest") ?: "guest"
}
