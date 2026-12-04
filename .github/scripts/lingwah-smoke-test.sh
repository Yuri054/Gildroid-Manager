#!/usr/bin/env bash
# Installs Lingwah on the running emulator, studies a few cards, visits every
# screen, and fails if the app crashes. Leaves logcat.txt and shot-*.png.
set -u
APK="$1"
PKG=io.github.yuri054.lingwah
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.lingwah.app.MainActivity"
sleep 8

read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
tap() { adb shell input tap $((W * $1 / 100)) $((H * $2 / 100)); sleep "${3:-2}"; }
shot() { adb exec-out screencap -p > "shot-$1.png"; }
# Taps the first on-screen element whose text matches, using the accessibility tree.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local b delay="${2:-2}"
  b=$(adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -m1 "text=\"$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
  if [ -z "$b" ]; then echo "No \"$1\" on screen"; return 1; fi
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep "$delay"
}

shot home
# Study German: the first course's Study button.
tap_text "Study" || tap 20 40
sleep 2; shot study
for i in 1 2 3 4 5; do
  tap_text "Show answer" || break
  shot "answer$i"
  tap 62 93 2   # "Good"
done
shot after
adb shell input keyevent KEYCODE_BACK; sleep 2
# The course page, then Settings.
tap_text "Words & options" && { shot course; adb shell input keyevent KEYCODE_BACK; sleep 2; }
tap 93 7 3; shot settings
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
shot final

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Lingwah crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
echo "Lingwah is running."
