#!/usr/bin/env bash
# Installs Scribidib on the running emulator, writes an entry, visits every screen,
# and fails if the app crashes. Leaves logcat.txt and shot-*.png for the workflow.
set -u
APK="$1"
PKG=io.github.yuri054.scribidib
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.scribidib.app.MainActivity"
sleep 8

# Positions as fractions of the screen, so any emulator size works.
read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
tap() { adb shell input tap $((W * $1 / 100)) $((H * $2 / 100)); sleep "${3:-2}"; }
shot() { adb exec-out screencap -p > "shot-$1.png"; }

shot today
# Write in today's entry (the text area sits below the prompt card).
tap 50 55
adb shell input text "Testing%sScribidib%son%sthe%semulator"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2   # hide the keyboard
shot written
# The three tabs along the bottom: Journal, Calendar, then back to Today.
tap 50 96 3; shot journal
tap 83 96 3; shot calendar
tap 17 96 3
# Settings, from the top bar, then back.
tap 93 7 3; shot settings
adb shell input keyevent KEYCODE_BACK; sleep 2
# Rotate and back, to check nothing is lost or crashes.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
shot final

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Scribidib crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
echo "Scribidib is running."
