#!/usr/bin/env bash
set -euo pipefail

# Run from android/ on the disposable CI emulator.
if [[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != "1" ]]; then
    echo "This test requires a disposable Android emulator."
    exit 1
fi
if [[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" != "34" ]]; then
    echo "This test requires an Android 14 (API 34) emulator."
    exit 1
fi

report_dir="app/build/reports/notification-recovery"
mkdir -p "$report_dir"
runner="com.oneeone.intent.test/androidx.test.runner.AndroidJUnitRunner"
test_class="com.oneeone.intent.NotificationRestartTest"
app_apk="${1:?Pass the app APK produced by Android verify}"
test_apk="${2:?Pass the instrumentation APK produced by Android verify}"
sha256sum "$app_apk" | tee "$report_dir/apk-sha256.txt"
git rev-parse HEAD | tee "$report_dir/commit.txt"

run_suite() {
    local selector="$1" report="$report_dir/$2.log"
    adb shell am instrument -w -e class "$selector" "$runner" | tee "$report"
    grep -Eq '^OK \([1-9][0-9]* tests?\)' "$report"
}

run_phase() {
    run_suite "$test_class#$1" "$1"
}

adb install -r "$app_apk"
adb install -r "$test_apk"
run_suite com.oneeone.intent.ui.KeyScreensTest#ruleSaveWaitsForCommitAndAllowsRetryAfterFailure draft-save
run_suite com.oneeone.intent.NotificationClosureTest closure
run_suite com.oneeone.intent.NotificationBatchTest batch
run_phase storeEnabledProtectionAndProcessedNotification

adb shell am force-stop com.oneeone.intent
if [[ -n "$(adb shell pidof com.oneeone.intent || true)" ]]; then
    echo "Intent's process still exists after force-stop."
    exit 1
fi
echo "Intent process stopped before listener recovery" | tee "$report_dir/listener-restart.log"
run_phase restoreEnabledAfterProcessRestartThenPause

boot_id_before="$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')"
adb reboot
timeout 180 bash -c '
    adb wait-for-device
    until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" == "1" ]]; do
        sleep 2
    done
'
boot_id_after="$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')"
if [[ -z "$boot_id_before" || -z "$boot_id_after" || "$boot_id_before" == "$boot_id_after" ]]; then
    echo "Android did not report a new boot ID."
    exit 1
fi
echo "Android boot ID changed" | tee "$report_dir/emulator-reboot.log"
adb shell input keyevent 82
run_phase userPauseSurvivesEmulatorRebootAndCanBeReenabled
