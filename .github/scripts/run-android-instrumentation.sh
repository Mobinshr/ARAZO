#!/usr/bin/env bash
set -Eeuo pipefail

DIAGNOSTICS="${GITHUB_WORKSPACE:-$PWD}/android-api29-diagnostics.txt"
TEST_LOG="${GITHUB_WORKSPACE:-$PWD}/android-api29-tests.log"
mkdir -p "$(dirname "$DIAGNOSTICS")"
: > "$DIAGNOSTICS"
: > "$TEST_LOG"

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
    adb logcat -d -v threadtime || true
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

set +e
timeout --signal=TERM --kill-after=30s 20m ./gradlew --no-daemon connectedDebugAndroidTest --stacktrace > "$TEST_LOG" 2>&1
test_exit_code=$?
set -e

cat "$TEST_LOG" | tee -a "$DIAGNOSTICS"

{
  echo
  echo "=== Instrumentation result: $test_exit_code ==="
  echo "=== ADB devices after tests ==="
  adb devices -l || true
  echo "=== WebView provider after tests ==="
  adb shell dumpsys webviewupdate || true
  echo "=== Android logcat ==="
  adb logcat -d -v threadtime || true
} 2>&1 | tee -a "$DIAGNOSTICS"

echo "Android API 29 instrumentation exit code: $test_exit_code"
exit "$test_exit_code"
