#!/usr/bin/env bash
# Installs Ordelees on the running emulator and uses it like a person would: sets the
# units and goals, searches the bundled foods and Open Food Facts, logs a banana, makes
# a food of its own, looks up a barcode, adds exercise, logs a weight, opens the Strava
# setup and checks the sign-in redirect. Fails if the app crashes or a screen doesn't
# show what it should. Leaves logcat.txt and shot-*.png, and prints shots as base64.
set -u
APK="$1"
PKG=io.github.yuri054.ordelees
adb install -r "$APK" || exit 1
adb shell pm grant "$PKG" android.permission.CAMERA
adb logcat -c
adb shell am start -W -n "$PKG/com.ordelees.app.MainActivity"
sleep 8

hide_keyboard() {
  if adb shell dumpsys input_method | grep -q "mInputShown=true"; then adb shell input keyevent KEYCODE_BACK; sleep 1; fi
}
read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
shot() { adb exec-out screencap -p > "shot-$1.png"; }
# Small screens need scrolling to reach things: up a bit, or back to the top.
scroll() { hide_keyboard; adb shell input swipe $((W / 2)) $((H * 65 / 100)) $((W / 2)) $((H * 35 / 100)) 300; sleep 1; }
scroll_top() { for i in 1 2 3 4; do adb shell input swipe $((W / 2)) $((H * 30 / 100)) $((W / 2)) $((H * 80 / 100)) 200; done; sleep 1; }
xml_escape() { printf '%s' "$1" | sed -e 's/&/\&amp;/g' -e 's/"/\&quot;/g' -e 's/</\&lt;/g' -e 's/>/\&gt;/g'; }
unescape() { sed -e 's/&quot;/"/g' -e "s/&apos;/'/g" -e 's/&lt;/</g' -e 's/&gt;/>/g' -e 's/&amp;/\&/g'; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | tr '>' '\n' > ui.txt; }
texts() { grep -oE ' text="[^"]*"' ui.txt | sed -e 's/^ text="//' -e 's/"$//' | unescape | grep -v '^$'; }
has() { texts | grep -qxF "$1"; }
has_prefix() { texts | grep -qF -- "$1"; }
fail() { echo "::error::$1"; texts | head -40; FAILED=1; }
# Taps the centre of the first node whose attribute $1 is $2 (or starts with it, with PREFIX=1).
tap_attr() {
  local b want try
  want=$(xml_escape "$2")
  local pat="$1=\"$want\""
  [ -n "${PREFIX:-}" ] && pat="$1=\"$want"
  for try in 1 2 3 4 5 6 7; do
    dump
    b=$(grep -m1 -F "$pat" ui.txt | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && break
    if [ "$try" -ge 2 ] && [ -z "${NOSCROLL:-}" ]; then scroll; else sleep 2; fi
  done
  if [ -z "$b" ]; then echo "::error::No \"$2\" on screen"; texts | head -40; return 1; fi
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep "${DELAY:-1.5}"
}
tap_text() { tap_attr text "$1"; }
tap_desc() { tap_attr content-desc "$1"; }
tap_prefix() { PREFIX=1 tap_attr text "$1"; }
type_text() { adb shell input text "'${1// /%s}'"; sleep 1; }
# Taps the field labelled $1 and types $2.
fill() { tap_text "$1" || tap_prefix "$1" || return 1; type_text "$2"; }
tab() { NOSCROLL=1 tap_text "$1"; sleep 1; }
# Taps Add on the food sheet, again if the sheet is still up.
add_it() {
  local i
  for i in 1 2 3; do
    tap_text "Add" || return 1
    sleep 1; dump
    has "Copy to my foods" || has "Edit food" || return 0
    echo "Sheet still open after Add; again"; shot "add-retry-$i"
  done
  fail "The food sheet doesn't close on Add"
}
# Scrolls until $1 is on screen; doesn't tap it.
seek() { local i; for i in 1 2 3 4 5; do dump; texts | grep -qF -- "$1" && return 0; scroll; done; return 1; }

shot diary-empty
dump
has "Today" || fail "The diary doesn't open on today"
has_prefix "Set your goal" || fail "No goal prompt on a new diary"

# The emulators run in US English, so Ordelees starts in pounds and feet.
tab "Settings"
shot settings
seek "Pounds" || fail "Not in pounds in the US"
seek "Feet and inches" || fail "Not in feet and inches in the US"
scroll_top

# Goals: a 36-year-old man, 5 ft 11 in, 176 lb.
tab "Goals"
tap_text "Male" || FAILED=1
fill "Age" 36 || FAILED=1
fill "Feet" 5 || FAILED=1
fill "Inches" 11 || FAILED=1
fill "Weight today" 176 || FAILED=1
hide_keyboard
scroll_top
sleep 1; shot goals
dump
has_prefix "Maintenance is about" || fail "Goals didn't work out maintenance"

# Breakfast: search the bundled list, then add a banana.
tab "Diary"
dump; has_prefix "Set your goal" && fail "The goal prompt stayed after setting goals"
tap_text "Add to breakfast" || FAILED=1
tap_text "Search foods" || FAILED=1
# A product only Open Food Facts has. It needs the network, so it only warns.
type_text "nutella"
sleep 12; hide_keyboard; dump
shot search-online
if has "Products · Open Food Facts" && has_prefix "Nutella"; then echo "Open Food Facts search works"
else echo "::warning::No Open Food Facts results (network?)"; texts | head -20; fi
NOSCROLL=1 tap_desc "Clear" || FAILED=1
tap_text "Search foods" || FAILED=1
type_text "banana"
sleep 3; shot search
dump
has_prefix "Banana" || fail "No bananas in the bundled foods"
hide_keyboard
tap_prefix "Bananas, raw" || FAILED=1
sleep 1; shot sheet
dump
has "105" || fail "A medium banana isn't 105 kcal"
add_it
has "Done" || fail "No Done after adding"

# Describe a meal: without a Gemini key it asks for one, and nothing is sent.
tap_text "Describe" || FAILED=1
sleep 2; dump; shot describe
has "Add a Gemini API key" || fail "The describe screen doesn't ask for a key"
fill "What did you eat?" "one apple" || FAILED=1
hide_keyboard
NOSCROLL=1 tap_desc "Estimate" || FAILED=1
sleep 1; dump
has "Open Google AI Studio" || fail "Estimating without a key doesn't open the Gemini set-up"
tap_text "Cancel" || FAILED=1
adb shell input keyevent KEYCODE_BACK; sleep 2; dump
has "Done" || fail "Back from describing didn't return to the add screen"

# Lunch: a food of our own, made from the add screen and added straight away.
tap_text "Create food" || FAILED=1
fill "Name" "Lentil soup" || FAILED=1
fill "Calories" 250 || FAILED=1
fill "Protein" 15 || FAILED=1
hide_keyboard
shot editor
tap_text "Save" || FAILED=1
sleep 2; dump
has "Lentil soup" || fail "The new food didn't open to add"
tap_text "Lunch" || FAILED=1
add_it

# Snack: a barcode, typed in on the scanner screen (Nutella).
tap_text "Scan" || FAILED=1
sleep 2; shot scanner
fill "Barcode number" 3017620422003 || FAILED=1
tap_text "Look up" || FAILED=1
sleep 6; dump
if has_prefix "Nutella"; then
  echo "Barcode lookup works"
  shot barcode
  tap_text "Snacks" || FAILED=1
  add_it
elif has "Product not found"; then
  fail "Open Food Facts doesn't know Nutella"
  tap_text "Cancel"
else
  echo "::warning::Barcode lookup didn't answer (network?)"
  texts | head -20
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
sleep 2
tap_text "Done" || adb shell input keyevent KEYCODE_BACK
sleep 2

dump
has_prefix "Bananas, raw" || fail "The banana isn't in the diary"
has_prefix "kcal left" || has_prefix "kcal over" || fail "No calories left"
shot diary
tap_text "Add exercise" || FAILED=1
fill "What" "Walk" || FAILED=1
fill "Minutes" 30 || FAILED=1
fill "Calories burned" 150 || FAILED=1
hide_keyboard
tap_text "Save" || FAILED=1
sleep 1
seek "Walk" || fail "The walk isn't in the diary"
shot diary-exercise
scroll_top
tap_desc "Lunch options" && { tap_text "Copy from the day before" || FAILED=1; }
sleep 1

# Weight: log a second one for today, changing the first.
tab "Weight"
dump; has "176.0 lb" || fail "The weight from Goals isn't logged"
NOSCROLL=1 tap_text "Log weight" || NOSCROLL=1 tap_desc "Log weight" || FAILED=1
tap_text "176.0" || FAILED=1
adb shell input keyevent KEYCODE_MOVE_END
for i in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DEL; done
type_text "175"
tap_text "Save" || FAILED=1
sleep 1; shot weight
dump; has_prefix "175.0 lb" || fail "The new weight isn't shown"

# My foods, and the Strava set-up.
tab "Settings"
tap_prefix "My foods" || FAILED=1
seek "Lentil soup" || fail "The food isn't in My foods"
adb shell input keyevent KEYCODE_BACK; sleep 2
scroll_top
tap_prefix "Set up Strava" || FAILED=1
shot strava
dump; has "Client ID" || fail "No Strava set-up"
tap_text "Cancel" || FAILED=1
# Strava sends the browser back with an error if the user says no.
adb shell am start -a android.intent.action.VIEW -d "'ordelees://localhost/strava?error=access_denied'" >/dev/null
sleep 2; dump
has "Strava wasn't connected" || fail "The Strava redirect wasn't handled"

tab "Diary"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
shot landscape
adb shell settings put system user_rotation 0; sleep 3
shot final

for name in add-retry-1 diary-empty settings goals search search-online sheet editor scanner barcode diary diary-exercise weight strava landscape; do
  [ -f "shot-$name.png" ] || continue
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Ordelees crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "${FAILED:-0}" = 1 ] && { echo "::error::A screen didn't show what it should"; exit 1; }
echo "Ordelees is running."
