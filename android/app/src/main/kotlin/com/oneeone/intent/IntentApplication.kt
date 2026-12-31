package com.oneeone.intent

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.notification.NotificationProtectionPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class IntentApplication : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    internal val cloudRuntime by lazy {
        AppCloudRuntime(BuildConfig.HTTP_CLOUD_ENABLED, BuildConfig.HTTP_CLOUD_BASE_URL)
    }

    // The listener can start this process before an Activity exists. Both entry points use the same collector.
    internal fun mainViewModel(): MainViewModel =
        ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(this))
            .get(MainViewModel::class.java)

    override fun onCreate() {
        super.onCreate()
        val protection = NotificationProtectionPreference(this)
        CoroutineScope(Dispatchers.Main.immediate).launch {
            NotificationEventBus.connectionState.collect { connected ->
                if (connected && protection.enabled) mainViewModel().bootstrap()
            }
        }
    }
}
