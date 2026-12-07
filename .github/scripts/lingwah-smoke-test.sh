#!/usr/bin/env bash
# Installs Lingwah on the running emulator, does the first German lesson from start
# to finish (answering from the course file), starts a second and quits it, visits
# every screen, and fails if the app crashes or a screen doesn't show what it should.
# Leaves logcat.txt and shot-*.png, and prints a few shots as base64 in the log.
set -u
APK="$1"
PKG=io.github.yuri054.lingwah
TSV=lingwah/app/src/main/assets/courses/de.tsv
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.lingwah.app.MainActivity"
sleep 8

read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
shot() { adb exec-out screencap -p > "shot-$1.png"; }
xml_escape() { local s="$1"; s="${s//&/&amp;}"; s="${s//\"/&quot;}"; s="${s//\'/&apos;}"; s="${s//</&lt;}"; s="${s//>/&gt;}"; printf '%s' "$s"; }
unescape() { sed -e 's/&quot;/"/g' -e "s/&apos;/'/g" -e 's/&lt;/</g' -e 's/&gt;/>/g' -e 's/&amp;/\&/g'; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | tr '>' '\n' > ui.txt; }
# Every text on screen, in order, one per line.
texts() { grep -oE ' text="[^"]*"' ui.txt | sed -e 's/^ text="//' -e 's/"$//' | unescape | grep -v '^$'; }
has() { texts | grep -qxF "$1"; }
# Taps the centre of the first node whose attribute $1 is exactly $2.
tap_attr() {
  local b want try
  want=$(xml_escape "$2")
  local pat="$1=\"$want\""
  [ -n "${PREFIX:-}" ] && pat="$1=\"$want"
  for try in 1 2 3 4; do
    dump
    b=$(grep -m1 -F "$pat" ui.txt | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && break
    sleep 2
  done
  if [ -z "$b" ]; then echo "::error::No \"$2\" on screen"; texts | head -30; return 1; fi
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep "${DELAY:-1.5}"
}
tap_text() { tap_attr text "$1"; }
tap_desc() { tap_attr content-desc "$1"; }
# For list rows, whose text is all their lines joined.
tap_prefix() { PREFIX=1 tap_attr text "$1"; }
# The first of the four options: the texts just above the Check button.
tap_first_option() {
  local o
  o=$(texts | grep -v ' in a row$' | grep -B4 -xF "CHECK" | head -1)
  [ -n "$o" ] && tap_text "$o"
}
# The course file, both ways.
meaning_of() { awk -F'\t' -v w="$1" '!/^#/ && $1 == w { print $2; exit }' "$TSV"; }
word_of() { awk -F'\t' -v m="$1" '!/^#/ && $2 == m { print $1; exit }' "$TSV"; }
# The text after the line $1 on screen.
after() { texts | grep -A1 -xF "$1" | sed -n 2p; }

# Answers whatever exercise is showing, rightly where it can. Returns 1 when the
# results screen is up, 2 if nothing it knows is on screen.
answer() {
  dump
  if has "Lesson complete!" || has "Perfect lesson!" || has "Practice complete!" || has "Review done!"; then return 1; fi
  if has "CONTINUE" || has "GOT IT"; then
    has "CONTINUE" && tap_text "CONTINUE" || tap_text "GOT IT"
    return 0
  fi
  local w m
  if has "What does this mean?"; then
    m=$(meaning_of "$(after "What does this mean?")")
    tap_text "$m" || tap_first_option
  elif has "Which is the German for…"; then
    w=$(word_of "$(after "Which is the German for…" | sed -e 's/^“//' -e 's/”$//')")
    tap_text "$w" || tap_first_option
  elif has "Tap what you hear"; then
    # The emulator may have no German voice: read instead.
    tap_text "Can't listen now"
    return 0
  elif has "Write this in German"; then
    w=$(word_of "$(after "Write this in German" | sed -e 's/^“//' -e 's/”$//')")
    # adb can't type umlauts: the app counts the answer as nearly right.
    w=$(printf '%s' "${w:-x}" | sed -e 's/ä/a/g; s/ö/o/g; s/ü/u/g; s/Ä/A/g; s/Ö/O/g; s/Ü/U/g; s/ß/ss/g')
    tap_attr class "android.widget.EditText" || return 2
    adb shell input text "'${w// /%s}'"; sleep 1
    shot typed
  elif has "Tap the matching pairs"; then
    shot match
    local words
    words=$(texts | sed -n '/^Tap the matching pairs$/,$p' | sed 1d)
    # Read from fd 3: adb shell would swallow the loop's stdin.
    while IFS= read -r w <&3; do
      m=$(meaning_of "$w")
      [ -n "$m" ] || continue
      DELAY=0.5 tap_text "$w" && DELAY=0.8 tap_text "$m"
    done 3<<< "$words"
    sleep 1
    return 0
  else
    return 2
  fi
  tap_text "CHECK"
}

shot path
dump
has "UNIT 1" || { echo "::error::No path"; FAILED=1; }
tap_desc "Lesson 1, next" || FAILED=1
shot lesson-card
tap_text "START +10 XP" || FAILED=1
sleep 1; shot intro
n=0
while [ $n -lt 60 ]; do
  n=$((n + 1))
  answer; r=$?
  [ $n = 3 ] && shot choice
  [ $r = 1 ] && break
  if [ $r = 2 ]; then echo "::error::Unknown exercise"; texts | head -30; FAILED=1; break; fi
  # A shot of the first feedback sheet.
  if [ ! -f shot-feedback.png ] && { has "CONTINUE" || has "GOT IT"; } && ! has "NEW WORD"; then shot feedback; fi
done
sleep 1; shot results
has "Lesson complete!" || has "Perfect lesson!" || { echo "::error::No results after $n steps"; FAILED=1; }
tap_text "CONTINUE" || FAILED=1
sleep 2; shot path-after
# Lesson 1 is done; lesson 2 is next. Start it and quit.
tap_desc "Lesson 2, next" || FAILED=1
tap_text "START +10 XP" || FAILED=1
tap_desc "Quit" || FAILED=1
shot quit
tap_text "Quit" || FAILED=1
dump; has "UNIT 1" || { echo "::error::Quitting didn't go back to the path"; FAILED=1; }
# The words, settings and the other course.
tap_desc "Words" || FAILED=1
shot words
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_desc "Settings" || FAILED=1
shot settings
tap_prefix "Daily goal" && { shot goal; tap_prefix "Serious" || FAILED=1; }
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_desc "Course: German" || FAILED=1
tap_text "French · Français" || FAILED=1
sleep 2; shot path-fr
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
shot landscape
adb shell settings put system user_rotation 0; sleep 3
shot final

# The look, as text in the log, for reviewing without the artifacts.
for name in path lesson-card intro choice feedback match results path-after; do
  [ -f "shot-$name.png" ] || continue
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Lingwah crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "${FAILED:-0}" = 1 ] && { echo "::error::A screen didn't show what it should"; exit 1; }
echo "Lingwah is running."
