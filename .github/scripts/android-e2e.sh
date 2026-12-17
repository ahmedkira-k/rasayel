#!/usr/bin/env bash
# End-to-end checks that can't run inside the app's own test process, because they
# restart the phone, reinstall the app, kill it, or take a permission back.
# Runs against a booted emulator (or device) with adb. Usage, from android/:
#   bash ../.github/scripts/android-e2e.sh app/build/outputs/apk/debug/app-debug.apk
set -u
APK=${1:-app/build/outputs/apk/debug/app-debug.apk}
PKG=app.rasayel.debug
ACT=$PKG/io.github.ahmedkirak.rasayel.MainActivity
fails=0; passed=0

log()  { echo "[$(date +%T)] $*"; }
pass() { passed=$((passed + 1)); log "PASS  $1"; }
fail() { fails=$((fails + 1)); log "FAIL  $1"; }
check() { local name=$1; shift; if "$@"; then pass "$name"; else fail "$name"; fi; }

alarm_lines() { adb shell dumpsys alarm | grep "Alarm{" | grep "$PKG"; }
has_alarm() { for _ in $(seq 1 20); do alarm_lines >/dev/null && return 0; sleep 1; done; return 1; }
# For alarms booked by a broadcast receiver (boot, app update, permission change): Android
# delivers those broadcasts from a queue that can lag a minute or more on a slow emulator
# right after a reboot, so wait for the alarm itself rather than a fixed time.
booked_within() { local s=$1; for _ in $(seq 1 "$s"); do alarm_lines >/dev/null && return 0; sleep 1; done; return 1; }
diag() { # what the system and the app said, when a receiver check fails
  log "diag: the app's package state (a stopped app gets no broadcasts):"
  adb shell dumpsys package "$PKG" 2>/dev/null | grep -E "stopped=|notLaunched=" | head -3
  log "diag: pending broadcasts mentioning the app or boot:"
  adb shell dumpsys activity broadcasts 2>/dev/null | grep -E "BOOT_COMPLETED|MY_PACKAGE_REPLACED|EXACT_ALARM|$PKG" | head -15
  log "diag: app log:"
  adb logcat -d -s Rasayel:* AndroidRuntime:E 2>/dev/null | tail -15
}
check_receiver() { local name=$1 secs=$2; if booked_within "$secs"; then pass "$name"; else fail "$name"; diag; fi; }
no_alarm()  { for _ in $(seq 1 10); do alarm_lines >/dev/null || return 0; sleep 1; done; return 1; }
running()   { adb shell pidof "$PKG" >/dev/null; }
launch()    { adb shell am start -W -n "$ACT" >/dev/null; sleep 3; }
state()     { adb shell run-as "$PKG" cat files/state.json 2>/dev/null; }
wait_boot() {
  timeout 240 adb wait-for-device || return 1
  for _ in $(seq 1 120); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && return 0
    sleep 2
  done
  return 1
}
# What's on screen (accessibility tree). ui_hides needs the home title in the dump, so a failed dump can't pass it.
ui_dump()  { adb shell uiautomator dump /sdcard/rasayel-ui.xml >/dev/null 2>&1; adb shell cat /sdcard/rasayel-ui.xml 2>/dev/null; }
ui_shows() { for _ in $(seq 1 6); do ui_dump | grep -qF "$1" && return 0; sleep 2; done; return 1; }
ui_hides() { local d; for _ in $(seq 1 6); do d=$(ui_dump); echo "$d" | grep -qF "لعلّها رسالة ليك" && ! echo "$d" | grep -qF "$1" && return 0; sleep 2; done; return 1; }
crashes() { adb logcat -d -b crash | grep -c "$PKG" || true; }
setup() {
  adb shell locksettings set-disabled true >/dev/null 2>&1
  adb shell svc power stayon true
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null
  adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM allow
}

log "install $APK"
adb uninstall "$PKG" >/dev/null 2>&1
adb install -r "$APK" >/dev/null || { log "install failed"; exit 1; }
setup
adb logcat -c

# TC-E01: a fresh install books its first alarm as soon as the app is opened
launch
check "TC-E01 first launch books an alarm" has_alarm
check "TC-E02 state.json written on first launch" sh -c "adb shell run-as $PKG ls files/state.json >/dev/null 2>&1"

# TC-E03: force-stop wipes the app's alarms (Android rule); opening the app books again
adb shell am force-stop "$PKG"
check "TC-E03a force-stop clears the alarm" no_alarm
launch
check "TC-E03b reopening books it again" has_alarm

# TC-E04: reboot: the boot receiver books the alarm without the app being opened
# Wait first: TC-E03a force-stopped the app, which puts it in Android's "stopped" state, and the
# launch in TC-E03b took it out again, but Android writes that to disk only about 10 s later.
# Rebooting sooner can bring the app back stopped, and Android sends a stopped app no broadcasts,
# which fits the API 34 runs where the boot, update and permission checks below all failed
# together. The diagnostics print the app's stopped= flag if this ever fails again.
sleep 15
log "rebooting..."
adb reboot
timeout 60 adb wait-for-disconnect >/dev/null 2>&1 # don't mistake the old, still-running system for the new one
if wait_boot; then
  setup
  check_receiver "TC-E04 alarm booked again after reboot" 180
  check "TC-E05 app not opened by the reboot (receiver only)" sh -c "! adb shell dumpsys activity activities | grep -q 'ResumedActivity.*$PKG'"
else
  fail "TC-E04 emulator did not come back after reboot"
fi

# TC-E06: app update (reinstall over itself): MY_PACKAGE_REPLACED books the alarm
adb install -r "$APK" >/dev/null
check_receiver "TC-E06 alarm booked after an app update" 90

# TC-E07: exact-alarm permission taken back and given again: books again on the grant broadcast
adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM deny
sleep 3
adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM allow
check_receiver "TC-E07 alarm booked again when exact alarms are allowed" 90

# TC-E08: without exact-alarm permission the app still works (inexact alarm)
adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM deny
sleep 2
launch
check "TC-E08 inexact alarm when exact alarms are refused" has_alarm

# TC-E13: the home screen asks for what's missing under the on/off switch, and each row goes away
# once it's allowed. A fresh install shows the card ("popup"), and adb leaves the overlay off.
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "${SDK:-0}" -ge 31 ]; then # older Android always allows exact alarms: no row to check
  check "TC-E13a home asks for exact alarms when refused" ui_shows "عشان الرسايل توصل في معادها"
fi
check "TC-E13b home asks for the card's overlay permission" ui_shows "عشان الكارت يظهر على الشاشة"
adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM allow
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell input keyevent KEYCODE_HOME
launch # back to the app: it checks the permissions again
check "TC-E13c exact-alarm row gone once allowed" ui_hides "عشان الرسايل توصل في معادها"
check "TC-E13d overlay row gone once allowed" ui_hides "عشان الكارت يظهر على الشاشة"
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW default

# TC-E09: notifications permission taken away: the app opens and keeps scheduling, no crash
adb shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null
launch
adb shell input keyevent KEYCODE_BACK # dismiss the permission prompt if it shows
check "TC-E09 app runs with notifications refused" running
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null

# TC-E10: a corrupt state.json does not stop the app
adb shell am force-stop "$PKG"
adb shell "run-as $PKG sh -c 'echo garbage > files/state.json'"
launch
check "TC-E10a app opens with a corrupt state file" running
check "TC-E10b corrupt file kept aside" sh -c "adb shell run-as $PKG ls files/state.json.bad >/dev/null 2>&1"
check "TC-E10c alarm booked after recovery" has_alarm

# TC-E11: process killed in the background: the booked alarm is still there
launch
adb shell am kill "$PKG"
adb shell input keyevent KEYCODE_HOME
adb shell am kill "$PKG"
check "TC-E11 alarm survives the process being killed" has_alarm

# TC-E12: stress: 3000 random taps/swipes/keys inside the app, no crash, no ANR
adb logcat -c
timeout 420 adb shell monkey -p "$PKG" --pct-syskeys 0 --throttle 60 -s 4242 --ignore-security-exceptions 3000 > monkey.log 2>&1
monkey_rc=$?
if [ "$monkey_rc" -eq 124 ]; then
  # monkey itself sometimes stalls on a system screen (seen on API 29); what matters is no crash
  adb shell pkill -f com.android.commands.monkey >/dev/null 2>&1
  log "monkey stopped after 7 min (it stalled), judging by crashes only"
  monkey_rc=0
fi
grep -q "// CRASH\|// NOT RESPONDING" monkey.log && monkey_rc=1
check "TC-E12a monkey finished without a crash or ANR" test "$monkey_rc" -eq 0
check "TC-E12b no crash in logcat" test "$(crashes)" -eq 0
check "TC-E12c state.json still readable after the stress run" sh -c "adb shell run-as $PKG cat files/state.json | python3 -c 'import json,sys; json.load(sys.stdin)'"

log "e2e: $passed passed, $fails failed"
[ "$fails" -eq 0 ] || { tail -40 monkey.log; adb logcat -d -b crash | tail -60; exit 1; }
