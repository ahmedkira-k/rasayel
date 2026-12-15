#!/usr/bin/env bash
# Google Play screenshots: switch the emulator to Arabic, run StoreShotsTest, pull the PNGs.
# Runs from android/ inside android-emulator-runner. Usage: bash ../.github/scripts/store-shots.sh
set -u
log() { echo "[$(date +%T)] $*"; }

ready() { # the framework answers and the launcher is up
  for _ in $(seq 1 90); do
    adb shell pm path android >/dev/null 2>&1 \
      && [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] \
      && adb shell dumpsys window 2>/dev/null | grep -q mCurrentFocus && return 0
    sleep 2
  done
  return 1
}

# Arabic system UI (status bar, notification shade, launcher). The app is right-to-left either way.
if adb root >/dev/null 2>&1; then
  sleep 3; adb wait-for-device
  adb shell "setprop persist.sys.locale ar-EG; setprop ctl.restart zygote"
  sleep 10; adb wait-for-device
  ready && sleep 15 || log "framework slow to come back after the locale change"
  adb unroot >/dev/null 2>&1; sleep 3; adb wait-for-device; ready
fi
log "locale: $(adb shell getprop persist.sys.locale | tr -d '\r') · $(adb shell wm size | tr -d '\r')"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

./gradlew --no-daemon connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.ahmedkirak.rasayel.StoreShotsTest \
  -Pandroid.testInstrumentationRunnerArguments.storeShots=1 || { log "test failed"; touch ../shots-failed; }
adb pull /data/local/tmp/shots ../shots || touch ../shots-failed
ls -la ../shots 2>/dev/null
