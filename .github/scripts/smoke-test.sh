#!/usr/bin/env bash
# Installs the APK on the running emulator, opens the app, and fails if it crashes.
# Leaves logcat.txt and screenshot.png for the workflow to upload.
set -u
APK="$1"
PKG=io.github.yuri054.gildroid
# Older releases of the other Gildroid apps, so the manager has installed apps and pending updates.
mkdir -p others
gh release download v1.6 --repo Yuri054/Word-Nerd --pattern '*.apk' --dir others --clobber || true
gh release download v1.2 --repo Yuri054/Buchmory --pattern '*.apk' --dir others --clobber || true
for other in others/*.apk; do [ -f "$other" ] && adb install -r "$other"; done
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.gildroid.manager.MainActivity"
sleep 15
# Open an app page and Settings, then come back.
adb shell input tap 540 900; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 2
adb exec-out screencap -p > screenshot.png
adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::The app crashed on launch"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
echo "The app is running."
