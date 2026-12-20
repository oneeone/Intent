$ErrorActionPreference = "Stop"

# 固定在 Android 14 AOSP 模拟器执行，避免把厂商 ROM 能力写进演示结论。
$packageName = "com.oneeone.intent"
$listener = "$packageName/com.oneeone.intent.notification.IntentNotificationListenerService"

adb wait-for-device | Out-Null
$booted = (adb shell getprop sys.boot_completed).Trim()
if ($booted -ne "1") { throw "Android 模拟器尚未完成启动" }

adb shell pm clear $packageName | Out-Null
adb shell pm grant $packageName android.permission.POST_NOTIFICATIONS | Out-Null
adb shell cmd notification allow_listener $listener | Out-Null
adb shell am start -n "$packageName/.MainActivity" | Out-Null

Write-Output "Intent demo emulator is ready"
Write-Output "package=$packageName"
Write-Output "listener=$listener"
Write-Output "verification=Android AOSP API 34 emulator"
Write-Output "reset=pm clear + notification permission + listener permission"
