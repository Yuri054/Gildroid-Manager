#!/usr/bin/env bash
# Installs Floe on the running emulator, signs in to the Navidrome server the workflow
# started (the host, at 10.0.2.2 from the emulator), browses, plays an album, checks it
# keeps playing in the background, visits every screen, and fails if the app crashes.
# Leaves logcat.txt and shot-*.png for the workflow.
set -u
APK="$1"
PKG="${PKG:-io.github.yuri054.floe}"
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/com.floe.app.MainActivity"
sleep 8

FAILED=0
shot() { adb exec-out screencap -p > "shot-$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml; }
bounds_of() {
  local try b
  for try in 1 2 3 4 5 6; do
    b=$(dump | tr '>' '\n' | grep -m1 -E "(text|content-desc)=\"$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$b" ] && { echo "$b"; return 0; }
    sleep 2
  done
  return 1
}
# Once something's missing: if the app itself is gone, says why and stops, as nothing after it can pass.
alive() {
  [ -n "$(adb shell pidof $PKG)" ] && return 0
  adb logcat -d > logcat.txt
  echo "::error::Floe crashed or was killed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime|lowmemorykiller|libc  |DEBUG  |OutOfMemory|am_kill|am_proc_died|Killing" logcat.txt | tail -120 | cut -c1-300
  exit 1
}
tap_text() {
  local b
  b=$(bounds_of "$1") || {
    echo "::error::No \"$1\" to tap"; FAILED=1; alive
    echo "On screen:"; dump | grep -oE '(text|content-desc)="[^"]+"' | head -40
    return 1
  }
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 2
}
expect() { bounds_of "$1" >/dev/null || { echo "::error::$2"; FAILED=1; alive; echo "On screen:"; dump | grep -oE '(text|content-desc)="[^"]+"' | head -40; }; }
# Swipes up in the middle of the screen until $1 shows, to the end of the page (Settings is a
# long one, and grows), then back up to the top, as pages reopen where they were left.
scroll_to() {
  local size w h i now last from to still
  size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${size%x*}; h=${size#*x}
  echo "Screen $size; scrolling to \"$1\""
  for from in 6 3; do
    to=$(( 9 - from )); last=""; still=0
    for i in $(seq 1 60); do
      now=$(dump)
      echo "$now" | grep -qE "(text|content-desc)=\"$1\"" && return 0
      # Nothing moved for three swipes: that's the end of the page. (A slow emulator drops some.)
      if [ -n "$now" ] && [ "$now" = "$last" ]; then still=$(( still + 1 )); else still=0; fi
      [ "$still" -ge 3 ] && break
      last=$now
      adb shell input swipe $(( w / 2 )) $(( h * from / 10 )) $(( w / 2 )) $(( h * to / 10 )) 400; sleep 1
    done
  done
  echo "No \"$1\" anywhere on the page"; return 1
}
# Fails if $1 shows (checked for a few seconds).
absent() { if bounds_of "$1" >/dev/null; then echo "::error::$2"; FAILED=1; fi; }
swipe_up() {
  local size w h
  size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${size%x*}; h=${size#*x}
  adb shell input swipe $(( w / 2 )) $(( h * 7 / 10 )) $(( w / 2 )) $(( h * 4 / 10 )) 500; sleep 2
}
long_press() {
  local b
  b=$(bounds_of "$1") || { echo "::error::No \"$1\" to hold"; FAILED=1; return 1; }
  set -- $b
  adb shell input swipe $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) 900; sleep 2
}
# Taps $1, first moving the page up while it's low on the screen (under the mini player).
bring_up() {
  local b size h
  local name=$1 i
  size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); h=${size#*x}
  # On small screens the mini player and bar cover more than the bottom quarter.
  for i in 1 2 3; do
    b=$(bounds_of "$name") || break
    set -- $b
    [ $(( ($2 + $4) / 2 )) -gt $(( h * 55 / 100 )) ] || break
    swipe_up
  done
  tap_text "$name"
}
keyboard_down() { adb shell dumpsys input_method | grep -q "mInputShown=true" && adb shell input keyevent KEYCODE_BACK; sleep 1; }
# Scrolls down a little, opens the second thing on screen whose text matches $1, goes back, and
# fails ($2 names the page) unless it's where it was.
comes_back_in_place() {
  local node name before after try
  swipe_up; swipe_up
  for try in 1 2 3 4; do
    node=$(dump | tr '>' '\n' | grep -E "text=\"$1\"" | sed -n 2p)
    [ -n "$node" ] && break
    sleep 2
  done
  name=$(echo "$node" | grep -oE 'text="[^"]+"' | head -1 | cut -d'"' -f2)
  before=$(echo "$node" | grep -oE 'bounds="[^"]+"')
  [ -n "$name" ] || { echo "::error::Nothing like \"$1\" on $2 to open"; FAILED=1; return 1; }
  echo "$2: opening \"$name\" at $before"
  tap_text "$name"; sleep 3
  adb shell input keyevent KEYCODE_BACK; sleep 3
  after=$(dump | tr '>' '\n' | grep -m1 -E "text=\"$name\"" | grep -oE 'bounds="[^"]+"')
  if [ "$before" != "$after" ]; then
    echo "::error::$2 didn't come back to where it was (\"$name\" was at $before, now ${after:-gone})"; FAILED=1
  else
    echo "$2 came back in place."
  fi
}
# 3 is PlaybackState.STATE_PLAYING.
playing() { adb shell dumpsys media_session | grep -A 12 "$PKG" | grep -qE "state=PlaybackState \{state=(3|PLAYING)"; }

# Sign in.
shot login
expect "Sign in" "The sign-in screen isn't showing"
tap_text "Server address"; adb shell input text "http://10.0.2.2:4533"
tap_text "Username"; adb shell input text "floe"
tap_text "Password"; adb shell input text "floetest"
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "Sign in"; sleep 6

# Home: the album the workflow made.
expect "Shuffle all" "Signing in didn't reach the home screen"
expect "Test Album" "The album isn't on the home screen"
shot home

# Play the album.
tap_text "Test Album"; sleep 3
expect "Song 2" "The album's songs aren't listed"
tap_text "Play"; sleep 6
shot album
if playing; then echo "Playing."; else echo "::error::Nothing is playing after Play"; FAILED=1; adb shell dumpsys media_session | grep -A 20 "$PKG" | head -40; fi

# The full player, from the mini player (on the Home tab, the title is only there).
adb shell input keyevent KEYCODE_BACK; sleep 3
# A slow emulator can lose the press.
dump | grep -q 'content-desc="Like the album"' && { adb shell input keyevent KEYCODE_BACK; sleep 3; }
tap_text "Song 1"; sleep 2
expect "Close the player" "The full player didn't open"
shot nowplaying
tap_text "Next"; sleep 3
expect "Song 2" "Next didn't move to the next song"
# Seek to three quarters of the way (Song 2 is 240 s, so about 180 s) and check the player got there.
if b=$(bounds_of "Seek"); then
  set -- $b
  adb shell input tap $(( $1 + ($3 - $1) * 3 / 4 )) $(( ($2 + $4) / 2 )); sleep 6
  pos=$(adb shell dumpsys media_session | grep -A 12 "$PKG" | grep -oE "position=[0-9]+" | head -1 | cut -d= -f2)
  echo "Position after seeking: ${pos:-unknown} ms"
  if [ -z "$pos" ] || [ "$pos" -lt 150000 ]; then echo "::error::Seeking didn't move the song (position ${pos:-unknown} ms)"; FAILED=1; fi
  shot seek
else
  echo "::error::No seek bar"; FAILED=1
fi
tap_text "Lyrics"; sleep 6
expect "Lyrics from [^\"]*|No lyrics for this song|Instrumental" "The lyrics view didn't open"
bounds_of "Floe sings the first line" >/dev/null && echo "Server lyrics shown." || echo "::warning::Song 2's embedded lyrics didn't show"
shot lyrics
tap_text "Hide the lyrics"
tap_text "Queue"; sleep 2
shot queue
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 2

# Your Library: the starred-songs page, then artists.
tap_text "Your Library"; sleep 3; shot library
tap_text "Liked songs"; sleep 3
expect "Shuffle" "The starred songs page didn't open"
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Your stats"; sleep 3
expect "This month" "Your stats didn't open"
shot stats
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Artists"; sleep 2
expect "Test Artist" "The artist isn't in the library"
tap_text "Test Artist"; sleep 3
expect "Discography" "The artist page didn't open"
shot artist
tap_text "More for the artist" && tap_text "Change the photo"; sleep 8
expect "Using the server's" "The photo picker didn't open"
shot artwork
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2

# Search: browse a genre, then search.
tap_text "Search"; sleep 3
expect "Ambient" "The genre isn't in Browse all"
shot browse
tap_text "Ambient"; sleep 3
expect "Test Album" "The genre page doesn't show its album"
shot genre
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Songs, albums or artists"; adb shell input text "Song"; sleep 4
expect "Top result" "Search didn't find the songs"
expect "Song · Test Artist" "Search's top result isn't the song"
shot search
adb shell input keyevent KEYCODE_BACK; sleep 1

# Settings, from the top bar, then back. (The songs are four minutes long, so the
# album is still playing for the background check below.)
tap_text "Home"; sleep 2
tap_text "Settings"; sleep 2
scroll_to "Gemini API key" || { echo "::error::Settings has no vibe mix section"; FAILED=1; }
# Save all covers: the test server's album and artist covers, in two sizes each.
scroll_to "Save all covers" && tap_text "Save all covers"; sleep 10
# Its status line can sit under the mini player once tapped, so bring it into view first.
scroll_to "All [0-9]+ saved[^\"]*"
expect "All [0-9]+ saved[^\"]*" "Save all covers didn't finish"
shot settings
adb shell input keyevent KEYCODE_BACK; sleep 2

# A second server: its music joins the library, the album on both shows once, and its
# playlist stays out until its playlists are turned on.
tap_text "Home"; sleep 2
tap_text "Settings"; sleep 2
scroll_to "Add a server" && bring_up "Add a server"; sleep 2
tap_text "Address"; adb shell input text "http://10.0.2.2:4534"
tap_text "Username"; adb shell input text "floe"
tap_text "Password"; adb shell input text "floetest"
keyboard_down
tap_text "Add"; sleep 8
scroll_to "Show its playlists"
expect "Show its playlists" "The second server wasn't added"
shot servers
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Your Library"; sleep 4
absent "Mix 1" "The second server's playlist shows though its playlists are off"
tap_text "Home"; sleep 2
tap_text "Settings"; sleep 2
scroll_to "Show its playlists" && bring_up "Show its playlists"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Your Library"; sleep 5
expect "Mix 1" "The second server's playlist doesn't show once its playlists are on"
shot library-two-servers

# The collection counts both servers, the album on both once: 3 + 30 songs.
tap_text "Home"; sleep 2
tap_text "Settings"; sleep 2
scroll_to "What[^ ]* on your server[^\"]*" && tap_text "What[^ ]* on your server[^\"]*"; sleep 8
expect "33" "Your collection doesn't count 33 songs across the two servers"
shot collection
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2

# The Albums list, A to Z: the album on both servers once, and back from an album to the same place.
tap_text "Your Library"; sleep 3
tap_text "Albums"; sleep 2
tap_text "Recents" && tap_text "Alphabetical"; sleep 4
expect "Album 01" "The second server's albums aren't in the Albums list"
comes_back_in_place "Album [0-9]+" "The Albums list"
shot albums-back
scroll_to "Test Album"
[ "$(dump | grep -o 'text="Test Album"' | wc -l)" = 1 ] || { echo "::error::Test Album shows more than once"; FAILED=1; }
tap_text "Show everything"; sleep 2

# An artist page: back from one of its albums to the same place.
tap_text "Artists"; sleep 3
scroll_to "Other Artist" && tap_text "Other Artist"; sleep 4
comes_back_in_place "(Album|Track) [0-9]+" "The artist page"
shot artist-back
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Show everything"; sleep 2

# With two servers, an album says quietly at its foot which one it's from.
tap_text "Home"; sleep 3
tap_text "Test Album"; sleep 3
scroll_to "From [^\"]+" || { echo "::error::The album doesn't say which server it's from"; FAILED=1; }
shot album-source
adb shell input keyevent KEYCODE_BACK; sleep 2

# Hide an album: it leaves Home and shows under Hidden in Your Library, then unhide it.
tap_text "Home"; sleep 3
tap_text "Test Album"; sleep 3
tap_text "More for the album" && scroll_to "Hide album" && tap_text "Hide album"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 3
absent "Test Album" "A hidden album still shows on Home"
tap_text "Your Library"; sleep 3
tap_text "Hidden"; sleep 2
expect "Test Album" "The hidden album isn't under Hidden"
shot hidden
long_press "Test Album" && scroll_to "Unhide album" && tap_text "Unhide album"; sleep 2
# With nothing hidden any more, the Hidden pill goes and Your Library shows everything again.
absent "Hidden" "Unhiding didn't take the album out of Hidden"

# Floe Connect: the devices button opens the Connect sheet; with "Let other devices play here"
# on, Floe answers the protocol (floe/docs/connect.md), only to a sign-in as the same person.
tap_text "Home"; sleep 2
tap_text "Connect to a device"; sleep 3
expect "Connect" "The Connect sheet didn't open"
expect "This phone" "The Connect sheet doesn't show this phone"
shot connect
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Settings"; sleep 2
scroll_to "Let other devices play here" && bring_up "Let other devices play here"; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 2
adb forward tcp:47700 tcp:47700
INFO=$(curl -s --max-time 10 http://localhost:47700/v1/info)
echo "Connect info: $INFO"
echo "$INFO" | grep -q '"app":"Floe"' || { echo "::error::Floe Connect didn't answer /v1/info"; FAILED=1; }
SALT=c0ffee12
TOKEN=$(printf 'floetest%s' "$SALT" | md5sum | cut -d' ' -f1)
AUTH="{\"server\":\"http://10.0.2.2:4533\",\"user\":\"floe\",\"salt\":\"$SALT\",\"token\":\"$TOKEN\"}"
connect_post() { curl -s --max-time 20 -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "$2" "http://localhost:47700$1"; }
CODE=$(connect_post /v1/control "{\"auth\":{\"server\":\"http://10.0.2.2:4533\",\"user\":\"floe\",\"salt\":\"$SALT\",\"token\":\"0000\"},\"action\":\"pause\"}")
[ "$CODE" = 401 ] || { echo "::error::Floe Connect took a wrong sign-in (HTTP $CODE)"; FAILED=1; }
CODE=$(connect_post /v1/control "{\"auth\":$AUTH,\"action\":\"pause\"}"); sleep 3
if [ "$CODE" != 200 ] || playing; then echo "::error::Floe Connect couldn't pause (HTTP $CODE)"; FAILED=1; fi
STATE=$(curl -s --max-time 20 -H 'Content-Type: application/json' -d "{\"auth\":$AUTH}" http://localhost:47700/v1/state)
echo "Connect state: $STATE"
echo "$STATE" | grep -q '"playing":false' || { echo "::error::Floe Connect's state doesn't say it's paused"; FAILED=1; }
CODE=$(connect_post /v1/control "{\"auth\":$AUTH,\"action\":\"play\"}"); sleep 4
if [ "$CODE" != 200 ] || ! playing; then echo "::error::Floe Connect couldn't play again (HTTP $CODE)"; FAILED=1; fi

# Pick up where you left off: pausing kept the queue on the server, signed by this phone.
SUB="u=floe&p=floetest&v=1.16.1&f=json"
QUEUE=$(curl -s "http://localhost:4533/rest/getPlayQueue?$SUB&c=ci")
echo "$QUEUE" | grep -q '"changedBy":"Floe on ' || { echo "::error::What's playing isn't kept on the server"; FAILED=1; echo "$QUEUE" | head -c 400; }

# Syncing: turned on, it puts its two bookmarks on the server.
tap_text "Home"; sleep 2
tap_text "Settings"; sleep 2
scroll_to "Sync your devices" && bring_up "Sync your devices"; sleep 8
shot sync
MARKS=$(curl -s "http://localhost:4533/rest/getBookmarks?$SUB&c=ci")
for kind in floe-sync floe-history; do
  echo "$MARKS" | grep -q "\"comment\":\"$kind:1:" || { echo "::error::Syncing didn't put $kind on the server"; FAILED=1; }
done
adb shell input keyevent KEYCODE_BACK; sleep 2

# Internet radio: a station on the server (here, one of its own songs) is listed and plays.
SONG3=$(curl -s "http://localhost:4533/rest/search3?$SUB&c=ci&query=Song%203&songCount=1" | grep -oE '"song":\[\{"id":"[^"]+"' | cut -d'"' -f6)
curl -s -G "http://localhost:4533/rest/createInternetRadioStation?$SUB&c=ci" --data-urlencode "name=Test Radio" \
  --data-urlencode "streamUrl=http://10.0.2.2:4533/rest/stream?u=floe&p=floetest&v=1.16.1&c=ci&id=$SONG3" >/dev/null
tap_text "Search"; sleep 2
# Search opens again where it was left, with the words typed earlier.
bounds_of "Clear" >/dev/null && tap_text "Clear"
keyboard_down
scroll_to "Radio stations" && bring_up "Radio stations"; sleep 4
expect "Test Radio" "The station isn't listed"
tap_text "Test Radio"; sleep 6
if playing; then echo "The station plays."; else echo "::error::The station doesn't play"; FAILED=1; fi
shot stations
adb shell input keyevent KEYCODE_BACK; sleep 2

# Create: the tab bar's last tab opens a menu over everything, and Playlist asks for a name.
tap_text "Create"; sleep 2
expect "Make a playlist of songs from your server" "The Create menu didn't open"
shot create
tap_text "Playlist"; sleep 3
expect "(New playlist|Give your playlist a name)" "Create, then Playlist, didn't ask for a name"
shot create-name
keyboard_down
tap_text "Cancel"; sleep 2
absent "Make a playlist of songs from your server" "The Create menu stayed open"

# Keeps playing in the background.
adb shell input keyevent KEYCODE_HOME; sleep 8
if playing; then echo "Still playing in the background."; else echo "::error::Playback stopped when Floe went to the background"; FAILED=1; fi
adb shell am start -W -n "$PKG/com.floe.app.MainActivity" >/dev/null; sleep 3

# Another device plays after this one: opening Floe offers to carry on with it here.
adb shell am force-stop "$PKG"; sleep 2
curl -s -G "http://localhost:4533/rest/savePlayQueue?$SUB" --data-urlencode "c=Floe on Test desk #abcd" \
  -d "id=$SONG3" -d "current=$SONG3" -d "position=60000" >/dev/null
adb shell am start -W -n "$PKG/com.floe.app.MainActivity" >/dev/null; sleep 8
expect "Carry on from Test desk" "What another device was playing isn't offered"
shot handover
tap_text "Carry on from Test desk"; sleep 6
if playing; then echo "Carried on."; else echo "::error::Carrying on didn't play"; FAILED=1; fi
absent "Carry on from Test desk" "The offer stayed after it was taken"

# "Hey Google, play … on Floe": the request Google Assistant sends, open and from closed (Floe only).
if [ "$PKG" = io.github.yuri054.floe ]; then
  say() { adb shell "am start -W -a android.media.action.MEDIA_PLAY_FROM_SEARCH -p $PKG --es query '$1'" >/dev/null; sleep "$2"; }
  say "Song 2 by Test Artist" 8
  expect "Song 2" "Asking for a song by voice didn't bring it up"
  expect "Close the player" "The full player didn't open for a song asked for by voice"
  if playing; then echo "Voice plays a song."; else echo "::error::Asking for a song by voice didn't play it"; FAILED=1; fi
  adb shell am force-stop "$PKG"; sleep 2
  say "play the album Test Album on Floe" 12
  expect "Song 1" "Asking for an album by voice from closed didn't start it"
  expect "Close the player" "The full player didn't open for an album asked for by voice from closed"
  if playing; then echo "Voice plays an album from closed."; else echo "::error::Asking for an album by voice from closed didn't play it"; FAILED=1; fi
  shot voice
  # "Hey Google, open Floe": opened by Google, it listens; opened any other way, it doesn't.
  adb shell pm grant "$PKG" android.permission.RECORD_AUDIO
  adb shell am start -W -a android.intent.action.MAIN -n "$PKG/com.floe.app.MainActivity" >/dev/null; sleep 3
  absent "What do you want to hear\?" "Floe listens when it wasn't Google that opened it"
  opened_by_google() { adb shell am start -W -a android.intent.action.MAIN -n "$PKG/com.floe.app.MainActivity" \
    --es android.intent.extra.REFERRER_NAME android-app://com.google.android.googlequicksearchbox >/dev/null; sleep 1; }
  opened_by_google
  expect "What do you want to hear\?" "Floe doesn't listen when Google opens it"
  shot listen
  adb shell am force-stop "$PKG"; sleep 2
  opened_by_google
  expect "What do you want to hear\?" "Floe doesn't listen when Google opens it from closed"
  adb shell input keyevent KEYCODE_BACK; sleep 2
  absent "What do you want to hear\?" "Back doesn't stop the listening"
fi

# Rewind: with a history made of copies of the listens above, through its pages to the last card.
# (Its pages never stop moving, so what's on them can't be read here: it's pictures, and no crash.)
adb shell am force-stop "$PKG"; sleep 2
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
DATA="/data/data/$PKG/databases"; mkdir -p rewind-db
for x in plays.db plays.db-wal plays.db-shm; do adb pull "$DATA/$x" "rewind-db/$x" >/dev/null 2>&1; done
if python3 - <<'PY'
import sqlite3, sys
db = sqlite3.connect("rewind-db/plays.db")
cols = "song_id, title, artist, artist_id, album, album_id, cover_art, genre, duration_s"
rows = db.execute(f"SELECT {cols} FROM plays GROUP BY song_id").fetchall()
now = db.execute("SELECT max(started_at) FROM plays").fetchone()[0]
if not rows: sys.exit("No listens to copy")
genres = ["Ambient", "Drone", "Folk", "Metal"]
for i, r in enumerate(rows):
    for n in range(14 - 2 * min(i, 5)):
        for back in (0, 366):
            at = now - (n * 5 + i + 1) * 3_600_000 - back * 86_400_000
            db.execute(f"INSERT INTO plays ({cols}, started_at, listened_ms, counted) VALUES (?,?,?,?,?,?,?,?,?,?,?,1)", r[:7] + (genres[(n + i) % 4], r[8], at, 200_000))
db.commit(); db.execute("PRAGMA wal_checkpoint(TRUNCATE)"); db.execute("PRAGMA journal_mode=DELETE"); db.close()
print("Songs in the history:", [r[1] for r in rows])
PY
then
  OWNER=$(adb shell stat -c %u:%g "$DATA/plays.db" | tr -d '\r')
  adb shell rm -f "$DATA/plays.db-wal" "$DATA/plays.db-shm"
  adb push rewind-db/plays.db "$DATA/plays.db" >/dev/null
  adb shell chown "$OWNER" "$DATA/plays.db"; adb shell restorecon "$DATA/plays.db"
  # With animations on, as on a phone, so pages can be caught turning.
  adb shell settings put global animator_duration_scale 1
  adb shell am start -W -n "$PKG/com.floe.app.MainActivity" >/dev/null; sleep 8
  YEAR=$(adb shell date +%Y | tr -d '\r')
  # From Your stats, where every layout has it: the year's card comes first.
  tap_text "Your Library"; sleep 3
  tap_text "Your stats"; sleep 4
  if scroll_to "$YEAR" && bring_up "$YEAR"; then
    sleep 6; shot rewind-start
    SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
    turn_page() { adb shell input swipe $(( W / 2 )) $(( H * 7 / 10 )) $(( W / 2 )) $(( H * 3 / 10 )) 250; }
    # Held halfway between two pages: no line where they meet.
    adb shell input swipe $(( W / 2 )) $(( H * 8 / 10 )) $(( W / 2 )) $(( H * 35 / 100 )) 6000 & sleep 4; shot rewind-between; wait $!
    sleep 4; shot rewind-second
    for n in 3 6 9 12; do turn_page; sleep 2; turn_page; sleep 2; turn_page; sleep 4; shot "rewind-$n"; done
    adb shell dumpsys audio | grep -E "u/pid:$(adb shell stat -c %u "/data/data/$PKG" | tr -d '\r')/" | grep -q "state:started" && echo "Rewind's song plays." || echo "::warning::No song heard under Rewind"
    for n in $(seq 1 24); do turn_page; sleep 1; done
    # The emulator itself has died here (Android 14, twice): adb would then wait for it until the job's time is up.
    [ "$(timeout 20 adb get-state 2>/dev/null)" = device ] || { echo "::error::The emulator went away while Rewind's pages turned"; exit 1; }
    sleep 5; shot rewind-end
    adb shell input tap $(( W * 90 / 100 )) $(( H * 91 / 100 )); sleep 5; shot rewind-cards
    adb logcat -d | grep -q "FATAL EXCEPTION" && { echo "::error::Rewind crashed"; FAILED=1; }
    adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2
  else
    echo "::error::Rewind isn't offered in Your stats"; FAILED=1
  fi
  adb shell settings put global animator_duration_scale 0
else
  echo "::error::Couldn't make a history for Rewind"; FAILED=1
fi

# Rotate and back, to check nothing is lost or crashes.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 3
adb shell settings put system user_rotation 0; sleep 3
shot final

# The look, as text in the log, for reviewing without the artifacts.
for name in login home album nowplaying seek lyrics queue library stats artist artwork browse genre search settings servers library-two-servers collection albums-back artist-back album-source hidden connect sync stations handover voice listen create create-name rewind-start rewind-between rewind-second rewind-3 rewind-6 rewind-9 rewind-12 rewind-end rewind-cards; do
  [ -f "shot-$name.png" ] || continue
  # Rewind's pictures are big: smaller, where there's something to do it with.
  case $name in rewind-*) convert "shot-$name.png" -resize 540x -quality 80 "small.jpg" 2>/dev/null && { echo "BEGIN-SHOT $name"; base64 -w 0 small.jpg; echo; echo "END-SHOT $name"; continue; };; esac
  echo "BEGIN-SHOT $name"; base64 -w 0 "shot-$name.png"; echo; echo "END-SHOT $name"
done

adb logcat -d > logcat.txt
if grep -q "FATAL EXCEPTION" logcat.txt || [ -z "$(adb shell pidof $PKG)" ]; then
  echo "::error::Floe crashed"
  grep -A 60 "FATAL EXCEPTION" logcat.txt || grep -iE "$PKG|AndroidRuntime" logcat.txt | tail -80
  exit 1
fi
[ "$FAILED" = 0 ] || exit 1
echo "Floe is running."
