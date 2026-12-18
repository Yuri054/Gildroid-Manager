# Plan: Spotify features Floe is missing

Written 2026-12-16, after comparing Floe with Spotify (social features left out). Floe already
has crossfade, volume normalization, Android Auto, downloads, lyrics, the sleep timer, Rewind,
Made For You, playing on other devices, background videos and audiobooks.

Order is by value for the work: phase 1 shares one piece of code across three features.
Each item lists where it goes, how it works, what can go wrong, and how to check it.
Nothing here is started. The next release is 1.7.0; any of this can go in it or later.

---

## Phase 1: radio, autoplay, Smart Shuffle (one engine, three features)

**Status (2026-12-16): on the branch, compile-checked by a branch push run.** What differs from the plan below:
- "Heard in the last hour" is the stats log (`PlayLog.songsSince`, when Keep stats is on) plus
  what this run of the app played (`Radio.heard`).
- Artist radio is in the artist page's menu only, not a button on the page.
- Autoplay lives in `PlayerConnection.autoplay()` (on every player event), not PlaybackService:
  it adds 20 songs when one song is left (none, when shuffled). With shuffle on it drops what's
  been played and turns shuffle off first, since shuffle would scatter new songs among the
  played ones. Radio queues always extend; the setting is in Settings → Streaming.
- Smart Shuffle is on the players' shuffle buttons and the queue sheet's toggle, not the album
  and playlist page buttons (they start playback, so they stay plain). Sparkle rows in the queue
  have a plus that keeps the song (`keepSmart`: likes it, or adds it to the playlist, whose id
  `PlaySource.id` now carries). Turning it off takes the added songs back out.

### 1. The engine: `player/Radio.kt` (new)

`Radio.from(seed)` returns songs like a seed, in order, without repeats:

- **Seed kinds:** a song, an album, an artist, a playlist.
- **Sources, in order:**
  1. Your server's `getSimilarSongs2` (artist id) and `getSimilarSongs` (song or album id).
     Navidrome answers these from Last.fm, so they only work when Navidrome has its Last.fm
     agent on; otherwise they come back empty.
  2. `getTopSongs` for similar artists from `getArtistInfo2` (already used by the artist
     page), for servers without similar songs.
  3. Last resort: songs from the same genre (`getSongsByGenre`), then `getRandomSongs`.
- **Mixing:** about a third from the seed's own artist, the rest from similar artists; no
  artist twice in a row; nothing played in the last hour (the play log has it); hidden albums
  left out (HidingSubsonic already does that).
- **Merged servers:** asks each server and merges, as `MergedSubsonic.randomSongs` does.
- **Paging:** hands out 25 at a time and fetches more as the queue runs low, so radio is endless.
- Needs `similarSongs` / `similarSongs2` / `songsByGenre` in `api/Subsonic.kt`, with the
  same in `MergedSubsonic` and `HidingSubsonic`.

### 2. Radio

- **Where:** "Go to song radio" in the song menu, "Go to album radio" in the album menu (the
  place Spotify has it, left out earlier), "Go to artist radio" on the artist page and in
  its menu, "Go to playlist radio" in the playlist menu.
- **What it opens:** plays at once, source `PlaySource("Radio", "<name> Radio")`, so the player
  reads "Playing from radio". Spotify opens a radio playlist page; Floe can start by just
  playing, and add a page later if wanted.
- **Check:** with and without Navidrome's Last.fm agent; on a Bandcamp-only artist.

### 3. Autoplay

- **What:** when an album, playlist or Liked songs plays to its end, carry on with radio seeded
  from what just played, as Spotify does.
- **Where:** `PlaybackService` already notices the end (`backToFirst`). With autoplay on, it
  appends radio songs as the queue nears its end instead, and the queue sheet shows them under
  "Autoplay: similar music".
- **Setting:** "Autoplay" (Playback), on by default, as Spotify.
- **Not for:** audiobooks, radio itself (already endless), or the sleep timer's "end of track".

### 4. Smart Shuffle

- **What:** a third shuffle state. The shuffle button cycles off, shuffle, Smart Shuffle (the
  arrows with a sparkle, as Spotify's). Every few songs one recommendation is slipped in,
  marked with a sparkle in the queue and on the song row, with a quick "add to this playlist".
- **Where:** `PlayerConnection` (the state), the shuffle buttons in both players and on
  album and playlist pages, `FloeIcons` (a sparkle shuffle glyph to draw).
- **Only for:** playlists and Liked songs, as on Spotify; albums keep plain shuffle.

---

## Phase 2: things that look outward

**Status (2026-12-16): on the branch, compile-checked by a branch push run.** What differs from the plan below:
- What's New (`data/NewReleases.kt`, `WhatsNewScreen.kt`): in the side menu (Bolt icon, with a
  count of unseen releases), a bell in the classic Home header, and a "New releases for you"
  shelf on Home after Recently added. "New" is the past week, "Earlier" the rest of 8 weeks.
  Deezer is asked only with Music beyond your server or Full discographies on; otherwise only
  your server's albums with a full release date count. The first look never notifies.
- Notifications: Settings → Beyond your server → New release notifications (off by default,
  asks for the permission on Android 13+), `data/ReleaseWorker.kt` via WorkManager once a day;
  tapping one opens What's New.
- Equalizer (`player/Eq.kt`, `EqualizerScreen.kt`): in Settings → Streaming, not a Playback
  section. Horizontal band sliders (half-dB steps), the phone's presets as pills, Reset to
  flat, and "Open the phone's own equalizer" where the phone has one.
- Widget (`widget/NowPlayingWidget.kt`, Glance 1.1.1): one widget that's a row at 4x1 and puts
  the controls under the song when taller. PlaybackService writes `WidgetState` on song and
  play changes. Dark (#1F1F1F) in both themes for now.

### 5. New releases from artists you follow

- **What:** a "What's New" page (bell icon by Home's avatar, as Spotify): releases from
  followed artists in the last 8 weeks, newest first, owned ones playable, the rest greyed
  with "Find on Bandcamp" (as the artist page's "Not in your library" does).
- **How:** `WorldSearch.discography` for each followed artist (Deezer, with the namesake
  filter), checked once a day, at most one artist a second; results kept on the phone.
- **Release Radar style shelf** on Home: the newest few, when there are any.
- **Notifications (optional, off by default):** "New from <artist>", once per release, using
  WorkManager once a day. Needs the notification permission asked for when it's turned on.
- **Check:** artists with Deezer namesakes (Erang), artists only on Bandcamp (no Deezer page).

### 6. Equalizer

- **What:** Settings, Playback, Equalizer: on/off, presets (Flat, Bass boost, Vocal, Rock and so
  on), and band sliders, as Spotify's.
- **How:** Android's built-in `android.media.audiofx.Equalizer` on ExoPlayer's audio session id,
  set up in `PlaybackService`, re-attached when the session changes. Bands and presets come
  from the phone, so they differ between phones; Floe saves your levels and reapplies them.
- **Risk:** some phones (or Bluetooth paths) ignore it. Offer "Open the phone's own equalizer"
  as a fallback where one exists.

### 7. Home screen widget

- **What:** now playing: cover, title, artist, play/pause, previous, next; tapping opens the
  player. Two sizes (4x1 and 4x2).
- **How:** Jetpack Glance (adds the `glance-appwidget` dependency), reading the media session
  so it updates as songs change, and sending its controls back to it.
- **Check:** after the phone restarts, with nothing playing, in dark and light themes.

---

## Phase 3: smaller pieces

**Status (2026-12-16): on the branch, compile-checked by a branch push run.** What differs from the plan below:
- Hide song (`data/PlaylistPrefs.kt`): in every playlist's song menu (yours or not); a hidden
  song is greyed, tapping it says how to show it, and Play/Shuffle leave it out.
- Exclude from your taste profile (playlist menu): plays from it stay out of the stats log, so
  out of Stats, Rewind and the daylist. They're still reported to the server. It doesn't change
  radio, which seeds from the queue itself.
- Recommended songs: under playlists you own, 10 from `Radio.songs`, tap to hear, plus to add,
  Refresh leaves out what was shown.
- Daylist (`data/Daylist.kt`): a card on Home after the quick tiles; morning 5–11, afternoon
  12–16, evening 17–20, late night otherwise; the past 90 days at this time of day (all of them
  under 15 plays); named "<top two genres> <weekday> <part>". Plays as a radio, so it's endless.
- Share cards (`ui/components/ShareCard.kt`): "Share as image" in song menus, and a share
  button on the full lyrics screen to pick up to five lines.

### 8. Hide song, and leave out of your taste

- **Hide song** (in a playlist's song menu): the song stays in the playlist but greyed and
  skipped, as on Spotify. Kept on the phone per playlist (the server has no such flag).
- **Exclude from your taste profile** (playlist menu): plays from that playlist don't count
  toward Rewind, Made For You, or radio seeds. Kept on the phone.

### 9. Recommended songs under your playlists

- At the end of a playlist you made: "Recommended songs", ten from the radio engine seeded
  by the playlist, each with a "+" to add it, and Refresh, as Spotify.

### 10. Daylist-style mixes

- A Home card whose mix changes with the time of day (morning, afternoon, evening, late
  night), built from what you've played at that time before (the play log has times) plus
  radio. Named after its top genres, as Spotify's daylist ("chill indie evening").

### 11. Share cards

- Share a song, or a few lines of its lyrics, as an image: cover, title, artist (and the lines)
  on the cover's colour, sized for stories; through Android's share sheet.

---

## Background videos (open question from the same chat)

Not a Spotify gap, but undecided. Spotify Canvas itself was ruled out: getting its token now
means extracting secrets Spotify rotates to block third-party apps. Proposed instead, waiting
on the user:

- **From a link…** beside "From your phone": download any direct video link.
- **Find on the Internet Archive:** search by artist and song, pick a result. Mostly older or
  independent music.

---

## Suggested releases

- **1.7.0:** what's on the branch now, plus phase 1 if wanted.
- **1.8:** phase 2.
- **After:** phase 3, as wanted.
