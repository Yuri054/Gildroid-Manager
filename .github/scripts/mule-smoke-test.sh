#!/usr/bin/env bash
# Installs Mule on the running emulator, records a riff, plays it back, runs the
# metronome, visits every screen, and fails if the app crashes. Leaves logcat.txt
# and shot-*.png for the workflow.
set -u
APK="$1"
PKG=io.github.yuri054.mule
adb install -r "$APK" || exit 1
# Allow the mic up front, as tapping through the permission dialog differs between versions.
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO
adb logcat -c
adb shell am start -W -n "$PKG/com.mule.app.MainActivity"
sleep 8

# Positions as fractions of the screen, so any emulator size works.
read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
tap() { adb shell input tap $((W * $1 / 100)) $((H * $2 / 100)); sleep "${3:-2}"; }
shot() { adb exec-out screencap -p > "shot-$1.png"; }
FAILED=0
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml; }
bounds_of() {
  local try b
  for try in 1 2 3 4 5; do
    b=$(dump | tr '>' '\n' | grep -m1 -E "(text|content-desc)=\"$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && { echo "$b"; return 0; }
    sleep 2
  done
  return 1
}
tap_text() {
  local b
  b=$(bounds_of "$1") || {
    echo "::error::No \"$1\" to tap"; FAILED=1
    echo "On screen:"; dump | grep -oE '(text|content-desc)="[^"]+"' | head -40
    return 1
  }
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
}

shot tuner
dump | grep -q 'Tap a string to hear it' || { echo "::error::The tuner isn't showing"; FAILED=1; }

# Riffs: empty at first. Record one with the mic, which opens the new riff.
tap_text "Riffs"; sleep 1; shot riffs
tap_text "Record audio"; sleep 4; shot recording
tap_text "Stop  [0-9:]+"; sleep 3
if bounds_of "Riff 1" >/dev/null; then
  shot riff
  tap_text "Play"; sleep 2
  tap_text "Pause"
  tap_text "Back"
  dump | grep -q 'Riff 1' || { echo "::error::The riff isn't in the list"; FAILED=1; }
  shot riffs-list
else
  # The emulator may have no working microphone; then there's nothing to keep.
  echo "::warning::No riff was recorded (no microphone on this emulator?)"
  adb shell input keyevent KEYCODE_BACK; sleep 2
fi

tap_text "Listen"; sleep 2; shot listen
tap_text "Metronome"; sleep 1
tap_text "Start"; sleep 3; shot metronome
tap_text "Stop"
tap_text "Tuner"; sleep 1
# Settings, from the top bar, then back.
tap_text "Settings"; sleep 1; shot settings
adb shell input keyevent KEYCODE_BACK; sleep 2
# Rotate and back, to check nothing is lost or crashes.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
shot final

# The look, as text in the log, for reviewing without the artifacts.
for name in tuner riffs recording riff listen metronome settings; do
  [ -f "shot-$name.png" ] || continue
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Mule crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "$FAILED" = 0 ] || exit 1
echo "Mule is running."
