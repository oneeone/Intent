#!/usr/bin/env bash
set -euo pipefail

# Run from the repository root on a disposable API 34 emulator.
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "34"
app="${1:?Pass the verified httpDebug app APK}"
tests="${2:?Pass the matching instrumentation APK}"
service="${3:?Pass D's local-demo jar from the same commit}"
reports="android/app/build/reports/http-cloud"
mkdir -p "$reports"
git rev-parse HEAD > "$reports/commit.txt"
sha256sum "$app" "$tests" "$service" > "$reports/sha256.txt"
marker="/data/local/tmp/intent-http-cloud-phase"
server_pid=""
instrument_pid=""
stop_server() {
    if [[ -n "$server_pid" ]]; then
        kill "$server_pid" 2>/dev/null || true
        wait "$server_pid" 2>/dev/null || true
        server_pid=""
    fi
}
cleanup() {
    stop_server
    if [[ -n "$instrument_pid" ]]; then kill "$instrument_pid" 2>/dev/null || true; fi
    adb shell rm -f "$marker" >/dev/null 2>&1 || true
}
trap cleanup EXIT
start_server() {
    java -jar "$service" --spring.profiles.active=local-demo --server.address=127.0.0.1 \
        --server.port=8080 --intent.mock-mode="${2:-true}" \
        --intent.rate-limit.capacity="${3:-1000}" --intent.rate-limit.refill-per-second="${4:-1000}" \
        > "$reports/server-$1.log" 2>&1 &
    server_pid=$!
    python3 - <<'PY'
import time,urllib.request
for i in range(120):
    try:
        with urllib.request.urlopen("http://127.0.0.1:8080/api/v1/health",timeout=2) as r:
            if r.status==200:break
    except Exception:pass
    time.sleep(1)
else:raise SystemExit("Service did not become healthy")
PY
}
wait_phase() {
    for ((i=0;i<360;i++)); do
        if [[ "$(adb shell cat "$marker" 2>/dev/null | tr -d '\r')" == "$1" ]]; then return; fi
        if ! kill -0 "$instrument_pid" 2>/dev/null; then
            cat "$reports/instrumentation.log"
            echo "Instrumentation ended before phase $1"
            exit 1
        fi
        sleep 0.5
    done
    echo "Timed out waiting for phase $1"
    exit 1
}
adb install -r "$app"
adb install -r "$tests"
adb shell rm -f "$marker"
start_server initial
adb shell am instrument -w -e class com.oneeone.intent.HttpCloudAppIntegrationTest \
    com.oneeone.intent.http.test/androidx.test.runner.AndroidJUnitRunner \
    > "$reports/instrumentation.log" 2>&1 &
instrument_pid=$!
wait_phase offline-ready
stop_server
echo "Host service stopped" > "$reports/offline.txt"
adb shell "echo offline > $marker"
wait_phase recovery-ready
start_server recovered
echo "Host service restarted with a fresh H2 store and signing key" > "$reports/recovery.txt"
adb shell "echo recovered > $marker"
wait_phase unavailable-ready
stop_server
start_server unavailable false
adb shell "echo unavailable > $marker"
wait_phase rate-ready
stop_server
start_server rate true 1 0.01
adb shell "echo rate > $marker"
wait "$instrument_pid"
instrument_pid=""
cat "$reports/instrumentation.log"
grep -Eq '^OK \(1 test\)' "$reports/instrumentation.log"
grep -q 'INTENT_HTTP_CLOUD compile=OK cloudOff=ZERO_CALLS offline=LOCAL_FALLBACK recovery=OK duplicate=UNCHANGED auth401=CLEARED unavailable503=FALLBACK rate429=RETRY_AFTER' "$reports/instrumentation.log"
# Cross-check successful app requests against D's actual request-id log.
python3 - "$reports" <<'PY'
import pathlib,re,sys
p=pathlib.Path(sys.argv[1])
app=(p/"instrumentation.log").read_text()
server="\n".join(f.read_text() for f in p.glob("server-*.log"))
rows=re.findall(r"INTENT_HTTP_CALL operation=(compile|classify) code=OK requestId=([A-Za-z0-9_.-]{1,64})",app)
assert any(kind=="compile" for kind,_ in rows)
assert any(kind=="classify" for kind,_ in rows)
for kind,request_id in rows:
    assert any(request_id in line and "operation="+kind in line and "status=200" in line for line in server.splitlines()),(kind,request_id)
(p/"request-id-check.txt").write_text("App and actual Spring request IDs matched\n")
PY
