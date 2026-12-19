package com.oneeone.intent.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel
import com.oneeone.intent.notification.NotificationAccessController
import com.oneeone.intent.notification.NotificationProtectionPreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun interface SystemCapabilityProbe {
    fun snapshot(protectionEnabled: Boolean): SystemCapabilitySnapshot
}

/** 读取 Android 当前权限与通知监听连接状态，不做业务状态判断。 */
class AndroidSystemCapabilityProbe(context: Context) : SystemCapabilityProbe {
    private val appContext = context.applicationContext
    private val accessController = NotificationAccessController(appContext)
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun snapshot(protectionEnabled: Boolean): SystemCapabilitySnapshot {
        val listenerStatus = accessController.currentStatus()
        // A connected NotificationListenerService is authoritative evidence that Android
        // accepted notification access. Settings propagation can lag the service callback.
        val accessGranted = listenerStatus.accessGranted || listenerStatus.listenerConnected
        val postingGranted = canPostNotifications(appContext)
        val channelBlocked = notificationManager.isProxyAlertChannelBlocked()
        val policyGranted = notificationManager.isNotificationPolicyAccessGranted
        val limitations = buildList {
            add("AOSP 不支持通知到达前静音；当前只能在通知监听回调后处理")
            add("系统能力仅完成 API 探测，项目无真机，仍需设备验证")
            if (protectionEnabled && accessGranted && !listenerStatus.listenerConnected) {
                add("通知访问已授权，但监听服务尚未连接；保护已安全暂停")
            }
            if (!policyGranted) add("未授予勿扰策略权限，无法调整系统勿扰策略")
            if (!postingGranted) add("通知发送权限不可用，代理提醒无法发布")
            if (postingGranted && channelBlocked) add("代理提醒通道已关闭")
        }

        return SystemCapabilitySnapshot(
            protectionEnabled = protectionEnabled,
            notificationAccessGranted = accessGranted,
            policyAccessGranted = policyGranted,
            notificationPostingGranted = postingGranted,
            listenerConnected = listenerStatus.listenerConnected,
            preSilenceAvailable = false,
            proxyAlertAvailable = postingGranted && !channelBlocked,
            verificationLevel = VerificationLevel.DEVICE_REQUIRED,
            limitations = limitations,
        )
    }
}

/** Android 生产实现；可通过构造参数替换 probe/publisher 做 JVM 测试。 */
class AndroidPlatformCapability(
    private val probe: SystemCapabilityProbe,
    private val proxyAlertPublisher: ProxyAlertPublisher,
    initialProtectionEnabled: Boolean = false,
    private val persistProtection: (Boolean) -> Unit = {},
    private val readProtection: (() -> Boolean)? = null,
) : PlatformCapability {
    constructor(context: Context) : this(context, NotificationProtectionPreference(context))

    private constructor(context: Context, preference: NotificationProtectionPreference) : this(
        probe = AndroidSystemCapabilityProbe(context),
        proxyAlertPublisher = AndroidProxyAlertPublisher(context),
        initialProtectionEnabled = preference.enabled,
        persistProtection = preference::setEnabled,
        readProtection = { preference.enabled },
    )

    private val initialSnapshot = probe.snapshot(initialProtectionEnabled)
    private val mutableProtectionEnabled = MutableStateFlow(
        initialProtectionEnabled && initialSnapshot.notificationAccessGranted,
    )
    override val protectionEnabled: StateFlow<Boolean> = mutableProtectionEnabled.asStateFlow()

    private val mutableHealthState = MutableStateFlow(
        HealthStateReducer.reduce(
            initialSnapshot.copy(protectionEnabled = mutableProtectionEnabled.value),
        ),
    )
    override val healthState: StateFlow<HealthState> = mutableHealthState.asStateFlow()

    init {
        if (initialProtectionEnabled && !initialSnapshot.notificationAccessGranted) persistProtection(false)
    }

    override suspend fun refreshHealth() {
        val requested = mutableProtectionEnabled.value && readProtection?.invoke() != false
        val detected = probe.snapshot(requested)
        updateProtection(requested && detected.notificationAccessGranted, detected)
    }

    override suspend fun setProtectionEnabled(enabled: Boolean): CapabilityResult {
        val detected = probe.snapshot(enabled)
        if (enabled && !detected.notificationAccessGranted) {
            updateProtection(false, detected)
            return CapabilityResult.Failure("请先授予通知访问权限", recoverable = true)
        }

        updateProtection(enabled, detected)
        return if (enabled && !detected.listenerConnected) {
            CapabilityResult.Failure("通知监听服务尚未连接，已进入安全暂停", recoverable = true)
        } else {
            CapabilityResult.Success
        }
    }

    private fun updateProtection(enabled: Boolean, detected: SystemCapabilitySnapshot) {
        if (mutableProtectionEnabled.value != enabled) {
            persistProtection(enabled)
            mutableProtectionEnabled.value = enabled
        }
        mutableHealthState.value = HealthStateReducer.reduce(detected.copy(protectionEnabled = enabled))
    }

    override suspend fun publishProxyAlert(request: ProxyAlertRequest): CapabilityResult {
        refreshHealth()
        if (!protectionEnabled.value || !healthState.value.listenerConnected) {
            return CapabilityResult.Failure("保护已暂停或监听未连接", recoverable = true)
        }
        if (!healthState.value.notificationAccessGranted) {
            return CapabilityResult.Failure("通知访问权限不可用", recoverable = true)
        }
        if (!healthState.value.notificationPostingGranted) {
            return CapabilityResult.Failure("通知发送权限不可用", recoverable = true)
        }
        if (!healthState.value.proxyAlertAvailable) {
            return CapabilityResult.Unsupported("代理提醒通道已关闭")
        }
        request.validationFailure()?.let { return it }
        return proxyAlertPublisher.publish(request)
    }
}

class AndroidProxyAlertPublisher(context: Context) : ProxyAlertPublisher {
    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @SuppressLint("MissingPermission")
    override suspend fun publish(request: ProxyAlertRequest): CapabilityResult {
        if (!canPostNotifications(appContext)) {
            return CapabilityResult.Failure("通知发送权限不可用", recoverable = true)
        }
        request.validationFailure()?.let { return it }

        return runCatching {
            ensureChannel()
            if (notificationManager.isProxyAlertChannelBlocked()) {
                return CapabilityResult.Failure("代理提醒通道已关闭", recoverable = true)
            }
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(request.title)
                .setContentText(request.content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(request.content))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setTimeoutAfter(PROXY_ALERT_LIFETIME_MS)
                .build()
            NotificationManagerCompat.from(appContext).notify(request.notificationTag, request.notificationId, notification)
        }.fold(
            onSuccess = { CapabilityResult.Success },
            onFailure = {
                CapabilityResult.Failure(
                    reason = "代理提醒发布失败",
                    recoverable = true,
                )
            },
        )
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Intent 代理提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "在原通知无法可靠预静音时，由 Intent 发布的重要提醒"
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "intent_proxy_alerts"
        private const val PROXY_ALERT_LIFETIME_MS = 60_000L
    }
}

private fun NotificationManager.isProxyAlertChannelBlocked(): Boolean =
    getNotificationChannel(AndroidProxyAlertPublisher.CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE

internal fun canPostNotifications(context: Context): Boolean {
    val runtimePermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    return runtimePermissionGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}
