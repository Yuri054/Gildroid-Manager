#!/usr/bin/env bash
# Installs Gildroid Home on the running emulator as its home screen, then uses it:
# the drawer, search, an app's menu, the home menu and settings, opening an app and
# coming home again. Fails if anything expected doesn't appear, or if it crashes.
# Leaves logcat.txt and shot-*.png.
set -u
APK="$1"
PKG=io.github.yuri054.gildroidhome
ACTIVITY="$PKG/com.gildroid.home.MainActivity"
FAILED=0
adb install -r "$APK" || exit 1
# The weather where the emulator "is" (Mountain View), so the corner shows a temperature.
adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION || true
adb emu geo fix -122.084 37.422 || true
adb shell cmd package set-home-activity "$ACTIVITY" || adb shell pm set-home-activity "$ACTIVITY"
adb logcat -c
adb shell input keyevent KEYCODE_HOME
sleep 6

read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
shot() { adb exec-out screencap -p > "shot-$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml; }
# Finds an on-screen element by its exact text (or content description), waiting a little.
bounds_of() {
  local want="${1//&/&amp;}" try b
  for try in 1 2 3 4 5; do
    b=$(dump | tr '>' '\n' | grep -m1 -E "(text|content-desc)=\"$want\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && { echo "$b"; return 0; }
    sleep 2
  done
  return 1
}
# Like bounds_of, but only an accessibility label: the phone and browser buttons share
# their names with the Phone app's and a browser's labels on the home screen.
desc_bounds() {
  local b
  b=$(dump | tr '>' '\n' | grep -m1 -E "content-desc=\"$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
  [ -n "$b" ] && echo "$b"
}
tap_desc() {
  local b
  b=$(desc_bounds "$1") || { echo "::error::No button \"$1\" to tap"; FAILED=1; return 1; }
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
}
on_screen() { dump | grep -oE '(text|content-desc)="[^"]+"' | sort -u | tr '\n' ' '; echo; }
expect() {
  bounds_of "$1" >/dev/null && return 0
  echo "::error::Expected \"$1\" on screen ($2)"
  echo "On screen: $(on_screen)"
  FAILED=1; shot "missing-$2"
}
tap_text() {
  local b
  b=$(bounds_of "$1") || { echo "::error::No \"$1\" to tap"; FAILED=1; return 1; }
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
}
long_press_text() {
  local b
  b=$(bounds_of "$1") || { echo "::error::No \"$1\" to press"; FAILED=1; return 1; }
  set -- $b
  local x=$(( ($1 + $3) / 2 )) y=$(( ($2 + $4) / 2 ))
  adb shell input swipe $x $y $x $y 900; sleep 2
}
# The home screen shows the date: "Mon, Dec 7" and so on.
expect_home() {
  local try
  for try in 1 2 3 4 5; do
    dump | grep -qE 'text="[A-Za-z]+, [A-Za-z]+ [0-9]+' && return 0
    sleep 2
  done
  echo "::error::Expected the home screen ($1)"
  echo "On screen: $(on_screen)"
  FAILED=1; shot "missing-$1"
}
# Taps a list row whose text starts with $1, scrolling down a little if it's not in view.
tap_row() {
  local b try
  for try in 1 2 3 4 5 6 7 8; do
    b=$(dump | tr '>' '\n' | grep -m1 -E "text=\"$1[^\"]*\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && break
    adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 40 / 100)) 400; sleep 1
  done
  [ -n "$b" ] || { echo "::error::No \"$1\" row"; echo "On screen: $(on_screen)"; FAILED=1; return 1; }
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
}
swipe_up() { adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W / 2)) $((H * 25 / 100)) "${1:-300}"; sleep 2; }
# Opens the drawer; if a quick swipe didn't, says so and tries a slow one.
open_drawer() {
  swipe_up 300
  if ! dump | grep -q 'text="Search apps"'; then
    echo "::warning::A 300 ms swipe up didn't open the drawer. On screen: $(on_screen)"
    swipe_up 800
    dump | grep -q 'text="Search apps"' && echo "::warning::An 800 ms swipe did."
  fi
}

shot home
expect_home home

# Swipe up for the drawer (its search field is only there), A to Z, so Camera is near the top.
open_drawer
shot drawer
expect "Search apps" drawer
expect "Camera" drawer

# An app's long-press menu.
long_press_text "Camera" && { shot menu; expect "App info" app-menu; adb shell input keyevent KEYCODE_BACK; sleep 1; }
# Back closed only the menu: the drawer is still open.
expect "Search apps" after-menu

# Search, then open the first result with the keyboard's Go key.
tap_text "Search apps"
adb shell input text "sett"; sleep 2
shot search
expect "Settings" search
adb shell input keyevent KEYCODE_ENTER; sleep 4
shot opened
FOCUS=$(adb shell dumpsys window | grep -m1 -E "mCurrentFocus|mFocusedApp")
echo "Focused: $FOCUS"
echo "$FOCUS" | grep -q "com.android.settings" || { echo "::error::Search didn't open Settings"; FAILED=1; }

# Home again: the home screen, not the drawer.
adb shell input keyevent KEYCODE_HOME; sleep 3
shot back-home
expect_home back-home

# The home menu (long-press empty space), then settings.
adb shell input swipe $((W * 92 / 100)) $((H * 50 / 100)) $((W * 92 / 100)) $((H * 50 / 100)) 900; sleep 2
shot home-menu
# A widget: add the clock's from the picker (allowed ahead of time, so the system
# doesn't ask), then take it off again.
adb shell cmd appwidget grantbind --package "$PKG" --user 0 || true
tap_text "Add a widget"
shot widget-picker
expect "Cancel" widget-picker
if bounds_of "Clock" >/dev/null; then
  tap_text "Clock"
  sleep 3
  # Where the permission wasn't granted ahead, the system asks first.
  if dump | grep -q 'text="Create widget and allow access?"'; then
    tap_text "$(dump | grep -oE 'text="(CREATE|Create)"' | head -1 | cut -d'"' -f2)"
    sleep 3
  fi
  shot widget-added
  expect_home widget-added
  adb shell input swipe $((W * 92 / 100)) $((H * 50 / 100)) $((W * 92 / 100)) $((H * 50 / 100)) 900; sleep 2
  shot widget-menu
  tap_text "Remove widget"
  expect_home widget-removed
else
  echo "::warning::No clock widget to add. On screen: $(on_screen)"
  tap_text "Cancel"
fi
adb shell input swipe $((W * 92 / 100)) $((H * 50 / 100)) $((W * 92 / 100)) $((H * 50 / 100)) 900; sleep 2
tap_text "Home settings"
shot settings
expect "Next alarm" settings
# Favourites as names only, and the Gildroid apps as simple white icons.
tap_row "Names only"
tap_row "Simple icons"
# The size setting: the real home screen with the size panel over it, then cancelled back to settings.
tap_row "Size"
shot size
expect "Save" size-panel
expect_home size-home
tap_text "Cancel"
expect "Next alarm" back-from-size
shot settings-after
adb shell input keyevent KEYCODE_BACK; sleep 2
expect_home after-settings
sleep 3; shot home-names
# The weather beside the clock: a temperature like "61°F", if Open-Meteo could be reached.
if dump | grep -qE '(text|content-desc)="[^"]*-?[0-9]+°[CF]'; then
  echo "Weather shown: $(dump | grep -oE '(text|content-desc)="[^"]*°[CF][^"]*"' | head -2 | tr '\n' ' ')"
  # Tapping it the first time asks which app to open.
  tap_text '[^"]*Open the forecast'
  shot weather-app
  expect "Weather app" weather-app
  tap_text "Cancel"
  expect_home after-weather-app
else
  echo "::warning::No temperature on the home screen. On screen: $(on_screen)"
fi

# The phone and browser buttons under the Gildroid apps.
if bounds_of "Phone" >/dev/null; then echo "Phone button shown"; else echo "::warning::No phone button. On screen: $(on_screen)"; fi
if bounds_of "Browser" >/dev/null; then echo "Browser button shown"; else echo "::warning::No browser button (no browser on this emulator?)"; fi

# The shortcut bar: hold a button and let go for its menu; hold and drag to move the bar.
pos() { local b; b=$(desc_bounds "$1") || return 1; set -- $b; echo $(( $2 * 10000 + $1 )); }
centre() { local b; b=$(desc_bounds "$1") || return 1; set -- $b; echo "$(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))"; }
if desc_bounds "Phone" >/dev/null && desc_bounds "Browser" >/dev/null; then
  before=$(pos Browser)
  set -- $(centre Browser)
  adb shell input swipe $1 $2 $1 $2 900; sleep 2
  shot bar-menu
  expect "Hide browser" bar-menu
  tap_text "Move left"
  shot moved-left
  if [ "$(pos Browser || echo 99999999)" -lt "$before" ]; then echo "Move left moved the browser along"
  else echo "::error::Move left didn't move the browser along"; FAILED=1; fi

  # Add the Camera app to the bar, with the icon Home suggests, then take it off again.
  set -- $(centre Phone)
  adb shell input swipe $1 $2 $1 $2 900; sleep 2
  tap_text "Add an app"
  expect "Add to the bar" bar-add
  tap_text "Camera"
  expect "Icon for Camera" bar-icon
  shot bar-icon
  tap_text "Done"
  shot bar-added
  if desc_bounds "Camera" >/dev/null; then
    echo "Camera added to the bar"
    set -- $(centre Camera)
    adb shell input swipe $1 $2 $1 $2 900; sleep 2
    tap_text "Remove from the bar"
    if desc_bounds "Camera" >/dev/null; then echo "::error::Remove from the bar left Camera there"; FAILED=1
    else echo "Camera removed from the bar"; fi
  else
    echo "::error::Camera didn't appear on the bar. On screen: $(on_screen)"; FAILED=1
  fi

  # Dragging needs "input draganddrop" (newer Android versions only).
  set -- $(centre Phone)
  y0=$2
  if adb shell input draganddrop $1 $2 $1 $((H * 30 / 100)) 1500 2>&1 | grep -qiE "error|unknown|usage"; then
    echo "::notice::No draganddrop on this Android version; skipping the drag"
  else
    sleep 2
    shot bar-dragged
    set -- $(centre Phone || echo "0 $y0")
    if [ $(( y0 - $2 )) -gt $((H * 20 / 100)) ]; then echo "The bar moved up"
    else echo "::warning::Dragging didn't move the bar (from y=$y0 to y=$2)"; fi
    # Back under the apps, from its menu.
    set -- $(centre Phone)
    adb shell input swipe $1 $2 $1 $2 900; sleep 2
    if bounds_of "Put the bar back under the apps" >/dev/null; then tap_text "Put the bar back under the apps"
    else adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  fi
  expect_home after-bar
fi

# The progress page: a swipe to the left, and back.
adb shell input swipe $((W * 85 / 100)) $((H * 45 / 100)) $((W * 15 / 100)) $((H * 45 / 100)) 300; sleep 3
shot progress
expect "Today" progress-page
adb shell input swipe $((W * 15 / 100)) $((H * 45 / 100)) $((W * 85 / 100)) $((H * 45 / 100)) 300; sleep 2
expect_home after-progress

# Another screen: add one, then remove it from its own menu.
hold_space() { adb shell input swipe $((W * 92 / 100)) $((H * 50 / 100)) $((W * 92 / 100)) $((H * 50 / 100)) 900; sleep 2; }
hold_space
tap_text "Add a screen"
sleep 2
shot new-screen
expect "Long-press to add apps or a widget." new-screen
hold_space
tap_text "Remove this screen"
adb shell input keyevent KEYCODE_HOME; sleep 2
expect_home after-screen

# Open the drawer, rotate, and press home while it's open.
swipe_up
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
shot landscape
adb shell settings put system user_rotation 0; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 2
shot final
expect_home final

# The home screen and drawer as text in the log, for reviewing the look without the artifacts.
for name in home drawer settings-after home-names; do
  [ -f "shot-$name.png" ] || continue
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Gildroid Home crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "$FAILED" = 1 ] && { echo "::error::Something didn't show what it should"; exit 1; }
echo "Gildroid Home is running."
