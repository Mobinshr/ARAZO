#!/usr/bin/env bash
set -Eeuo pipefail

WORKSPACE="${GITHUB_WORKSPACE:-$PWD}"
DIAGNOSTICS="$WORKSPACE/android-api29-diagnostics.txt"
TEST_LOG="$WORKSPACE/android-api29-tests.log"
LOGCAT="$WORKSPACE/android-api29-logcat.txt"
mkdir -p "$(dirname "$DIAGNOSTICS")"
: > "$DIAGNOSTICS"
: > "$TEST_LOG"
: > "$LOGCAT"

capture_runtime_diagnostics() {
  local result="${1:-unknown}"
  {
    echo
    echo "=== Final instrumentation exit code: $result ==="
    echo "=== ADB devices ==="
    adb devices -l || true
    echo "=== ARAZO app/test processes ==="
    adb shell ps -A | grep -E 'com\.mobinsharifi\.arazo' || true
    echo "=== Relevant activities ==="
    adb shell dumpsys activity activities | grep -E 'ResumedActivity|mResumedActivity|com\.mobinsharifi\.arazo' | tail -n 60 || true
    echo "=== Request thread dumps (SIGQUIT) ==="
    for package in com.mobinsharifi.arazo.debug com.mobinsharifi.arazo.debug.test; do
      pids="$(adb shell pidof "$package" 2>/dev/null | tr -d '\r' || true)"
      for pid in $pids; do
        echo "SIGQUIT package=$package pid=$pid"
        adb shell kill -3 "$pid" || true
      done
    done
  } >> "$DIAGNOSTICS" 2>&1
  sleep 2
  adb logcat -d -v threadtime > "$LOGCAT" 2>/dev/null || true
  {
    echo
    echo "=== Full logcat saved to android-api29-logcat.txt ==="
    cat "$LOGCAT"
  } >> "$DIAGNOSTICS"
}
trap 'status=$?; trap - EXIT; capture_runtime_diagnostics "$status"' EXIT

{
  echo "=== ADB server ==="
  adb start-server
  echo "=== Wait for emulator ==="
  if ! timeout 300 adb wait-for-device; then
    echo "ADB did not detect the API 29 emulator within five minutes."
    adb devices -l || true
    exit 1
  fi

  echo "=== Wait for Android boot ==="
  boot_complete=""
  for attempt in $(seq 1 60); do
    boot_complete="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    if [ "$boot_complete" = "1" ]; then
      break
    fi
    sleep 5
  done
  if [ "$boot_complete" != "1" ]; then
    echo "Android emulator did not finish booting."
    adb devices -l || true
    exit 1
  fi

  echo "=== Device details ==="
  adb devices -l
  adb shell getprop ro.build.version.release
  adb shell getprop ro.build.version.sdk

  echo "=== WebView provider ==="
  adb shell dumpsys webviewupdate || true
  echo "=== Installed WebView / Chrome packages ==="
  adb shell pm list packages | grep -Ei 'webview|chrome' || true

  echo "=== Clear logcat ==="
  adb logcat -c || true
} 2>&1 | tee -a "$DIAGNOSTICS"

echo "=== Run isolated Android API 29 instrumentation suite ==="
set +e
timeout --signal=TERM --kill-after=30s 20m ./gradlew --no-daemon connectedDebugAndroidTest --stacktrace --console=plain 2>&1 | tee "$TEST_LOG"
test_exit_code=${PIPESTATUS[0]}
set -e

echo "Android API 29 instrumentation exit code: $test_exit_code" | tee -a "$DIAGNOSTICS"
exit "$test_exit_code"
