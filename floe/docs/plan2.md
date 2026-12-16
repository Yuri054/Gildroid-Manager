# Plan 2: what Floe still lacks next to Spotify

Written 2026-12-16, after `docs/plan.md` was finished (all three phases shipped in 1.7.0).
Social features (Jam, Blend, collaborative playlists) and Chromecast stay out, as before.
Order is by value for the work. Nothing here is started.

---

## Phase 1: podcasts

The largest gap. Navidrome has no podcasts, so everything is kept on the phone, as audiobooks are.

### 1. Finding shows: `api/Podcasts.kt` (new)

- **Search:** Apple's public podcast directory, `https://itunes.apple.com/search?media=podcast&term=…`
  (no key or account). It gives each show's name, author, artwork and RSS feed address.
- **Top shows** for Browse: `https://itunes.apple.com/<country>/rss/toppodcasts/limit=50/json`,
  by genre where wanted (the same genre ids Apple uses).
- **A show's episodes:** read its RSS feed itself (XmlPullParser, built into Android): title,
  date, length (`itunes:duration`), description (as plain text), audio address
  (`enclosure`), episode artwork, and chapters where the feed gives them
  (`podcast:chapters`). Feeds are fetched straight from the show's host, so no one but that
  host and Apple sees what you listen to.
- **In the player** an episode is a song with id `pod:<feed hash>/<episode guid hash>`, as books use
  `book:`: streamed from its own address, left out of scrobbles, stats, lyrics, likes, radio
  and Smart Shuffle. `Items.playable` gets a branch for it, with cache key `<id>@0`.

### 2. Following and progress: `data/Podcasts.kt` (new)

- **Followed shows**, kept on the phone with when each was last checked. A daily look (the
  WorkManager job What's New already uses) fetches their feeds for new episodes.
- **Where you are** in each episode, reusing how `BookProgress` notes a position on pause, on
  skip and every half minute. An episode counts as played past 95% or within its last minute.
- **Notifications** for new episodes, off by default, in the same channel as new releases.
- **Downloads:** episodes download through `Downloads` like songs (key `<id>@0`), with an
  optional "Keep the newest N unplayed" per show and "Remove when played".

### 3. Screens

- **Library:** followed shows appear among your albums and playlists, with a "Podcasts" pill
  (togglable under Library layout, as Audiobooks is). A show's row says how many are new.
- **Show page:** artwork, name, author, Follow, About (the description, collapsible), then
  episodes newest first, each with date, length, a progress bar or "Played", and a download
  button. Sort: newest or oldest first. As Spotify's.
- **Episode page:** opens from a row's menu: the full notes with tappable times ("12:30"
  seeks there) and links.
- **Search:** a "Podcasts" pill in search results, and a "Podcasts" tile in Browse.
- **Home:** "Continue listening" shelf for episodes in progress, and "New episodes" when any.
- **Player:** speed (shared with audiobooks: `bookSpeed` becomes a spoken-word speed), skip back
  15 s and forward 30 s in place of previous and next, chapters in the queue sheet when the
  feed has them. The sleep timer's "End of episode" uses the existing end-of-track option.

### What can go wrong

- Feeds vary: missing durations (fall back to the player's), HTML in descriptions, redirects
  through tracking prefixes (Podtrac, Chartable); follow redirects across http and https.
- Some hosts insert ads, so an episode's length changes between plays; positions are kept
  in ms and clamped to the length.
- Big feeds (1,000+ episodes): parse on IO, keep only the first 300 per show on the phone.

**Check:** a big show with chapters, a show with only http audio, offline playback of a download,
resuming after the phone restarts, the daily look with notifications on.

---

## Phase 2: smaller everyday pieces

### 4. Playlist folders

- **What:** in Library, "Create folder" (the plus menu, as Spotify), then "Move to folder"
  in a playlist's menu. A folder is a row with a folder glyph; opening it shows its
  playlists; folders can hold folders.
- **How:** kept on the phone (`data/PlaylistFolders.kt`: folder id, name, parent, playlist
  ids). Playlists not in any folder show at the top level as now. Pins can pin a folder.
- **Risk:** other devices won't see them until syncing (item 8) exists.

### 5. Song credits

- **What:** "View credits" in the song menu, as Spotify's sheet: Performed by, Written by,
  Produced by, each name tappable when the artist is on your server.
- **How:** first the song's own tags where the server gives them (OpenSubsonic `contributors`;
  check which Navidrome version sends them); then MusicBrainz: find the recording by artist, title
  and length, ask for `artist-rels` and `work-rels` (writers sit on the work). Kept on the
  phone once found.
- **Risk:** MusicBrainz asks for one request a second; queue lookups. Little-known music often
  has no credits: say "No credits known" rather than show an empty sheet.

### 6. Lyrics translation

- **What:** a "Translate" button on the lyrics screen when the lyrics aren't in your phone's
  language, as Spotify: each line's translation in smaller grey text under it, synced lines too.
- **How:** with your Gemini key (already used by Vibe mixes): send the lines, ask for a
  line-for-line translation as JSON, keep it on the phone with the lyrics. Language detection
  from Android's `TextClassifier` or a quick Gemini question. Without a key, the button says so.
- **Risk:** the line count must match; if it doesn't, retry once, then show it unsynced.

---

## Phase 3: larger and optional

### 7. Mixed playlists

- **What:** Spotify's "Mix" for playlists: songs blend into each other at fitting points
  rather than a fixed crossfade.
- **How:** Floe's crossfade already overlaps songs; a mix would choose where. Find the outro's
  quiet or steady part and the next intro's start from the audio itself (loudness envelope,
  worked out while the song is cached), and match tempo only where both songs are within a few
  BPM. Hard to make sound good; start with "smart crossfade points" and stop there if
  beat-matching isn't worth it.

### 8. Syncing phone-only data between devices

- From `docs/ideas.md`: likes on Bandcamp songs, history, pins, hidden albums, themes, and
  now podcasts and folders, through a hidden "Floe sync" playlist on your server whose
  comment carries the data, merged by time. Worth doing once podcasts and folders exist, as
  they add the most data kept only on the phone.

### 9. AI DJ (probably not)

- Spotify's DJ talks between songs. Floe could have Gemini write a line about the next song and
  the phone's text-to-speech say it over the outro. Mostly a novelty; listed for completeness.

### 10. Wear OS app (probably not)

- A watch app showing what's playing, with controls. Media3 already shows Floe's controls on a
  Wear OS watch through the phone's media session, so a separate app adds little.

---

## Suggested releases

- **1.8:** podcasts (phase 1).
- **1.9:** folders, credits, translation.
- **Later, as wanted:** syncing, then mixed playlists.
