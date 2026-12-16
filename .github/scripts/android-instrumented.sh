#!/usr/bin/env bash
# Runs the app's on-device tests (android/app/src/androidTest) on a booted emulator.
# Usage, from android/:  bash ../.github/scripts/android-instrumented.sh
#
# Two things here keep emulator trouble from showing up as a failed test:
# - The emulator is kept from suspending its CPU (see keep_awake). The Doze test turns the
#   screen off and forces deep idle; on API 29 the emulator then sometimes fell asleep for
#   good and the run hung until the job's time limit, with nothing in the log.
# - A watchdog: if no test starts or finishes for WATCHDOG_MIN minutes, it saves what the
#   device was doing (watchdog.log, printed below) and stops the run, so a stuck run fails in
#   minutes with its cause instead of after 40 minutes with none.
set -u
WATCHDOG_MIN=${WATCHDOG_MIN:-8}
DEVICE_LOG=../device.log

# Kernel wake lock, as root (emulator images allow adb root). This only stops the CPU from
# suspending; Android's Doze and alarm rules still apply, so the Doze test still tests them.
keep_awake() {
  adb root >/dev/null 2>&1 && adb wait-for-device
  if adb shell 'echo rasayel-ci > /sys/power/wake_lock' 2>/dev/null; then
    echo "emulator: kernel wake lock held"
  else
    echo "emulator: could not hold a kernel wake lock (no root?), going on without"
  fi
}

progress() { grep -c "TestRunner.*\(started\|finished\):" "$DEVICE_LOG" 2>/dev/null || echo 0; }

device_report() {
  echo "=== $(date +%T) no test started or finished for $WATCHDOG_MIN minutes"
  echo "--- last test lines"; grep "TestRunner" "$DEVICE_LOG" | tail -5
  echo "--- adb answers?"; timeout 20 adb shell echo yes || echo "no answer from adb"
  echo "--- kernel wake locks"; timeout 20 adb shell cat /sys/power/wake_lock
  echo "--- power"; timeout 20 adb shell dumpsys power | grep -iE "mWakefulness|mIsPowered|mStayOn|mDeviceIdleMode|Display Power|mHoldingWakeLockSuspendBlocker|mHoldingDisplaySuspendBlocker"
  echo "--- doze"; timeout 20 adb shell dumpsys deviceidle | grep -E "mState=|mLightState=|mForceIdle|mDeepEnabled|mScreenOn"
  local pid; pid=$(timeout 20 adb shell pidof app.rasayel.debug | tr -d '\r')
  echo "--- test process: ${pid:-not running}"
  if [ -n "$pid" ]; then
    # Java stacks of every thread in the test process (shows what the stuck test waits on).
    timeout 30 adb shell "debuggerd -j $pid" 2>/dev/null | grep -vE "^\s*$" | head -250
  fi
  echo "--- recent device log"; timeout 20 adb logcat -d -t 80 2>/dev/null
}

watchdog() { # $1 = pid of the gradle run
  local last; last=$(progress); local quiet=0
  while kill -0 "$1" 2>/dev/null; do
    sleep 30
    local now; now=$(progress)
    if [ "$now" != "$last" ]; then last=$now; quiet=0; continue; fi
    quiet=$((quiet + 30))
    if [ "$quiet" -ge $((WATCHDOG_MIN * 60)) ]; then
      device_report > ../watchdog.log 2>&1
      touch ../instrumented-stuck
      pkill -TERM -P "$1"; kill -TERM "$1"
      return
    fi
  done
}

keep_awake # before the device log starts: adb root restarts adbd, which ends a running logcat
adb logcat -c
nohup adb logcat -v time TestRunner:I DeviceIdleController:I AlarmManager:W ActivityManager:W \
  AndroidRuntime:E Rasayel:V '*:S' > "$DEVICE_LOG" 2>&1 &
./gradlew --no-daemon connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.timeout_msec=300000 &
gradle=$!
watchdog "$gradle" &
wd=$!
wait "$gradle"; rc=$?
kill "$wd" 2>/dev/null
if [ -f ../instrumented-stuck ]; then
  echo "::error::the on-device tests stopped making progress; what the device was doing:"
  cat ../watchdog.log
  exit 1
fi
exit "$rc"
