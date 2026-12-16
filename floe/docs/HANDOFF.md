# Floe: handoff for a new chat

Last updated 2026-12-16. Read this first, then `docs/todo.md`, `docs/ideas.md` and
`docs/notes/spotify-measurements.md`.

## Where things stand

- Released: **Floe 1.6.16** (versionCode 69), tag `floe-v1.6.16`. Launch tests on API 28, 34
  and 36 passed. Gildroid Manager is at **1.3.1** (versionCode 6), tag `v1.3.1`.
- **On the branch `ccr-f33b3890-6b7omu`, not released yet** (each compiled in CI):
  - Home chips: choosing one scrolls the row so the chip before it starts the row; the page
    fades out (150ms) and the next fades in (250ms, after 150ms) (`HomeScreen.kt`).
  - Lyrics: the server and LRCLIB are asked at once; LRCLIB's exact match and all searches and
    lyrics.ovh's tries go out in parallel; answers (and "none") are kept on disk in
    `cacheDir/lyrics` ("none" for a week); the next song's lyrics are prefetched
    (`data/LyricsRepo.kt`, `api/Lyrics.kt`). Timeouts 6s connect / 8s read.
  - Lyrics card in the Spotify-style player only shows once lyrics are found; it stays
    (loading) between two songs while the next is looked up (`ScrollPlayer.kt`).
  - Player "About the artist" card laid out as Spotify's (see the measurements file);
    the artist, picture and bio change over together.
  - Bios from more places (`data/Bios.kt`): server, then Last.fm (if the user set a key),
    Wikipedia's opening paragraph (tries "Name (band)", "(musician)" and so on, then the bare
    name, accepting only music pages), then the artist's Bandcamp bio. Kept in prefs "bios"
    (a month; "none" three days). Used by the player card, the artist page's About card and
    the About page (which credits the source).
  - Cards ease open, shut and resize (380ms, FastOutSlowIn).
  - Rewind tab redrawn after Spotify's Wrapped tab (soft ripples, grain, turning rim, tile
    art with colour lapping in from the edges, Top Songs cover's year sized to fit); Home's
    chips fade out under the picture and run to the screen edge (`RewindTab.kt`,
    `HomeScreen.kt`, `Modifier.fadingEdges` in `Common.kt`, `FloeIcons.TwoNotes`).
    Blur (`BlurEffect`) only shows on Android 12+; older phones get the layered strokes.
  - Home shelves re-measured against Spotify: 144dp covers, 19.5sp headings, 13sp card text,
    Spotify's spacing between shelves, "Album" label in Jump back in, 32dp chips
    (`Shelves.kt` `shelf`, `shelfCardWidth`, `cardTitleStyle`/`cardLineStyle`; `Common.kt`).
  - Release these with the next "Build and release" (would be 1.6.17, versionCode 70).

## How the user works

- They send screenshots or screen recordings of Spotify and ask Floe to match them:
  colours, spacing, sizes, animations, text. Measure from the images rather than guessing.
  Screenshots are 1080x2340 at density 3.0 (3 px per dp). Displayed images may be scaled
  (923 wide: multiply displayed coordinates by 1.17 for device px). Videos are 120fps; pull
  frames with ffmpeg (`fps=2` or `fps=4`, a contact sheet with PIL) and sample pixels with PIL.
- No Spotify or Google logos or fonts: draw original look-alikes, and use Floe's own mark
  (`R.drawable.ic_floe_mark`).
- They usually say **"Build and release"**. "Skip tests" means cancel the launch tests after
  the release is published. Plain "Build and release" means let the tests run and report them
  (the workflow publishes before testing).
- Don't build or release unless asked. Push all work with `[skip ci]`: the user finds a CI
  compile-check after every change too slow (2026-12-16). Do one compile-check of the branch
  just before a release (there is no Android SDK in the cloud container, so CI is the only
  compiler), fix what breaks, then release. After a compile-check, cancel its leftover runs.
- Small fixes get patch versions. No PRs unless asked. Never force-push. Never delete
  releases without explicit approval.
- Keep one waiting loop at a time; the user noticed when many background polls ran.

## Git

- Monorepo `Yuri054/Gildroid-Manager`, cloned at `/home/user/Gildroid-Manager`; Floe is in
  `floe/`. Develop on the session's branch; `main` only for releases.
- Commit as `git -c user.name="Claude" -c user.email="noreply@anthropic.com"`. End messages
  with the attribution lines the session's system reminder gives. No model IDs in commits.
- Don't put the user's email or personal details in repo files or outside requests.
- Repository settings (description, topics, default branch) can't be changed through the
  session's proxy (403). Still waiting on the user, by hand: default branch to `main`;
  description "The Gildroid family of Android apps (Floe, Gildroid Home, Lingwah, Mule,
  Ordelees, Scribidib) and Gildroid Manager, which installs and updates them from GitHub
  releases. Kotlin, Jetpack Compose, Material 3."; topics android, kotlin, jetpack-compose,
  material3, material-you, navidrome, subsonic-client, launcher, app-updater.

## Floe release, step by step

```
R=Yuri054/Gildroid-Manager
# 1. bump floe/app/build.gradle.kts versionCode / versionName
# 2. write floe/release-notes/<versionCode>.md (short bullets, user-facing)
# 3. commit "Floe x.y.z [skip ci]" (the HEAD pushed to main must carry [skip ci])
git push origin HEAD:<branch>
git fetch origin main && git merge-base --is-ancestor origin/main HEAD && git push origin HEAD:main
gh api -X POST repos/$R/actions/workflows/floe.yml/dispatches -f ref=main
# 4. poll the release tag floe-v<ver> for the apk asset id (check it matches ^[0-9]+$)
gh api repos/$R/releases/tags/floe-v<ver> --jq '.assets[] | select(.name|endswith(".apk")) | .id'
# 5. download (gh release download fails here) and check the signature and version
gh api -H "Accept: application/octet-stream" repos/$R/releases/assets/$ID > x.apk
python3 -I floe/docs/tools/apkcert.py x.apk
#   expect: v2 26:DB:C4:DC:AC:6D:CE:CA:BC:B4:F4:76:68:29:1B:F9:04:30:58:F9:BE:EB:EF:F8:F7:70:B1:62:BD:5F:7C:99
unzip -p x.apk AndroidManifest.xml | strings -n 3 -e l | grep -E "^1\.6"
# 6. "skip tests": gh api -X POST repos/$R/actions/runs/$RUN/cancel
#    otherwise wait for jobs launch-test (28), (34), (36) and report them
```

- Manager releases: bump `app/build.gradle.kts`, add `release-notes/<code>.md`, dispatch
  `build.yml`; tag `v<ver>`. Same signing certificate.
- Never print signing secrets.
- Branch compile-check: find the run with name "Floe" and the pushed head_sha under
  `actions/runs?branch=<branch>`, wait for its "build" job; on failure
  `gh api repos/$R/actions/jobs/$J/logs | grep -E "^.{29}e: |error:"`. Branch pushes also
  start the manager's "Build" workflow; cancel both runs once the Floe build is green.
- The API 28 launch test is sometimes flaky: `gh api -X POST repos/$R/actions/runs/$RUN/rerun-failed-jobs`.
- The floe workflow's concurrency group cancels in-progress runs on a new push to the same
  ref; dispatches queue.

## Codebase pointers (floe/app/src/main/java/com/floe/app)

- Stack: Kotlin, Compose BOM 2024.12.01 (material3 has no `sheetGesturesEnabled` or
  TextAutoSize), Coil 2, Media3 1.5.1, androidx.palette, lifecycle 2.8.7. minSdk 26.
- `MainActivity.kt`: routes (`ROUTE_*`), the `Nav` implementation, the tab bar (fade bar,
  Premium tab, Create), overlays (`ChristmasOverlay`, `CanvasPicker`).
- `ui/components/Common.kt`: `Nav` interface (add a route there and in MainActivity), `Pill`,
  `Avatar`, `plural`, `shelfTitleStyle`. `LocalFloeStyle.current.layout.listHeader == "find"`
  means the Spotify-style ("Encore") layout; `chipsHeader` is Home's chip row.
- Home: `ui/screens/HomeScreen.kt`; Rewind tab and Your Top Songs page:
  `ui/screens/RewindTab.kt` (route `topsongs/<year>[/discoveries|timeline|deep]`); Rewind
  story: `RewindScreen.kt`, `RewindCards.kt`; stats: `data/Stats.kt`, `StatsScreen.kt`
  (`rememberPlays`, `rememberWorked`).
- Spotify-style player: `ui/screens/ScrollPlayer.kt` (stage colours, lyrics card, artist
  card, background video). Other player: `NowPlayingScreen.kt`.
- Background videos: `data/Canvases.kt` (files in `filesDir/canvas`, keys `song-<id>` /
  `album-<id>`), `ui/components/CanvasVideo.kt` (muted looping ExoPlayer on a TextureView,
  cropped to fill), menu items in `ui/components/Rows.kt` (`CanvasItems`) and the album menu
  in `DetailScreens.kt`; setting `canvas` ("Background videos", Look).
- Settings flags live in `data/Settings.kt` (pattern: private MutableStateFlow from prefs,
  public StateFlow, setter). Look section in `SettingsScreen.kt`.
- Colours from covers: `ui/components/CoverColor.kt` (`headerRgb`, `coverHeaderTop`).
- Controls: `ui/components/Controls.kt` (`FloeSwitch`, `PillButton`); icons:
  `ui/components/FloeIcons.kt`; ticks: `PlusCheck.kt`.
- Hidden albums are filtered in `api/HidingSubsonic.kt` (genres too).
- `TitleFont` is a @Composable getter: read it outside `remember {}`.
