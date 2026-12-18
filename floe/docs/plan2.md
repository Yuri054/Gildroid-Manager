# Plan 2: what Floe still lacks next to Spotify

Written 2026-12-16, after `docs/plan.md` was finished (all three phases shipped in 1.7.0).
Social features (Jam, Blend, collaborative playlists) and Chromecast stay out, as before.
Order is by value for the work. **Status (2026-12-16): phases 1 and 2 are built on the branch
for 1.8, not yet compile-checked or released** (see HANDOFF's Unreleased for what differs).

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

## Phase 2: credits, folders, translation

Laid out from the user's Spotify screenshots of 2026-12-16 (described below; measure them
again when building, as usual: the full-size ones are 923 px wide, about 2.25 px per dp).

### 4. Song credits

**As Spotify shows them:**
- **In the scrolling player**, a "Credits" card after the About the artist card (and where
  Spotify has its concert card): dark grey, rounded; "Credits" bold left, "Show all" green right.
  Rows: the main artist with "Main Artist" under the name and a "Follow" outline pill on the
  right; then the next two people, each with all their roles on one grey line joined by " • "
  ("Writer • Producer • Bass Guitar • Backing Vocals").
- **Show all** opens a sheet: drag handle; the song's title (bold) and artist centred; a divider;
  then sections with big bold headings, each person a name with their roles in grey under it:
  - **Artist:** the main artist, "Main Artist", Follow.
  - **Composition & Lyrics:** Writer, Composer, Lyricist.
  - **Production & Engineering:** Producer, Mixing Engineer, Mastering Engineer, Recording
    Engineer, Engineer, Assistant Engineer.
  - **Performers:** instruments and voice ("Rhythm Guitar • Lead Vocals", "Drums").
  - **Sources:** the record label.
  - People sorted by name within a section; a person in several roles in a section is one row.
  - Spotify ends with a "Report error" pill. Floe's says "Fix on MusicBrainz" and opens the
    recording's MusicBrainz page, since that's where the credits come from.
- A name that matches an artist on your server opens their page; Follow uses Floe's followed
  artists (the ones What's New watches). Also "View credits" in the song menu, opening the sheet.

**Where the credits come from:**
- The server first, where it sends them (OpenSubsonic `contributors`; check which Navidrome
  version sends them from tags).
- Otherwise MusicBrainz (`api/Credits.kt`): find the recording by artist, title and length (the
  album's MusicBrainz id narrows it when the server has one), then ask for
  `artist-rels+work-rels+work-level-rels+releases+labels`. Map: `producer`; `mix` → Mixing
  Engineer; `mastering`; `recording` → Recording Engineer; `engineer` (with the "assistant"
  attribute → Assistant Engineer); `instrument` and `vocal` with their attributes ("guitar"
  → Guitar, "lead vocals" → Lead Vocals); on the work, `composer`, `lyricist`, `writer`.
  Where the recording has no production credits, take the release's (albums are often credited
  as a whole). Sources: the release's label.
- One MusicBrainz request a second, queued; kept on the phone once found, and "nothing" kept
  for a week so it isn't asked again every play.
- No credits found: the card shows only the main artist and no Show all, as Spotify does with
  sparse songs.

### 5. Playlist folders

**As Spotify has them:**
- **In Library**, a folder is a tile like a playlist's: a grey square with a thin folder outline
  in the middle, its name, and "1 playlist" / "3 playlists" under it. In list layout, the same as
  a row.
- **Making one:** Library's "+" opens a sheet with two rows, each a round grey icon, bold title
  and grey line: "Playlist — Create a playlist with songs" and "Folder — Organize your
  playlists". Inside a folder the same "+" makes the new playlist or folder inside it.
- **A folder's page:** back arrow, the name big and bold, then ⋮, + and ▶ on the right of the
  top bar (▶ plays every playlist in it in order). Under it the usual "Recents" sort and the
  grid/list toggle, then its playlists and folders.
- **Its ⋮ menu:** the folder (tile, name, "1 playlist") as the sheet's header, then "Move to
  folder", "Rename folder", "Delete folder" (outline icons). Deleting a folder keeps its
  playlists: they move up a level.
- **A playlist's menu** gets "Move to folder", which opens a list of folders (plus "Library",
  for the top level, and "New folder").
- Pins still pin a playlist kept in a folder, and a folder can be pinned.

**How:** `data/PlaylistFolders.kt`, kept on the phone: folders (id, name, parent, when made),
and which folder each playlist is in. Library leaves out playlists that are in a folder and
shows the folder instead; search and the Playlists pill still find them. Nav route
`folder/<id>`. A playlist deleted on the server just drops out of its folder.
Other devices won't see folders until syncing exists (later).

### 6. Lyrics translation

**As Spotify has it:**
- On the lyrics screen (full lyrics, and the scrolling player's lyrics card), a white pill at the
  bottom left above the seek bar: the translate glyph (文A) and the language ("English").
  Shown only when the lyrics are in another language than the phone's.
- With it on, each line has its translation under it: smaller (about two thirds the size),
  regular weight, a little dimmer than the line itself, a small gap before the next line.
  Synced lines highlight both together.
- Tapping the pill opens "Translate lyrics" (centred title, divider) with "Off", the phone's
  language, and other languages, the chosen one with a green check.
- Unsynced lyrics keep Floe's own note that they aren't time-synced; the translation shows
  the same way.

**How:**
- With your Gemini key (Vibe mixes already use it): send the lines numbered, ask for a
  line-for-line translation as JSON, check the count matches (try once more, else show what
  came unsynced). Kept on the phone with the lyrics, per language.
- Which language the lyrics are in: Android's on-device `TextClassifier`
  (`detectLanguage`, Android 10+), or the same Gemini answer as a fallback.
- The list offers the phone's language first, then those you've chosen before, then a
  "More languages" list.
- Without a Gemini key the pill isn't shown; the setting's place (Settings › Vibe mixes) says it
  also translates lyrics.
- The share card's line picker shares the original lines, as now.

---

## Later (not now)

The user plans these, but not yet:

- **A DJ feature**, in some form: for instance Gemini writing a short line about what's next,
  said by the phone's text-to-speech over the outro, built on Vibe mixes. To be planned when
  wanted.
- **Syncing phone-only data between devices:** likes on Bandcamp songs, history, pins, hidden
  albums, themes, and by then podcasts and folders, through a hidden "Floe sync" playlist on
  your server whose comment carries the data, merged by time (see `docs/ideas.md`).

Dropped: mixed playlists (beat-matched transitions) and a Wear OS app.

---

## Release

- **1.8:** everything above in one release, at the user's ask (2026-12-16): podcasts, credits,
  folders and translation. Build in any order; compile-check once before releasing.
- **Later:** the DJ and syncing.
