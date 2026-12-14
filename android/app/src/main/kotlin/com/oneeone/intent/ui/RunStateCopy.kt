package com.oneeone.intent.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState

/**
 * 首页和运行状态页共用的五态判断。
 *
 * `HealthState` 里 report 的是系统能力，但界面上必须先看「通知访问权限到底给没给」：
 * 没给就是 UNCONFIGURED，否则用户看到的「已暂停」和「没授权」长得一模一样，救不回来。
 */
fun resolveRunState(health: HealthState, accessGranted: Boolean): AppRunState = when {
    !accessGranted -> AppRunState.UNCONFIGURED
    health.appState == AppRunState.DANGER_PAUSED -> AppRunState.DANGER_PAUSED
    else -> health.appState
}

/**
 * 通知访问权限的真实状态。
 *
 * 本包还没声明监听服务时（A 的监听链路尚未接入），连「可申请的入口」都不存在，
 * 这时不拿权限卡住界面，直接认定可用；服务一旦进 manifest，这里就按真实授权判断。
 */
fun hasNotificationAccess(context: Context): Boolean {
    val hasListenerService = runCatching {
        context.packageManager
            .queryIntentServices(
                Intent("android.service.notification.NotificationListenerService"),
                PackageManager.GET_META_DATA,
            )
            .any { it.serviceInfo.packageName == context.packageName }
    }.getOrDefault(false)
    if (!hasListenerService) return true
    return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
}

/** 跳到系统的「通知使用权」页面，用户在那里勾选 Intent。 */
fun openNotificationAccessSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** Opens the system controls for Intent's notification permission and reminder channel. */
fun openNotificationPostingSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * 每一态在状态卡上的说法：只留一句态度 + 一个能点的动作。
 *
 * 卡片上不再挂解释句：四态靠标题和按钮区分就够，说明放在运行状态页里。
 */
data class RunStateCopy(
    val title: String,
    val action: String?,
)

fun runStateCopy(state: AppRunState): RunStateCopy = when (state) {
    AppRunState.UNCONFIGURED -> RunStateCopy(title = "未授权", action = "去开权限")
    AppRunState.READY_PAUSED -> RunStateCopy(title = "已暂停", action = "开启保护")
    AppRunState.RUNNING -> RunStateCopy(title = "保护中", action = "关闭保护")
    AppRunState.DEGRADED -> RunStateCopy(title = "降级运行", action = "关闭保护")
    AppRunState.DANGER_PAUSED -> RunStateCopy(title = "已自动暂停", action = "查看原因")
}
