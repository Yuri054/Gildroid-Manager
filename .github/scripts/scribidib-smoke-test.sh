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

shot today
# Write in today's entry: tap its placeholder, found by name, since a blind tap can land on
# the photo button on a small screen and open the camera instead.
b=$(bounds_of "Start writing…" || bounds_of "Write whatever's on your mind…") && {
  set -- $b; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
} || tap 50 55
# If something else came to the front anyway (a camera app's first-run prompt), leave it.
dump | grep -q "package=\"$PKG\"" || { adb shell input keyevent KEYCODE_BACK; sleep 2; }
adb shell input text "Testing%sScribidib%son%sthe%semulator"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2   # hide the keyboard
shot written
# The four tabs along the bottom, by name: Journal, Calendar, Notes, then back to Today.
tap_text "Journal"; sleep 1; shot journal
tap_text "Calendar"; sleep 1; shot calendar
tap_text "Notes"; sleep 1; shot notes
# Write a note, pin it, and come back to the list.
# The New note button's label isn't in the accessibility dump, so tap where it sits.
bounds_of "New note" >/dev/null && tap_text "New note" || tap 74 77
sleep 1
adb shell input text "Groceries"; sleep 1
adb shell input keyevent KEYCODE_ENTER; sleep 1   # on to the note itself
adb shell input text "Eggs%sand%sbread"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2   # hide the keyboard
tap_text "Pin"
shot note
tap_text "Back"
dump | grep -q 'Groceries' || { echo "::error::The note isn't in the list"; FAILED=1; }
shot notes-list
tap_text "Today"; sleep 1
# Settings, from the top bar, then back.
tap 93 7 3; shot settings
adb shell input keyevent KEYCODE_BACK; sleep 2
# Rotate and back, to check nothing is lost or crashes.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
shot final

# The look, as text in the log, for reviewing without the artifacts.
for name in today journal notes note notes-list; do
  [ -f "shot-$name.png" ] || continue
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Scribidib crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "$FAILED" = 0 ] || exit 1
echo "Scribidib is running."
