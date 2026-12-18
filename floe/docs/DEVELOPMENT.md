# Floe development guide

This is the reference for developing Floe, written for an AI coding agent (or a person) new to
the code. It explains how the app is built and released, how its parts fit together, the
conventions the code follows, and the traps that have already caught someone.

Read alongside:

| File | What it's for |
| --- | --- |
| [`docs/HANDOFF.md`](HANDOFF.md) | Release history, what's unreleased, how the user likes to work, and the exact release commands. **Read it before every session.** |
| [`docs/CODEMAP.md`](CODEMAP.md) | Generated list of every Kotlin file and its public declarations, with their KDoc. Regenerate with `python3 floe/docs/tools/codemap.py > floe/docs/CODEMAP.md`. |
| [`README.md`](../README.md) | User-facing feature list. Some details are older than the code (see "Stale docs" below). |
| [`THEMES.md`](../THEMES.md) | The theme file format. |
| [`docs/connect.md`](connect.md) | The Floe Connect protocol (playing on another device on the Wi-Fi). |
| [`docs/notes/spotify-measurements.md`](notes/spotify-measurements.md), [`spotify-row-press.md`](notes/spotify-row-press.md) | Measurements taken from Spotify screenshots and recordings. |
| `docs/plan.md`, `docs/plan2.md`, `docs/todo.md`, `docs/ideas.md` | Past plans and open ideas. |

Version at the time of writing: **1.8.3, versionCode 81** (`app/build.gradle.kts`).

---

## 1. What Floe is

Floe is an Android music player for a self-hosted **Navidrome** or other **Subsonic-API**
server (Gonic, Airsonic and others). It's written in Kotlin with Jetpack Compose and Media3.
Since late 2026, most of the UI work has been matching **Spotify's** Android app closely
(layouts, spacing, colours, animations) in the "Encore" theme, while keeping Floe's own
themes working.

Main features:

- Home, Search and Your Library tabs, plus a Create tab.
- Album, artist and playlist pages, Liked songs, and a mini player over a full-screen player
  sheet.
- Playback through a Media3 session service: notification, lock screen, Bluetooth, Android Auto
  and the home-screen widget.
- Songs cached as they play, plus downloads kept for good.
- More than one server merged into one library.
- Hidden albums.
- Lyrics from the server or LRCLIB, with translation through Gemini.
- Vibe mixes, chosen by Gemini from your library.
- Listening stats and Floe Rewind (a yearly or monthly recap, like Wrapped). The play log is
  kept on the phone.
- Radio, autoplay and Smart Shuffle.
- Free audiobooks from LibriVox and podcasts from Apple's directory.
- Floe Connect: play on another phone on the same network.
- An equalizer, background videos ("Canvas"), a playlist cover designer, credits, and What's New
  for artists you follow.
- Themes, plus a Christmas overlay.

Floe is distributed only as a GitHub release in this repository, `floe-v<version>`.
**Gildroid Manager** (the root app of this monorepo) installs and updates it from there.

**Identity:**

- Package and namespace: `com.floe.app`.
- applicationId: `io.github.yuri054.floe`.
- minSdk 26; target and compile SDK 35.

---

## 2. Ground rules for an agent

These come from `CLAUDE.md`, `HANDOFF.md` and the user's standing instructions. Follow them
exactly.

1. **There's no Android SDK in the cloud container.** You can't compile or run the app
   locally. GitHub Actions is the only compiler.
2. **Push every commit with `[skip ci]`** in the message. The user finds a CI run after every
   change too slow. Do one compile-check (a push without `[skip ci]`) just before a release,
   fix what breaks, then cancel the leftover runs.
3. **Don't build or release unless asked.** "Build and release" means release and let the
   launch tests run and report them. "Skip tests" means cancel the launch tests once the
   release is published.
4. **Never print signing secrets, never force-push, no pull requests unless asked, never
   delete releases** without explicit approval.
5. Develop on the session's branch. Push to `main` only for a release, as a fast-forward of
   the branch.
6. Commit as `git -c user.name="Claude" -c user.email="noreply@anthropic.com"`.
   - End messages with the session's attribution lines.
   - No model identifiers in commits or code.
   - No personal details (email, names) in repository files.
7. **No Spotify (or Google) logos, fonts or artwork.** Draw original look-alikes; Floe's own
   mark is `R.drawable.ic_floe_mark`. Matching layout, spacing and motion is fine.
8. **Measure, don't guess**, when matching a screenshot or recording.
   - Screenshots are 1080×2340 at 3 px per dp.
   - Displayed images are often 923 px wide: multiply by 1.17 for device pixels.
   - Recordings are 120 fps. Pull frames with ffmpeg and sample pixels with PIL.
   - Put the measurements and the date in the KDoc of the code you change (see §14).
9. Keep one background wait loop at a time (polling CI, for example).
10. Small fixes get patch versions (1.8.2 → 1.8.3).

---

## 3. Repository layout

The monorepo is `Yuri054/Gildroid-Manager`. Floe lives in `floe/`:

```
floe/
├── app/
│   ├── build.gradle.kts           versionCode/versionName, deps, signing, BuildConfig.COMMIT
│   ├── proguard-rules.pro         R8 is on for release (minify)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/themes/      built-in themes: floe-classic, encore, nightglow, wavelength (.json)
│       │   ├── java/com/floe/app/  all Kotlin (~38k lines, ~150 files), see §5
│       │   └── res/                Figtree fonts, launcher icons (snow, polar), widget layout,
│       │                           network_security_config (allows http and user CAs),
│       │                           automotive_app_desc (Android Auto)
│       └── test/java/com/floe/app/ JVM unit tests (JUnit 4 + real org.json), see §4.3
├── build.gradle.kts, settings.gradle.kts, gradle/libs.versions.toml, gradlew
├── design/                         logo sources and renders (not packaged)
├── docs/                           this file, HANDOFF, CODEMAP, notes, tools/
│   └── tools/apkcert.py            prints an APK's v1/v2 signing certificate digests
│   └── tools/codemap.py            regenerates CODEMAP.md
├── release-notes/<versionCode>.md  release body, published by CI
├── README.md, THEMES.md
.github/workflows/floe.yml          Floe's CI and release workflow (repository root)
.github/scripts/floe-smoke-test.sh  the emulator launch test
```

There is also a separate repository, `Yuri054/Floe`, with an `android/` copy frozen at
1.6.16, a Rust `core/` and a GTK4 `linux/` app. **Android is not built or released from
there.** All Android work happens here in `floe/`.

---

## 4. Toolchain, build, CI and release

### 4.1 Versions

From `gradle/libs.versions.toml`:

- AGP 8.7.3, Kotlin 2.1.0.
- Compose BOM 2024.12.01 with material3, material-icons-extended and ui.
- Media3 1.5.1: exoplayer, session, datasource, database.
- Coil 2 (compose), androidx.palette, lifecycle 2.8.7, WorkManager, Glance (widget),
  profileinstaller.
- Java 17 on CI.

Limits of this Compose BOM that have bitten before:

- material3 has no `sheetGesturesEnabled` on `ModalBottomSheet`.
- There's no `TextAutoSize`.
- Shared-element APIs are experimental.

Check that an API exists in this BOM before using it. A wrong guess costs a CI round trip.

### 4.2 Build configuration (`app/build.gradle.kts`)

- `versionCode` / `versionName`: bump both for every release.
- `BuildConfig.COMMIT`: the short git hash, shown in Settings › About.
- Release signing reads `keystore.properties`, which CI writes from repository secrets.
  Without it the build uses a debug key, except on a dispatch, where missing secrets fail the
  run.
- R8 minify is on for release. Reflection-free code is the norm; `org.json` and Media3 need no
  extra keep rules beyond `proguard-rules.pro`.
- UI text is hard-coded English in Kotlin. `strings.xml` holds only `app_name` and the
  widget description. Don't start moving strings to resources piecemeal.

### 4.3 Unit tests

`app/src/test/java/com/floe/app/` contains JVM tests:

- ApiTest, ArtworkTest, CollectionStatsTest, ConnectProtocolTest, CoverKeyTest,
  GenreNamesTest, LyricsTest, MultiServerTest, PhotoOffsetTest, PlayBackupTest,
  PlayCountsTest, ResponseCacheTest, SplitAlbumsTest, StatsTest, ThemeSpecTest,
  VibeTasteTest, VibeTest.

They test pure logic: parsing server JSON, merging servers, stats maths, theme parsing, the
Connect protocol. CI runs `./gradlew testDebugUnitTest` before building, so a failing test
blocks the release.

When you add parsing or maths, add a test next to these. Keep logic out of Composables where
practical so it can be tested.

### 4.4 CI: `.github/workflows/floe.yml`

**Triggers:**

- A push touching `floe/**`, the workflow or the smoke script.
- PRs touching `floe/**`.
- `workflow_dispatch`.

Concurrency group `floe-<ref>`: a new push cancels an in-progress push run; dispatches queue.

**Job `build`:**

1. Reads the version from `build.gradle.kts`.
2. On a dispatch, fails if release `floe-v<ver>` already exists.
3. Runs the unit tests.
4. Checks that the artwork and lyrics services still answer in the expected shape
   (non-blocking).
5. Writes the keystore.
6. Runs `assembleRelease`, then uploads `Floe-<ver>.apk` as an artifact.
7. **On a dispatch only:** `gh release create floe-v<ver> --latest=false`, with
   `release-notes/<code>.md` as the body. `--latest=false` keeps Floe from displacing the
   manager's own "latest" release.

**Job `launch-test`** (after `build`, matrix API 28 / 34 / 36):

- Starts a real Navidrome in Docker with generated songs.
- Boots an emulator and runs `.github/scripts/floe-smoke-test.sh`. The script signs in,
  browses Home, plays an album, opens the player and seeks, then checks:
  - Your Library, Search and genres, Settings.
  - Save all covers.
  - A second server, the collection counts, and album and artist back-navigation.
  - The server label on an album.
  - Hide and unhide.
  - The Floe Connect `/v1/info` endpoint.
  - The Create menu.
  - Background playback and rotation.
- Leaves `logcat.txt` and screenshots as artifacts.

**Known state:** several smoke checks have been failing for a while because the UI changed
under them (Encore layout):

- "Settings has no vibe mix section"
- "Save all covers didn't finish"
- "Your collection doesn't count 33 songs across the two servers"
- "Unhiding didn't take the album out of Hidden"
- "No 'Show everything' to tap"

API 28 is also flaky ("A hidden album still shows on Home"), and the Connect check is flaky on
API 36. The release is published before the launch tests run, so these failures don't block
releasing. The user hasn't yet said whether to fix the script. Don't change it unasked.

### 4.5 Compile-check a branch

1. Push a commit **without** `[skip ci]`.
2. Find the run: `gh api "repos/Yuri054/Gildroid-Manager/actions/runs?branch=<branch>"`. Pick
   the one named "Floe" with the pushed `head_sha`.
3. Poll its `build` job.
4. On failure, read the errors:
   `gh api repos/$R/actions/jobs/$JOB/logs | grep -E "^.{29}e: |error:"`.
5. Branch pushes also start the manager's "Build" workflow. Cancel it, and cancel the Floe
   run's launch tests once `build` is green:
   `gh api -X POST repos/$R/actions/runs/$RUN/cancel`.

Only `gh api` (REST) works in this environment. `gh pr`, `gh run` and other porcelain
commands are refused.

### 4.6 Release

The exact commands are in `HANDOFF.md` › "Floe release, step by step". In outline:

1. Compile-check the branch (§4.5).
2. Bump `versionCode` and `versionName`.
3. Write `release-notes/<code>.md`: short, user-facing bullets.
4. Update `HANDOFF.md`.
5. Make the HEAD commit `Floe x.y.z [skip ci]`.
6. Push the branch, then push to main:
   `git fetch origin main && git merge-base --is-ancestor origin/main HEAD && git push origin HEAD:main`.
7. **Wait a few seconds**, then dispatch `floe.yml` on `main`. An immediate dispatch once
   built the previous main sha and failed with "Release … already exists"; re-dispatching
   fixed it.
8. Poll `releases/tags/floe-v<ver>` for the APK asset id.
9. Download it with `gh api -H "Accept: application/octet-stream" …/releases/assets/$ID`.
10. Verify the signature:
    - `python3 -I floe/docs/tools/apkcert.py x.apk` must print v2
      `26:DB:C4:DC:AC:6D:CE:CA:BC:B4:F4:76:68:29:1B:F9:04:30:58:F9:BE:EB:EF:F8:F7:70:B1:62:BD:5F:7C:99`.
    - A different certificate means users can't update. Stop and tell the user.
11. Verify the version with `unzip -p x.apk AndroidManifest.xml | strings -n 3 -e l`.

---

## 5. Source tree

Everything is under `app/src/main/java/com/floe/app/`:

| Folder | Role |
| --- | --- |
| `FloeApp.kt` | The `Application`: holds every app-wide object (§6.1). |
| `MainActivity.kt` | The single activity: navigation stack, routes, tab bar, player sheet, overlays (§6.2). |
| `CrashLog.kt` | Saves the last crash; the next launch shows it (`CrashScreen` in MainActivity). |
| `api/` | Talking to servers and web services: the Subsonic client, multi-server merge, models, external APIs (§8). |
| `data/` | Things kept on the phone: settings, play log, downloads, library order, stores for every feature (§10). |
| `player/` | Playback: the Media3 service, the app's handle on it, media items, caching, radio, scrobbling, EQ, Android Auto (§9). |
| `connect/` | Floe Connect: mDNS discovery, a tiny HTTP receiver and the protocol (§9.9). |
| `ai/` | Vibe mixes through Gemini (§8.6). |
| `ui/theme/` | `ThemeSpec` (theme files), `FloeTheme`, `FloeStyle`, accent handling (§7). |
| `ui/components/` | Reusable Composables: rows, shelves, covers, bars, the mini player, the player sheet, icons, sheets (§12). |
| `ui/screens/` | One file per screen or group of screens (§13). |
| `widget/` | The Glance home-screen widget. |

Biggest files (lines): DetailScreens 2337, RewindScreen 1890, SettingsScreen 1294,
LibraryScreen 1226, SearchScreen 1202, ScrollPlayer 1075, RewindTab 932, Rows 786,
CoverDesigner 768, MainActivity 765, NowPlayingScreen 732, PlaylistTools 695.
Use `grep -n` to find a function; don't read these whole.

---

## 6. App shell

### 6.1 `FloeApp`: the object graph

There's no DI framework. `FloeApp` holds everything, mostly as `by lazy` properties.
Composables reach it through `LocalFloe.current` (provided in MainActivity); non-UI code takes
a `FloeApp` or `Context` and casts `applicationContext`.

| Property | Type | What it is |
| --- | --- | --- |
| `settings` | `data.Settings` | Every preference as a `StateFlow` (§11). |
| `scope` | `CoroutineScope` | `SupervisorJob + Main.immediate`, for work that outlives a screen. |
| `api` | `Subsonic?` (getter) | The current server client, rebuilt when the servers change; see below. |
| `responses` | `ResponseCache` | The home server's kept answers (`filesDir/responses`). |
| `musicCache` | `SimpleCache` | Songs cached as they play (`filesDir/music`), with an LRU or `FreeSpaceEvictor` evictor. |
| `downloads` | `data.Downloads` | Songs kept for good (§9.4). |
| `plays` / `allPlays` | `PlayLog` / `StateFlow<List<Play>?>` | The listen log, and a shared, filtered, genre-filled view of it (§10.2). |
| `library` | `LibraryOrder` | Your Library pins, order and hidden albums. |
| `themes` | `ThemeStore` | Built-in and imported themes. |
| `lyrics`, `translations`, `lyricsIndex` | | Lyrics, their translation and search. |
| `bios` | `Bios` | Artist biographies. |
| `vibes` | `ai.VibeMaker` | Vibe mixes. |
| `covers` | `CoverSaver` | "Save all covers". |
| `albumsSeen`, `wanted`, `books`, `savedBooks`, `podcasts`, `recents`, `folders`, `releaseDates`, `newReleases`, `playlistPrefs`, `globalCounts`, `genreTagger`, `artwork`, `playlistGuests`, `localLikes` | | Per-feature stores (§10.3). |
| `queueStore` | `QueueStore` | The saved queue (`queue.json`). |
| `player` | `PlayerConnection` | The app's controller for the playback service (§9.1). |
| `connectReceiver` | `ConnectReceiver` | Floe Connect receiver. |
| `stars` | `StateFlow<Map<String,Boolean>>` | Likes changed this session, which win over loaded data. Use `starred(id)` in Rows.kt. |
| `likedNow` | `StateFlow<List<Song>>` | Songs liked this session, newest first, so Liked songs updates at once. |
| `inPlaylists` | `StateFlow<Map<songId, Set<playlistId>>?>` | Which of *your* playlists hold each song. Loaded lazily with `loadInPlaylists()`, reloaded after playlist changes. |
| `messages` / `say(text)` | `SharedFlow<String>` | Snackbar messages. Use `app.say("…")` for short user feedback. |

**How `api` is built:**

1. `Subsonic(home, responses)` for the home server.
2. With other servers, `MergedSubsonic(home, ranked…)`, where each server has its own
   `ResponseCache(filesDir/responses-<key>)`.
3. Always wrapped last in `HidingSubsonic(api) { library.hidden.value.keys }`.
4. Cached until the servers or their ranks change. `refreshApi()` forces a rebuild, used when
   the display of answers changes (Floe genres, for example).

**`onCreate` does, in order:**

1. Installs CrashLog and resumes unfinished downloads.
2. Starts the offline watcher, `watchForServer`: it retries `ping()` with backoff while
   `Reach.offline`, and at once when the network comes back.
3. Runs one-off migrations, such as `opus_purged`.
4. Keeps `Server.convertTo` in step with the gapless setting. A change drops cached converted
   songs.
5. Schedules `ReleaseWorker`.
6. Starts or stops the Connect receiver as the setting changes.
7. Loads `AlbumCovers`, `Renames`, `Credits`, `FloeGenres` and `AlbumGenres` from files.
8. Warms the Coil disk cache.
9. Wires `Items.artwork`, `Items.artworkAuthority` and the user agent.

**Coil:** `newImageLoader()` builds one shared loader:

- 20% memory cache.
- 2 GB disk cache in `filesDir/covers`, not cacheDir, so Android doesn't clear it.
- `CoverKeys` keys covers by id, not by URL, because the URL contains the auth token.
- `respectCacheHeaders(false)`.
- A crossfade only for network loads.
- Higher OkHttp concurrency.

### 6.2 `MainActivity`: navigation

Floe doesn't use Navigation-Compose. It has a **hand-rolled string route stack**:

- `stack: SnapshotStateList<String>` (saveable), starting `["home"]`. `stack[0]` is always a
  tab root: `home`, `search`, `library`, or `premium` when that joke tab is on.
- `goTo(route)` pushes. `selectTab(route)` clears the stack to that tab and records it in
  `tabTrail`, so Back goes to the previous tab as on Spotify. `goBack()` pops, then walks
  `tabTrail`, then goes Home.
- Route constants are `ROUTE_*` at the bottom of the class. A parameterised route is
  `prefix + argument`, e.g. `album/<id>`, `rewind/2026-11`,
  `preview/album:<id>`, `artwork/<kind>/<id>`.
- The `when` on the route in the `AnimatedContent` maps each route to its screen. **Order
  matters:** `ROUTE_ALBUMS` (`albums/`) must come before `ROUTE_ALBUM` (`album/`) because of
  `startsWith`, and `books/` before `book/`.
- Each route's state lives in a `rememberSaveableStateHolder`. States are dropped when a route
  leaves the stack, so reopening a page starts at the top. Leaving a tab forgets its state.
- Transitions: a fade between tab roots, and a 1/8-width slide with a fade for deeper pages
  (`depth()`).
- **The player is not a normal screen.** `now` (and `queue` opened from it) is shown in a
  `PlayerSheet` drawn over the screens, while the route underneath keeps rendering.
  - `sheet.onOpen` pushes `now`; `sheet.onClose` pops it.
  - On Encore the sheet opens quickly (`quickOpen`) and doesn't dim what's behind it.
- **Full-screen routes** (`now`, `rewind/…`, `preview/…`, `design/…`) hide the tab bar and
  mini player and ignore the bottom padding.
- Composition locals provided here:
  - `LocalNav`, `LocalHomeTaps` (re-tapping Home resets it to the All chip),
    `LocalSearchTaps`.
  - `LocalPlayerSheet`, `LocalBottomInset` (on the fade nav bar, lists pad their own ends).
  - `LocalSideMenu`, `LocalFloe`, `LocalFloeStyle`, …
- The tab bar comes in two forms:
  - **Fade bar** (`layout.navBar == "fade"`, Encore): Floe's own line icons, with screens
    drawn underneath a gradient.
  - **Material `NavigationBar`**.
  - Both end with the **Create** tab, which opens `CreateMenu` (new playlist, vibe mix).
- Overlays: `CreateMenu`, the player sheet, `NewPlaylistDialog`, `ConnectionPill`
  (offline/online), and (elsewhere in the file) `ChristmasOverlay`, `CanvasPicker`, the
  snackbar and the side-menu drawer (for themes with `avatar: "initial"`).
- Intents: `EXTRA_NOW_PLAYING` opens the player from the notification. Others open What's New
  (release notification) or a podcast (episode notification).

**The `Nav` interface** (`ui/components/Common.kt`) is how screens navigate:
`LocalNav.current.album(id)`, `.artist(id)`, `.playlist(id)`, `.back()`, and so on.
`Nav.album(id)` also redirects audiobook ids to the book page and podcast episode ids to the
show page.

**Adding a screen:**

1. Write the Composable in `ui/screens/`.
2. Add a `ROUTE_X` constant in MainActivity.
3. Add a method to `Nav` in `Common.kt` and implement it in MainActivity's `nav` object.
4. Add a branch to the route `when`, minding the prefix order.
5. If the screen is full-screen, add it to the `full` check and to the padding exception.

---

## 7. Theming

### 7.1 Theme files

Themes are JSON in `assets/themes/`: `floe-classic.json` (the default), `encore.json`,
`nightglow.json` and `wavelength.json`. Users can import their own (kept in
`filesDir/themes`). `ThemeSpec.kt` parses them; the format is in `THEMES.md`. A theme has:

- Dark and/or light colour sets (Material 3 roles plus an optional accent gradient).
- Fonts and corner sizes.
- `dynamicColor` (Material You allowed).
- **`layout`**, a set of string switches that change how parts of the app are drawn:

| Key | Values | Effect |
| --- | --- | --- |
| `headerAlign` | start, center | Bar title position |
| `headerButtons` | plain, circle | Bar buttons in filled circles |
| `settings` | flat, groups | Settings in rounded groups |
| `glow` | none, cover, accent, wave | Background glow (`themeGlow`) |
| `glowStrength`, `glowMotion` | 0–100; still, drift | |
| `miniPlayer` | cover, plain, deep | Mini player colouring ("deep" = Encore) |
| `navBar` | container, background, fade | Tab bar ("fade" = Encore: screens run under it) |
| `cards`, `rows`, `edges` | plain/filled; plain/cards; flat/bevel/gloss | Card frames |
| `accent` | theme, cover | Player buttons in the cover colour |
| `homeHeader` | greeting, chips | Home header (chips = Encore) |
| `avatar` | settings, initial | Initial avatar that opens the side menu |
| `searchField`, `playButton`, `playerButtons` | | Spotify-style variants |
| `listHeader` | cover, find | **"find" marks the Encore layout everywhere** |
| `player` | standard, scroll | `NowPlayingScreen` vs Spotify-like `ScrollPlayer` |
| `likedCover` | accent, wash | |
| `text` | standard, tight | Letter spacing |

### 7.2 Encore

Encore is the Spotify-matching theme, and most current work targets it. The convention for
"am I on Encore?" is:

```kotlin
val encore = LocalFloeStyle.current.layout.listHeader == "find"
```

Many components branch on it: no ripples, Spotify sizes, the circular share card, and so on.
When you change a component for Encore, **keep the other themes' behaviour unchanged** unless
asked.

### 7.3 Runtime

- `FloeTheme(spec, wantDark, dynamicColor, accent)` (`ui/theme/Theme.kt`) builds the
  `MaterialTheme` and provides `LocalFloeStyle` (a `FloeStyle`: layout, title font, …).
- **Accent colour** (Settings): "snow" and "polar" turn a green theme's greens into Floe's ice
  blues (`iced()`, `LocalAccentBlue`, `icedColour()`). Greens drawn outside the colour scheme
  must go through `icedColour` to follow it.
- `TitleFont` and `TitleWeight` are `@Composable` getters. **Read them outside `remember {}`.**
- Colours from covers are in `ui/components/CoverColor.kt` (§12.3).

---

## 8. API layer (`api/`)

### 8.1 `Server` and authentication

`Server(url, user, salt, token, hexPassword?)` is a data class:

- The token is `md5(password + salt)`; the password itself is never stored.
- `hexPassword` is only for servers that refuse tokens (Subsonic error 41, some LDAP setups).
- `authQuery()` adds `u`, `t`/`s` (or `p=enc:`), `v=1.16.1` and `c=Floe`.
- `endpoint(method, params)` builds `<url>/rest/<method>?…&f=json`.
- `streamUrl(id, maxBitRate)`:
  - `format=raw` for the original file.
  - Otherwise `maxBitRate` plus `format=<convertTo>`, which is `mp3` or `opus`.
  - `estimateContentLength=true` only for MP3: with Opus, the estimate made the player think
    songs were a minute long.
- `coverUrl(coverArt, size)`.
- Both route ids from other servers to their own server (see `ServerLinks`).

`Server.convertTo` is a global, set from the gapless setting: `opus` on Android 10 and later
with gapless on, else `mp3`.

### 8.2 `Subsonic`: the client

`open class Subsonic(server, kept: ResponseCache?)`. Every call is
`suspend` and runs on `Dispatchers.IO`, using `HttpURLConnection` (15 s connect, 30 s read).

- `call(method, params)` returns the `subsonic-response` JSONObject, or throws an
  `IOException` or `SubsonicException` whose message is fit to show the user. `friendly()`
  maps Subsonic error codes to plain words.
- Network failures call `Reach.lost()`; any answer calls `Reach.found()`.
  `Reach.offline: StateFlow<Boolean>` drives `ConnectionPill`, greys out songs that aren't
  cached, limits the queue to downloads, and so on.
- Answers to read-only methods in `ResponseCache.KEPT` (getAlbumList2, getAlbum, getArtists,
  getArtist, getArtistInfo2, getGenres, getPlaylists, getPlaylist, getStarred2,
  getSongsByGenre, getTopSongs) are written to the `ResponseCache`. The file names are SHA-1
  hashes of the method and parameters, without the auth token.
- **`withContext(FromPhoneOnly) { api.x() }`** answers only from the cache (or throws
  `NotKept`). `rememberLoader` uses this so screens show at once (§12.1).
- Typed methods:
  - Browsing: `albumList`, `genres`, `songsByGenre`, `topSongs`, `similarSongs`(2),
    `artistInfo`, `similarArtists`, `artists`, `artist`, `album`, `song`.
  - Search and lists: `playlists`, `playlist`, `search`, `starred`, `searchSongs`,
    `randomSongs`.
  - Actions: `setStarred`, `scrobble`, `createShare`.
  - Playlist edits: `createPlaylist`, `replacePlaylist`, `addToPlaylist`,
    `removeFromPlaylist`, `updatePlaylistDetails`, `deletePlaylist`.
- `SubsonicXml` converts XML answers for servers that ignore `f=json`.

### 8.3 Several servers: `MergedSubsonic` and `ServerLinks`

You can add more servers in Settings › Servers (`ServersSettings.kt`, kept in
`Settings.otherServers`, with their order in `serverRanks`).

- **Id tagging.** Ids from server key `sab12` become `sab12::<rawId>` (`ServerLinks.tag`).
  The home server's ids stay raw.
  - `ServerLinks.keyOf(id)`, `raw(id)` and `route(id)` turn a tagged id back into its server.
    `Server.streamUrl` and `coverUrl` use them, so a tagged id streams from the right server
    automatically.
  - Keys are `s` plus 2 to 7 letters or digits (`looksLikeKey`).
  - Artist pictures use `ServerLinks.artistCover(artistId)` (Navidrome's `ar-<id>`, tagged
    correctly).
- **Merging.** Lists are asked of every server in parallel (`each`). Duplicates (the same
  album or song on several servers, matched by normalised names) are shown once, from the
  highest-ranked server.
  - Anything about one item (album, playlist, star, scrobble, playlist edits) goes to its own
    server.
  - Only playlists from servers with `playlists = true` (plus home) are shown.
  - An unreachable server is skipped, unless all of them fail.
- `MergedSubsonic.guests` (`PlaylistGuests`): songs from another server added to a playlist
  are kept on the phone, because a Subsonic playlist can't hold another server's songs.
- `MergedSubsonic.albumsSeen`: which server an album was first seen on, for the "from server
  X" note at an album's foot.
- `LocalLikes`: for servers that can't keep stars (Bandcamp-backed ones, see
  `FloeApp.likesKeptHere`), likes are kept on the phone and override the server.

### 8.4 `HidingSubsonic`

This is the outermost wrapper. It removes hidden albums (`LibraryOrder.hidden`), and their
songs, from every list:

- Home, search, artists, genres, likes, random songs and similar songs.
- Genres that only hidden albums have.

Opening a hidden album directly still works, and playlists are left alone. With Floe genres
on, `albumList(BY_GENRE)` browses by Floe's genres.

> **Rule: a new `Subsonic` method must be overridden in both `MergedSubsonic` (route or fan
> out, and tag ids) and `HidingSubsonic` (delegate to `inner`, filter).** Otherwise the base
> implementation runs against the home server only, through an uncached `call`, and returns
> untagged ids from the wrong place. `call`/`ping` are already delegated.

### 8.5 Models (`api/Models.kt`)

Immutable data classes parsed from Subsonic JSON with `org.json`, each with `from(JSONObject)`:

- `Song`: id, title, artist(Id), album(Id), coverArt, duration (seconds), track, disc, year,
  starred, suffix, bitRate, genre, created, playCount, size, starredAt, **`tagGenre`** (the
  genre from the file's tag, kept even when Floe genres override `genre`), contributors (for
  credits).
- `Album`: …, year, genre, `releaseDate` (a string: `"y"`, `"y-mm"` or `"y-mm-dd"`),
  `releaseTypes`, `compilation`, `tagGenre`.
  - `releaseDateOf()` prefers OpenSubsonic `originalReleaseDate` over `releaseDate`, keeping
    only a date that agrees with the server's `year`. This stops a remaster showing the
    remaster's date.
- `Artist`, `Playlist` (owner, comment, changed, public), `Genre`, plus the result holders
  `ArtistDetail`, `AlbumDetail`, `PlaylistDetail`, `SearchResults`, `Starred`, `ArtistInfo`,
  and `AlbumList` (the getAlbumList2 types: newest, random, frequent, recent, starred,
  alphabetical, by genre, …).

**Local overlays applied to models:**

- `Renames`: names you set in Floe (`renames.json`).
- `SplitAlbums`: one server album split into several by tags.
- `AlbumCovers`: which cover each album uses (`album-covers.txt`).
- `FloeGenres`: genres Floe set for albums, a developer option.
- `Credits`: cached credits (`filesDir/credits`).
- `NameTags`.

### 8.6 External services

Floe calls these directly. **None need the user's own key except Gemini and the scrobblers.**
User agent: `Floe/<version> (Android music player)`.

| Service | File | Used for |
| --- | --- | --- |
| Deezer API | `Artwork.kt`, `DeezerPreview.kt`, `WorldSearch.kt`, `PlayCounts.kt` | Cover and photo search, 30 s previews (developer option), a release's full track list ("world discography"), popularity |
| iTunes Search | `Artwork.kt`, `Podcasts.kt` | Covers; podcast directory and charts |
| MusicBrainz and Cover Art Archive | `MusicBrainz.kt`, `Artwork.kt`, `Credits.kt`, `ReleaseDates` | Release dates, discographies, credits, covers. Honour MusicBrainz's 1 request/second limit. |
| Wikipedia, Wikidata, Wikimedia Commons, TheAudioDB | `Artwork.kt`, `Bios.kt` | Artist photos and biographies |
| LRCLIB (+ lyrics.ovh) | `Lyrics.kt` | Lyrics when the server has none (setting `lyricsOnline`) |
| Last.fm, ListenBrainz | scrobbling, `PlayCounts.kt` | Scrobbles with the user's keys; global play counts |
| Google Gemini (`generativelanguage.googleapis.com`) | `Gemini.kt`, `ai/`, `LyricsTranslation.kt`, `GenreTagger.kt` | Vibe mixes, lyrics translation, Floe genres. Uses the user's key (`settings.geminiKey`); default model `Gemini.DEFAULT_MODEL`, chosen in Settings. |
| Internet Archive / LibriVox | `Audiobooks.kt` | Free audiobooks (ids are marked; `Audiobooks.isSpoken/isBook/bookOf`) |
| Podcast RSS feeds | `Podcasts.kt`, `PodcastStore` | Episodes (ids marked; `Podcasts.isEpisode/showOf`) |
| Bandcamp | `Server` / `likesKeptHere` | A Bandcamp-backed "server" whose likes are kept locally |
| song.link / open.spotify.com | `ShareLinks.kt` | Share links (Settings › Developer › Share method) |

Deezer and other sources are **only for metadata, artwork and short previews**. Floe streams
music only from the user's own servers. Requests to add unlicensed streaming sources (for
example the Monochrome/TIDAL API) were declined; don't add them.

---

## 9. Playback (`player/`)

### 9.1 `PlayerConnection` (the UI side)

`app.player` wraps a Media3 `MediaController` connected to `PlaybackService`. It exposes:

- **`state: StateFlow<PlayerState>`**:
  - queue (`List<Song>`), index, playing, buffering, shuffle, repeat, error.
  - `source: PlaySource?` (kind plus name, e.g. `PlaySource("Album", name)`, for
    "Playing from" and Recents).
  - `order` (shuffle order).
  - `smart` / `smartIds` (Smart Shuffle additions) and `autoplay` (autoplay additions).
  - `current`.
- **Commands:**
  - Starting and queueing: `play(songs, start, shuffle, source, startMs, playWhenReady)`,
    `playNext`, `addToQueue`.
  - Transport: `toggle`, `next`, `previous`, `seekTo`, `skipTo`.
  - Queue edits: `remove`, `move`, `clearUpcoming`, `stopAndClear`.
  - Modes: `setShuffle`, `cycleShuffle` (off → shuffle → Smart Shuffle where allowed),
    `cycleRepeat`.
  - Smart Shuffle: `keepSmart`.
  - Audiobooks: `setBookSpeed`.
  - Sleep timer: `sleepIn`, `sleepAtEndOfSong`, `cancelSleep`.
  - `updateSong` (sync a star into the queue).
  - Position queries: `positionMs`, `durationMs`, `bufferedMs`.
- `play()` notes the source in `app.recents`, resets Smart Shuffle and autoplay, and when
  offline filters the queue to downloaded songs.

**Always pass a `PlaySource`** when starting playback from a page. Recents ("artist" kind
included), "Playing from", Smart Shuffle and autoplay depend on it.

### 9.2 `PlaybackService` (the service side)

A `MediaLibraryService` (so Android Auto can browse) holding one `ExoPlayer`:

- **Data sources:**
  - Streaming goes through `CacheDataSource(musicCache)` with `FLAG_IGNORE_CACHE_ON_ERROR`.
  - A second cache source reads downloads.
  - Cache keys are `<songId>@<bitrate>`, not URLs, so a song is found whatever the token. A
    key ending `@0` means the original file.
- `playableItems()` adds the stream URI to items handed over by the app: `Items.playable`,
  with the bitrate from the Wi-Fi or mobile quality settings, or the download.
- The session player is wrapped in `NumberedPlayer`, so cars show "3 of 12" rather than the
  album's track number.
- **Android Auto:** `AutoLibrary` provides the browse tree (Recent, Albums, Liked, Playlists)
  and search. Covers go through `ArtworkProvider` (`content://<pkg>.artwork/…`), because Auto
  only loads content URIs.
- **Listening:**
  - `ScrobbleTracker` decides when a song counts: 40% of its length or 4 minutes, whichever
    comes first. The README says "half"; the code is right.
  - The service sends "now playing" and the submission to the server (and so to Last.fm or
    ListenBrainz through the server), and writes the listen to `PlayLog` on a single writer
    thread (`logListen`). A row is updated while the song plays and finished when it ends.
  - Listens from a playlist marked "left out of your taste" are flagged.
- **Persistence:** `saveQueue()` writes `QueueStore` every few seconds and on changes.
  `onPlaybackResumption` restores the queue paused, which also serves headphones' play button
  after the app was closed.
- At the end of an album or playlist (repeat off), playback goes back to the first song,
  paused (`backToFirst`), as Spotify does. With autoplay on, `PlayerConnection.autoplay()`
  appends 20 similar songs from `Radio` near the end instead (§9.5).
- `Eq.attach(audioSessionId)` applies the equalizer. The widget is updated on every change.

### 9.3 `Items`: songs as `MediaItem`s

`Items.of(song, server)` → `MediaItem`; `Items.song(item)` → `Song`. Fields that `MediaMetadata`
has no slot for travel in **extras**: `floe.artistId`, `floe.albumId`, `floe.coverArt`,
`floe.duration`, `floe.track`, `floe.year`, `floe.starred`, `floe.genre` and
`floe.tagGenre`.

> **Rule: when you add a field to `Song` that anything after playback needs (the play log,
> stats, the player UI), add it to `Items` in both directions.** Until 1.8.2, genre wasn't
> carried, so every listen was logged without a genre and Rewind had no top genre.

### 9.4 Caching and downloads

- **Play cache:** `app.musicCache`. Its size is `settings.cacheMb`, from 256 MB to 64 GB, or
  `CACHE_ALL` = "as much as fits", which uses `FreeSpaceEvictor` and always leaves
  `CACHE_RESERVE_BYTES` (1 GB) free.
- **Downloads** (`data/Downloads.kt`):
  - Whole lists: `"liked"`, `"playlist:<id>"` or `"album:<id>"`, each remembering its
    songs.
  - A song stays while any downloaded list holds it. New songs joining a downloaded list are
    fetched too.
  - Each song is stored at its download quality under the same `id@bitrate` key the player
    uses, so playback finds it.
  - `bitrateOf(id)` tells whether a song is downloaded.
  - The UI is `ui/components/Download.kt`: `DownloadButton`, `SongDownloading`,
    `DownloadedMark`.
- **Gapless:** with `settings.gapless` (default on) and Android 10+, converted streams are Opus,
  which carries encoder padding so ExoPlayer can trim it. Toggling it drops cached and
  unfinished converted audio so formats don't mix. Original files are gapless anyway.
- One-off migration: 1.7.1's Opus-with-estimated-length cache was purged once
  (`opus_purged` pref).

### 9.5 Radio, autoplay, Smart Shuffle

`player/Radio.kt`: `Radio.Seed` from a song, album, artist, playlist or a handful of songs, and
`Radio.songs(seed, count, exclude)`:

- Sources: the server's `similarSongs2`, the seed artists' `topSongs`, similar artists' top
  songs, and `songsByGenre`, from your own servers only. About a third comes from the seed's
  own artists, no artist plays twice in a row, and nothing heard in the last hour returns.
- Used by "Go to radio" (source kind "Radio", which is always endless), by autoplay
  (`settings.autoplay`, for Album, Playlist and Liked songs sources), and by Smart Shuffle
  (playlists and Liked songs only; additions are marked with a sparkle and can be kept with
  `keepSmart`).
- Autoplay triggers when one song (or, shuffled, none) is left, once per song (`triedFor`),
  never offline, never for audiobooks.

### 9.6 Equalizer, output and sleep

- `Eq`: Android's `Equalizer` on the session id, with settings `eqOn`, `eqLevels` and
  `eqPreset`. The screen is `EqualizerScreen`.
- `OutputDevice` / `rememberOutputDevice()`: phone, headphones, car or speaker, for the
  player's device row. `showOutputSwitcher()` opens Android's output panel.
- The sleep timer lives in `PlayerConnection.sleep`, with `SleepDialog` in
  NowPlayingScreen.

### 9.7 Widget

`widget/NowPlayingWidget.kt` is a Glance widget. `WidgetState` keeps what's shown in the
`widget` prefs, and `ControlAction` drives the player through the app.

### 9.8 Audiobooks and podcasts

Both play through the same player using **marked ids** (see `Audiobooks.isSpoken`,
`Podcasts.isEpisode`):

- `BookProgress` and `PodcastStore` keep your place.
- `playBook` and `playEpisode` start from it.
- Audiobooks play at `settings.bookSpeed`.
- Stars are ignored for these ids (`setStarred` returns early).

### 9.9 Floe Connect (`connect/`)

See `docs/connect.md` for the full protocol:

- `ConnectReceiver` (on while `settings.connectReceive` is on) runs a small HTTP server on
  `ConnectProtocol.DEFAULT_PORT` (47700) and advertises `_floe-connect._tcp` over NSD.
- It accepts `/v1/info`, `/v1/play`, `/v1/control` and `/v1/state`, authenticated with the
  same Subsonic user's token.
- The sender side, `ConnectBrowser`, discovers devices. The UI is
  `ui/components/ConnectSheet.kt` (plus `ConnectButton`), which also lists Bluetooth and
  Android outputs.

---

## 10. Data kept on the phone (`data/`)

### 10.1 Pattern

Each store is a small class taking `Context` or `FloeApp`, backed by its own
`SharedPreferences` file or a JSON/text file in `filesDir`. It exposes `StateFlow`s and loads
eagerly in its constructor, or lazily through `by lazy` in FloeApp. Writes use
`prefs.edit().apply()`, or a temp file plus `renameTo` for files. There's no Room; the one
SQLite database is `plays.db`.

### 10.2 The play log and stats

- `PlayLog` (`plays.db`, table `plays`):
  - Columns: song_id, title, artist, artist_id, album, album_id, cover_art, **genre**,
    duration_s, started_at, listened_ms, counted.
  - The `genre` column stores the song's **tag** genre (`Play.tagGenre`).
  - Kept across sign-out. Backed up and restored by `PlayBackup` (JSON). Cleared from
    Settings.
  - `changes` (a StateFlow counter) and `lastWasUpdate` let readers debounce in-progress
    updates.
- `app.allPlays`, the one shared reader, does the following in order:
  1. Reads the log on IO and re-reads it on changes (debounced 5 s for in-progress updates).
  2. Kicks off `AlbumGenres.fill` for albums missing a genre.
  3. Drops hidden albums.
  4. Fills each play's display genre: Floe genre (when active), else the logged tag genre,
     else `FloeGenres.forUntagged(albumId)`, else `AlbumGenres.of(albumId)` (looked up from
     the server's album, up to 400 per pass).
  5. Shared with `WhileSubscribed(15 s)`.

  Screens use `rememberPlays()` (StatsScreen.kt).
- `data/Stats.kt`:
  - `Stats.of(plays, period)` → `StatsResult`: totals, top songs, artists, albums and genres
    (`Ranked`, **sorted by minutes, then plays**), by hour, weekday and part, streak, new
    artists, first song.
  - `Stats.rewinds()` lists months and years with enough plays.
  - `RewindFacts` and `CollectionStats` add more.

### 10.3 Store index

SharedPreferences files and the stores that use them:

| prefs | Store / user |
| --- | --- |
| `floe` | `Settings` (everything in §11), plus one-off migration flags |
| `player` | PlaybackService and PlayerConnection state (`sourceKind`, `sourceName`, sleep, …) |
| `library` | `LibraryOrder`: pins, custom order, hidden albums |
| `downloads` | `Downloads` |
| `recently_played` | `RecentlyPlayed` (Home's Recents: albums, playlists, Liked, artists) |
| `album-genres` | `AlbumGenres` ("" = known to have none) |
| `release-dates-2` | `ReleaseDates` (full dates found on MusicBrainz for albums the server dates by year only) |
| `local_likes` | `LocalLikes` |
| `playlist_guests` | `PlaylistGuests` |
| `playlist_folders` | `PlaylistFolders` (Your Library folders) |
| `playlist_sort`, `playlist-prefs`, `playlist_albums` | Per-playlist sort, hidden songs and taste exclusion |
| `albums_seen` | `AlbumsSeen` |
| `wanted` | `Wanted` ("Albums you want") |
| `new-releases` | `NewReleases` (What's New) |
| `podcasts`, `books`, `saved-books` | Podcasts, audiobook progress, saved books |
| `bios2`, `covers`, `global_counts`, `previews`, `search`, `photo_moves`, `connect`, `widget` | Biographies, CoverSaver, play counts, preview hints, recent searches, `PhotoMoves`, Connect, widget |

Files in `filesDir`:

| File | Contents |
| --- | --- |
| `plays.db` | Play log |
| `queue.json` | Saved queue |
| `responses/`, `responses-<key>/` | Kept server answers |
| `music/` | Play cache |
| `downloads/` | Downloads |
| `covers/` | Coil disk cache |
| `covers-saved.txt` | CoverSaver log |
| `album-covers.txt` | AlbumCovers |
| `artwork.json` | Picked covers and photos (`ArtworkStore`) |
| `renames.json` | Renames |
| `floe-genres.json` | FloeGenres |
| `credits/` | Credits cache |
| `translations/` | Lyrics translations |
| `canvas/` | Background videos (`song-<id>` / `album-<id>`) |
| `playlist-covers/` | Designed covers |
| `profile.jpg` | Profile picture |
| `themes/` | Imported themes |
| `podcasts/` | Podcast data |
| `last_crash.txt` | Last crash report |

---

## 11. Settings

`data/Settings.kt` holds every preference in the `floe` prefs. Every flag follows the same
pattern; copy it exactly:

```kotlin
private val _gapless = MutableStateFlow(prefs.getBoolean("gapless", true))
/** KDoc: what it does, in the user's terms. */
val gapless: StateFlow<Boolean> = _gapless.asStateFlow()
fun setGapless(on: Boolean) { prefs.edit().putBoolean("gapless", on).apply(); _gapless.value = on }
```

Read a flag in Compose with `app.settings.x.collectAsState()` (or
`collectAsStateWithLifecycle()`); outside Compose use `.value` or collect.

**Main groups:**

- Server and sign-in: `server`, `otherServers`, `serverRanks`.
- Quality and storage: Wi-Fi and mobile bitrate, `cacheMb`, download bitrate.
- Look: theme mode, accent, `christmas`, `canvas`, `homeHighlight`, `libraryGrid`,
  `pinsSection`, `pinsLayout`.
- Home sections: `daylist`, Recents, …
- Library chips: `booksChip`, `podcastsChip`, `hiddenChip`, `libraryShuffle`.
- Playback: `gapless`, `autoplay`, `bookSpeed`, EQ.
- Features and notifications: `audiobooks`, `podcasts`, `releaseAlerts`, `episodeAlerts`,
  `lyricsOnline`, `worldDiscography`.
- Logging and scrobbling.
- Gemini key and model.
- Connect.

**Developer options** appear after tapping the version in Settings › About seven times
(`settings.developer`):

- `shareMethod`, `publicAddress`.
- `floeGenres`: Gemini-assigned album genres.
- `deezerPreviews`.
- `premiumTab`: a joke tab of absurd fake plans; nothing is sold.

**SettingsScreen** (`ui/screens/SettingsScreen.kt`) is a list of `SettingsSection(title,
icon, summary) { content }`. On Encore it shows an index of sections plus `QualityTile`
shortcuts; other themes show headed groups.

**To add a setting:**

1. Add the flag in Settings.kt using the pattern above.
2. Add a row in the right section in SettingsScreen.kt, using `FloeSwitch` for on/off.
3. Read it where it matters.
4. Mention it in the release notes.

---

## 12. UI building blocks (`ui/components/`)

### 12.1 Loading data in a screen: `rememberLoader`

```kotlin
val loader = rememberLoader(albumId) { app.api!!.album(albumId) }
when (val s = loader.state) {
    Load.Loading -> ShelfSkeleton()          // or a placeholder
    is Load.Failed -> Problem(s.message, loader.reload)
    is Load.Ready -> Content(s.value)
}
```

- On the first visit it loads from the phone cache (`FromPhoneOnly`), then from the server
  quietly.
- On returning to a screen it shows the last value at once (`LoaderMemory`, keyed by a
  saveable token), so scroll positions survive.
- `reload()` (pull to refresh) shows `refreshing`.
- Offline with data already shown, errors stay quiet.

Use this, not ad-hoc `LaunchedEffect` loads, for anything from the server.

### 12.2 Common pieces

**From `Common.kt`:**

- `LocalFloe`, `LocalNav`, `Nav`.
- `Pill` (filter chips), `SectionHeader`, `SettingsGroup`.
- Formatting:
  - `formatTime` ("3:25"), `formatLength` ("1 hr 12 min").
  - `releaseText` ("12 September 2008") and `releaseShort` ("Oct 4, 1990", localised).
  - `plural`.
- `rememberFoundDates` / `Album.datedWith`: fill missing full release dates from
  `ReleaseDates`.
- `Cover(coverArt, size)`: the server cover, honouring picked artwork. Ask for
  `COVER_SMALL` or `COVER_LARGE` so the disk cache is shared; `coverSize()` picks.
- `Problem`, `Empty`.
- `Avatar`: initial or profile picture, which opens Settings or the side menu.
- `LocalBottomInset`, `Modifier.fadingEdges`.
- `isSource(kind, name)`: whether this page is what's playing.

**Other files:**

- **`IconButton.kt`:** Floe's `IconButton` replaces Material's everywhere, and
  `Modifier.roundClickable` covers small round tap targets. On Encore both have **no
  ripple** (Spotify shows none). Use these instead of Material's `IconButton` and plain
  `clickable` for icon taps.
- **`Rows.kt`:**
  - Song rows and menus: `SongRow` (the song list row, with playing bars, saved tick,
    download mark, greyed when unplayable offline), `Modifier.songPress` (Encore's press
    flash), `SongSheet` (song menu), `SheetStretch` (Spotify-like stretchy sheets),
    `SheetUnderNavBar`.
  - Saved state: `starred(id)`, `inOwnPlaylist(song)`, `SavedTick`, `AddToPlaylistDialog`.
  - Other rows and cards: `AlbumCard`, `ArtistRow`, `PlaylistRow`, `ActionRow`,
    `PlayingBars`, `RenameDialog`, `CanvasItems`.
  - **"Saved" means starred *or* in one of your own playlists.** The mini player and player
    follow this rule too.
- **`Shelves.kt`:**
  - Shelves and cards: `LazyListScope.shelf(...)` (a titled sideways row with Show all),
    `ShowAllCard`, `CoverCard`, `PlaylistCard`, `ArtistCard`, `QuickTile`, `LibraryRow`.
  - Liked songs covers: `IconCover`, `LikedCover`, `washBrush`.
  - Loading states: `HomeSkeleton`, `ShelfSkeleton`, `Modifier.placeholder` (breathing grey).
  - Buttons: `PlayFab`, `MoreDots`.
  - Theme frames: `Modifier.card`, `rowCard`, `edges`.
  - Sizes: `shelfCardWidth` (144 dp on Encore), `cardTitleStyle` and `cardLineStyle`
    (13 sp on 20 sp lines), `playFabSize`.
- **`Bars.kt`:**
  - `TabHeader` and `BackBar` (`BarHeightSlim`).
  - `LocalBarScrim` / `LocalBarFilled`: bar buttons sit in dark circles over a cover, and
    fade as the bar fills while scrolling.
  - `BarButton`, `SeeAllHeader`.
  - `AlbumGrid`: paged "every album".
- **`Controls.kt`:** `FloeSwitch` (a Spotify-style switch), `PillButton` (32 dp outlined
  pill).
- **`FloeIcons.kt`:** hand-drawn `ImageVector`s, each with its measurements in KDoc:
  ChevronDown, SkipAhead/Back, Headphones, Share, QueueStack, Lyrics, Shuffle,
  SmartShuffle, Timer, Sparkle, Devices, Create, TwoNotes, Home/Search/Library (outline and
  filled). `MenuGlyphs.kt` holds Encore's song-menu icons. `PlusCheck` is the plus that
  morphs into a tick; `FlowingShuffleIcon` is the animated shuffle; `VerifiedBadge`.
- **`PreviewCard.kt`:** the small tilted card that opens the preview feed. Its back card
  rotates around its **bottom-left foot** (`TransformOrigin(0f, 1f)`) as it animates in. Keep
  that pivot.
- **`PlayerSheet.kt`:** the player sheet's drag, settle and tap-open physics (Encore's
  140 ms tap-open was measured from a 120 fps recording). **`MiniPlayer.kt`**:
  - The floating card. It's drawn in the "deep" shade of the cover colour on Encore.
  - Swipe sideways to skip; drag up to open the sheet.
  - `rememberProgress()` gives the position.
- **Sheets:**
  - `SavedInSheet` (where a song is saved), `ConnectSheet`, `CreditsSheet`/`CreditsCard`,
    `SortSheet` (DetailScreens).
  - `NamePlaylistPage` / `nextPlaylistName`, `CreateMenu`.
  - `WorldAlbumSheet`: a release you don't own, with Deezer previews and a Want button.
- **Scrolling:** `FastScroller` (Library), `ListScroller` (long album or playlist).
- **Other:**
  - `CanvasVideo` (a muted looping `TextureView` ExoPlayer) and `CanvasPicker`.
  - `ChristmasOverlay`, `ConnectionPill`.
  - `FaceFocus` (`rememberPhotoFocus`, `photoOffset`, `PhotoMoves`): keeps faces in view in
    artist headers.
  - `ShareCard` (a 1080×1920 share image) and `Share.kt` (`shareSong`, `shareAlbum`).

### 12.3 Colours from covers (`CoverColor.kt`)

- `rememberCoverColor(coverArt, accent?, shared = false)` returns the cover's main colour
  using Palette, or null until it's ready.
  - `shared = true` returns **the same colour the full player uses** (the dominant swatch),
    so the player, mini player and album header agree on one colour per album.
  - Use `shared = true` for anything that should match the player.
- `coverHeaderTop` / `headerTone` set an album header's gradient colour, tuned to Spotify:
  - Near-grey covers (chroma < 0.06) get saturation ≤ 0.1.
  - Otherwise saturation is ×1.2, clamped to 0.35–0.6.
  - Lightness is binary-searched to a luminance of 0.075.
- `Modifier.coverGradient(coverArt, below)`: the header wash. On Encore it extends `below`
  past the header, to the bottom of the action row.
- `coverAccent` / `CoverAccent` (themes with `accent: "cover"`), `coverTint`, `contentOn`
  (black or white text), `themeGlow`.
- The player's stage colour is `stageColour(...)` in ScrollPlayer. The mini player uses
  `deepShade(...)`.

---

## 13. Screens (`ui/screens/`)

| Screen (file) | Route | Notes |
| --- | --- | --- |
| `HomeScreen` | `home` | Encore chip header (`HomeFilter`: All, Albums, Playlists, Podcasts, Audiobooks, Rewind); quick tiles; shelves: Jump back in, Recently added, Your playlists, **Recents** (below Your playlists, before "Albums you want"; the user wants it there), Daylist, Discover, What's New, Most played, …; `RewindBanner`. `shuffleAll`, `playStarred`. Recents' LazyRow scrolls back to 0 when its first key changes. |
| `SearchScreen` | `search` | Genre tiles (`genreColour`), typing page, results with chips, recent searches, audiobook and podcast tiles. |
| `LibraryScreen` (+ `LibraryMenu`, `FolderScreens`) | `library`, `folder/<id>` | Filters (Playlists, Albums, Artists, Podcasts, Audiobooks, Hidden; the chip's close button is "Show everything"), sort Recents/Alphabetical, pins, sort, list/grid, folders, long-press drag reorder, Create sheet. |
| `DetailScreens.kt` | `album/`, `artist/`, `playlist/`, `starred`, `genre/`, `albums/` | `AlbumScreen`, `ArtistScreen`, `PlaylistScreen`, `StarredSongsScreen` (Liked songs: genre pills, filter, sort, select), `GenreScreen`, `AlbumsScreen`, `SortSheet`, `PlaylistSort`. The shared collection header (`CollectionHeader`: cover, gradient, by-row, details, actions, docked play button, pinned bar) is at the top of the file. |
| `PlaylistTools.kt` | (inside playlist/liked) | `LikedTools`, `PlaylistTools`, `AddToThisPlaylistPage`, `EditPlaylistPage`, `SelectionBar`, `NameDetailsSheet`. |
| `ReleasesScreen` | `releases/<artistId>` | Discography by type. |
| `AboutArtistScreen` | `about/<id>` | Bio, details, links. |
| `ArtistPreviewScreen` | `preview/<artistId>`, `preview/album:…`, `preview/playlist:…`, `preview/genre:<cover>|<genre>` | Full-screen vertical feed of clips. |
| `NowPlayingScreen` / `ScrollPlayer` | `now` (sheet) | Standard player vs Encore's scrolling player (lyrics card, artist card, credits, canvas video, translate pill). `playingFrom()`, `outputIcon()`, `SeekBar`, `SleepDialog`, `SpeedButton`. |
| `QueueScreen` | `queue` | Reorder, remove, jump. |
| `SettingsScreen` (+ `ServersSettings`, `ThemePicker`, `StorageManager`, `EqualizerScreen`) | `settings`, `equalizer` | §11. |
| `StatsScreen` | `stats` | `rememberPlays`, `RankedList` (subtitle · minutes · plays), `GenreBars`, `Bars`. |
| `RewindScreen`, `RewindCards`, `RewindTab` | `rewind/<period>`, `topsongs/<key>` | Story pages, share cards (1080×1920), the Home Rewind tab, `TopSongsScreen`. |
| `CollectionScreen` | `collection` | Server collection stats. |
| `VibeScreen` | `vibe` | Gemini vibe mix. |
| `ArtworkScreen` | `artwork/<kind>/<id>` | Pick a cover or photo from the web. |
| `CoverDesigner` | `design/<playlistId>` | Playlist cover editor (layers, gradient, text, stickers). |
| `AudiobookScreens`, `PodcastScreens` | `book/`, `books/`, `podcast/`, `podcasts` | |
| `WhatsNewScreen` | `whats-new` | New releases from followed artists. |
| `PremiumScreen` | `premium` | Joke tab (developer option). |
| `LoginScreen` | (when signed out) | |
| `SideMenu` | drawer | Profile, stats, Rewind, recents, settings. |
| `TranslateViews` | (player) | Lyrics translation pill and sheet. |

---

## 14. Coding conventions

Follow these to keep the code consistent.

- **Comments are plain English, in the user's terms, explaining *why*.** KDoc on every public
  declaration, starting with what it is ("The song that's on, as a card floating over the
  tabs…"). Say "you" for the user. Avoid jargon where a plain word works. `CODEMAP.md` is built
  from these first sentences, so make them count.
- **Record measurements in KDoc** when matching Spotify, with the source and date, e.g.
  "measured from the user's screenshot, 2026-12-16: 24dp inside, 13sp bold on 20sp lines".
  Odd numbers like `(-4.33).dp` or `10.33.dp` come from such measurements. Don't "round them
  off".
- **Fully qualified names inline** (`com.floe.app.api.FloeGenres.of(...)`) are common in
  FloeApp and MainActivity, to avoid long import lists. Either style is fine; match the file.
- **User-facing errors** are full, friendly sentences ("The server isn't answering. Is it
  running, and is the port right?"). Exceptions thrown from `api/` carry messages fit to
  show; screens display `e.message`.
- **Short feedback** goes through `app.say("Added to the queue")`.
- **Threading:**
  - Network and disk work on `Dispatchers.IO` (the api does this itself).
  - Long-lived work on `app.scope`.
  - Composables use `rememberCoroutineScope()` / `LaunchedEffect`.
  - Shared mutable maps are `ConcurrentHashMap` or guarded by a `Mutex`.
- **State:** stores expose `StateFlow`. Composables collect it. Session overrides (stars,
  likedNow, inPlaylists) win over loaded server data.
- **Encore branches** use `val encore = LocalFloeStyle.current.layout.listHeader == "find"`.
  Leave other themes as they were.
- **Ripples:** none on Encore. Use `IconButton` / `roundClickable` /
  `clickable(interactionSource = null, indication = null)` as the surrounding code does.
- **Release notes** (`release-notes/<code>.md`): a few short, user-facing bullets, no code
  names.
- **No new dependencies** without a reason; the APK is lean and R8 is on.

---

## 15. Gotchas (things that have broken before)

1. **Kotlin "Returns are prohibited for functions with an expression body"**: write
   `fun of(id: String?) = id?.let { known[it] }`, not `= run { if (id == null) return null … }`.
2. **`ConcurrentHashMap` `in` / `contains` checks values, not keys**, because Java's legacy
   `contains(value)` wins. Use `containsKey`.
3. **Every `Song` field needed after playback must be in `Items`, both ways** (§9.3).
4. **New `Subsonic` methods need overrides in `MergedSubsonic` and `HidingSubsonic`** (§8.4).
5. **Ids may be tagged `key::raw`.** Never parse ids or build server URLs by hand. Use
   `Server.streamUrl/coverUrl`, `ServerLinks.route/raw/keyOf/artistCover`.
6. **Route prefix order** in MainActivity's `when` (`albums/` before `album/`, `books/`
   before `book/`).
7. **`TitleFont` is a @Composable getter**; reading it inside `remember {}` fails.
8. **Compose BOM 2024.12.01**: no `sheetGesturesEnabled`, no `TextAutoSize`. Verify an API
   exists in this BOM first.
9. **The play log's `genre` column holds the *tag* genre.** The display genre is computed in
   `allPlays`. Don't write Floe genres into the log.
10. **Opus with `estimateContentLength`** misreports duration. It's only set for MP3.
11. **Release dispatch race**: wait a few seconds after pushing main before dispatching.
12. **Cover cache keys** are cover ids (`CoverKeys`), not URLs. A new cover source must go
    through `Cover()` / the shared ImageLoader to be cached properly.
13. **Rotation of `PreviewCard`'s back card** must stay around `TransformOrigin(0f, 1f)`.
14. **Lazy row keys:** a `LazyRow` keeps its first visible item by key, so new items added
    at the front stay off-screen. Scroll to 0 when the first key changes, as Home's Recents
    does.
15. **MusicBrainz** allows 1 request per second with a meaningful User-Agent. Keep calls
    serialised (see `MusicBrainz.kt`, `ReleaseDates`).
16. **Smoke tests** fail on known stale checks (§4.4). Don't treat those as regressions, but
    do look at new failures and crashes in `logcat.txt`.

---

## 16. Recipes

**Add a field from the server to songs or albums:**

1. Parse it in `Models.kt` (`Song.from` / `Album.from`).
2. If it's used after playback, add it to `Items`.
3. If it's shown in merged lists, check that `MergedSubsonic.tag` doesn't need to retag it.
4. Add a unit test in `ApiTest`.

**Add a Subsonic call:**

1. Add an `open suspend fun` to `Subsonic`.
2. Add it to `ResponseCache.KEPT` if it's a read worth showing offline.
3. Override it in `MergedSubsonic`: route it by id, or fan out with `each` and tag the results.
4. Override it in `HidingSubsonic` and filter hidden albums.
5. Add a test in `MultiServerTest`.

**Add a web metadata source:**

1. Put it in `api/` with `ArtworkSources.userAgent`, on `Dispatchers.IO`, with
   `runCatching` around parsing.
2. Cache results in a `data/` store when they're slow or rate-limited.
3. Add a shape check to the workflow's "artwork sources" step if useful.
4. Mention in Settings or README what is sent.

**Add a setting:** see §11. **Add a screen:** see §6.2.

**Add a theme layout switch:**

1. Add the key with a default to `ThemeSpec.Layout`.
2. Parse it in `ThemeSpec`.
3. Document it in `THEMES.md`.
4. Set it in the built-in theme JSONs that need it.
5. Branch on `LocalFloeStyle.current.layout.<key>`.
6. Extend `ThemeSpecTest`.

**Match a Spotify screenshot:**

1. Measure in device pixels and divide by 3 for dp. Sample colours with PIL.
2. Compare with Floe's screenshot of the same screen.
3. Change only what differs.
4. Record the numbers and date in KDoc.
5. Keep the change behind the Encore check if it's layout-specific.

---

## 17. Stale docs and open questions

- README says a scrobble counts at half the song. The code (`ScrobbleTracker`) uses 40% or
  4 minutes. It also says "Below Original, the server converts to MP3"; with gapless on
  Android 10+ it converts to Opus.
- The smoke test has known stale checks (§4.4). Waiting on the user: fix them or not.
- `Yuri054/Floe`'s `android/` copy is stale (1.6.16). Waiting on the user: archive it or not.
- Waiting on the user: whether to add buy links to "Albums you want" (`Wanted`,
  `WorldAlbumSheet`).

Keep this file current. When you change architecture, add a store, a route or a convention,
update the matching section here, regenerate `CODEMAP.md`, and add a line to `HANDOFF.md`.
