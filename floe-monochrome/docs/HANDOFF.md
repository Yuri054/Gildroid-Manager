# Floe: handoff for a new chat

Last updated 2026-12-16. Read this first, then `docs/todo.md`, `docs/ideas.md` and
`docs/notes/spotify-measurements.md`.

## Where things stand

- **Floe Monochrome 1.13.0 (versionCode 90), tag `floe-monochrome-v1.13.0`** (2026-12-28): the entry below. All six emulator runs passed, Android 9
  only after its fix.
- **In 1.13.0: play counts from Spotify, through kworb.net** (2026-12-28, both apps). ListenBrainz
  stopped giving anonymous apps songs' plays and name look-ups, so most artists had none. `api/Kworb.kt` finds an artist's
  Spotify id in Kworb's lists (kept a week in `cacheDir/kworb-artists.txt`), else through MusicBrainz's links, and only
  takes a page with your songs on it (two, or their only one). `GlobalCountsStore` then tries Last.fm (with a key),
  ListenBrainz (songs only with the user's token, a new setting) and, for the order of Popular alone, Deezer
  (`GlobalCounts.order`). An hour, not three days, is how long an answer is kept when a better source failed. Kworb is one
  person's site with no API: if its pages change, `KworbTest` shows the rows it expects.
  Its pages are read without regexes: with them, the first emulator run lost the app on Android 9 (no Java crash) when an
  artist page opened; each match there copies the whole page outside the heap.
- **Floe Monochrome 1.12.0 (versionCode 89), tag `floe-monochrome-v1.12.0`** (2026-12-24): the two entries below. All six emulator runs passed, and
  for the first time they opened Rewind (from Your stats) and went through its pages. The storage page isn't opened by them.
- **In 1.12.0: Popular comes in faster on artist pages** (2026-12-23, both apps). It used to wait, one after
  another, for the server's artist info (looked up on the internet), your likes, a 500-song search and the play counts, and the
  "from the phone" pass went online too and overwrote the kept counts, so they were never used. Now `data/ArtistPopular.kt`
  (`app.artistPopular`) shows last time's list at once (`PopularStore`, files in `filesDir/responses-popular`, cleared with the
  server's answers) and `PopularSongs.find` settles from the search and the counts, without the server's own list when ten songs are known;
  the first visit shows whichever list comes first. The list changes at most once after that. `GlobalCountsStore` matches kept counts by the songs asked about,
  in any order. Monochrome's copy fetches its songs beside the server's, keeps them a day, asks for Fans also like only
  after them (it can hit the rate limit), and its releases join the page later instead of holding it up.
- **In 1.12.0: what's taking up space** (2026-12-23, both apps). Tapping the
  bar or its list in Settings > Storage opens `StorageDetailsScreen` (`ui/screens/StorageDetails.kt`, `nav.storageDetails()`):
  downloads, each part of the cache, Floe's own files, then the kept songs by song, album or artist. `data/SpaceUse.kt`
  measures it; cached songs are named from the downloads' details and the listening history, the rest are "Other songs".
  Monochrome's copy also has a line for its `monochrome` folder.
- **Floe Monochrome 1.11.0 (versionCode 88), tag `floe-monochrome-v1.11.0`** (2026-12-23): the three entries below. Published at the user's word before the
  emulator tests had finished; those tests now walk through Rewind (`.github/scripts/floe-smoke-test.sh`).
- **In 1.11.0: Rewind is one journey** (2026-12-23, both apps). The story's pages no longer have a background each: `River`
  (`ui/screens/RewindRiver.kt`, no Compose) works out one river of light from the place down all the pages, so neighbours meet
  exactly; a page's `water` picks its colours (`River.WATERS`, text in `LOOKS`), melting into the next page's round the edge. Movement
  is zero at the pages' edges, which is why pages drawn at different moments still meet: keep it so. The last page runs into
  `Slick`. The scrims for the buttons are fixed on the screen, not on the pages. The saved cards use it too (`Pen.river`).
  Music: two songs at most (`soundtrack`), one until "song-top", then the top song to the end; Deezer's clips are no longer used here.
- **In 1.11.0: Rewind year card matched to Spotify's** (2026-12-23, both apps). The saved card's old
  ring is gone: it and the story's last page draw the same graphic, `Slick`, and use the same measured
  layout, `YearCard`, both in the new `ui/screens/RewindPen.kt` (the cards' drawing, split from `RewindCards.kt`,
  with no Compose in it, so it can be rendered on a computer with Robolectric's native graphics).
- **In 1.11.0: more lyrics found** (2026-12-23, both apps). LRCLIB answers more than 8 s off the song's length
  used to be dropped; now their words are used, untimed (`LyricsSources.otherVersion`). A lookup that
  failed is tried twice, and isn't kept as "none" for a week, only 5 minutes; blank lyrics on the server no longer hide LRCLIB's. `LyricsRepo.WAY` makes songs already kept as "none" be asked again.
- **Floe Monochrome 1.10.0 (versionCode 87), tag `floe-monochrome-v1.10.0`** (2026-12-22): plan 3 (`floe/docs/plan3.md`, both apps). Where it is:
  - `player/Mixer.kt`: the player's volume, for levelling (`Loudness`, `Song.replayGain`), crossfade
    (a hidden second player sounds the last song's tail) and talking over (`FloeApp.talkOver`).
  - `data/HandOver.kt`: the server's play queue, signed "Floe on <phone> #1a2b";
    `ui/components/HandOverCard.kt` over the mini player.
  - `data/Sync.kt`, `data/SyncDoc.kt` (**the same in both apps, as FloeBackup is**): two bookmarks
    whose comments start `floe-sync:1:` and `floe-history:1:`. Anything new kept only on the phone
    should be added to its `snapshot` and `apply`, as well as to `FloeBackup`.
  - `data/AutoDownloads.kt`: runs when Floe opens and in `ReleaseWorker`; it only ever adds to
    lists. Podcasts' downloads are lists called `show:<id>`.
  - `api/Stations.kt` (ids `radio:`; `Audiobooks.isSpoken` counts them, which keeps them out of stats,
    scrobbles, likes and lyrics), `ui/screens/StationsScreen.kt`. They go round the music cache.
  - `api/Chapters.kt`, `ui/components/Chapters.kt`; the Podcasts pill is in SearchScreen.
  - `player/Dj.kt`: sets by kind (`KINDS`), lines from Gemini or its own, the phone's text-to-speech.
  - The emulator checks cover hand-over, sync and stations against the real Navidrome.
- **Floe Monochrome 1.9.3 (versionCode 85), tag `floe-monochrome-v1.9.3`** (2026-12-20): one listening history (below); compiled and unit-tested.
- **In 1.9.3:** MainActivity opens what Floe hands over (extra `com.floe.app.OPEN_ITEM`: an
  album or artist page, or a song played as a radio).
- **In both apps (Floe 1.9.1, Floe Monochrome 1.9.3): one listening history.** `data/SharedPlays.kt`
  (identical in both apps) has `SharedPlaysProvider` (authority `<package>.sharedplays`, in the
  `:share` process, same signature check as the caches) serving `state` (cleared/restored stamps)
  and `plays?since=`; `SharedPlays.sync` brings the other app's listens into `PlayLog` at start
  and every five minutes (FloeApp, only while Keep listening stats is on), matching by song and
  start time (`PlayLog.merge`, which also brings a listen still going on up to date), looking
  back six hours each time and in full after the other restores a backup. Clearing the history
  in one clears it in the other (`PlayLog.clearBefore`, stamps in files `plays-cleared-at` and
  `plays-restored-at`, so the sharing process reads them fresh).
- **Floe Monochrome 1.9.2** (versionCode 84), tag `floe-monochrome-v1.9.2` (2026-12-19): Monochrome discovery and the Spotify-style taste work below (both "Not released yet" entries for 1.9.2 went out in it; compiled and unit-tested).
- **Floe Monochrome 1.9.1** (versionCode 83), tag `floe-monochrome-v1.9.1` (2026-12-18): server artists filled in from Monochrome (below), and the launch test scrolls further for Settings sections.
- **In 1.9.2: how Spotify does it.** Plays now record who chose
  the song (`Play.context`: "yours", "radio", "autoplay"; plays.db version 2 adds the column;
  `PlaybackService.contextOf`, from the player's autoplay and Smart Shuffle ids and the queue's
  source kind), and `Taste` counts an early skip only when Floe chose the song. `Taste` keeps a
  short term (last 28 days, `recentSongs/Artists/Genres`, `lately`) apart from the long term
  (`songs`, `allTime`); Home's mixes are lately's and an All-time Mix, the album and artist
  shelves come from the long term, new releases from lately's genre. `data/NotInterested.kt`
  (songs, albums by title and id, artists; prefs "not-interested") is checked by `Radio.songs`,
  `ForYou`, Explore and `Taste.skips`; menus: song sheet, album sheet, artist page, and a clear
  row in Settings › Monochrome. Explore/exploit: `ForYou.explorePicks` picks best-known songs of
  artists two steps from yours, kept in prefs "monochrome-discover" key "explored", sprinkled
  into mixes and (through `Radio.explorer`) radio, autoplay and Smart Shuffle;
  `Taste.exploreRate` (5% to 25%, 15% to start) rises as they're listened to and falls as
  they're skipped early or marked Not interested. Autoplay now also goes on after a Monochrome
  song (it stopped there before). Playlists left out of the taste profile were already kept out
  of the play log; their songs no longer count as liked either.
- **In 1.9.2: Monochrome discovery.** With Monochrome on, music you
  haven't played comes from Monochrome: `api/MonochromeDiscover.kt` (radio, albums like some
  songs, artists like yours, genres and Explore). With the API it asks `/v2/discover/*`; the
  website way has none, so it does what monochrome.st does: Deezer's artist radio, related
  artists, charts and editors' picks, each song or album found on Monochrome by searching
  (matches kept a month in prefs "monochrome-photos"). `data/Taste.kt` works out what you like
  from the play log, liked songs, playlists, followed artists and their genres. The user often
  skips songs they like at about 40%, so a play counts in proportion to how much was heard,
  against the user's own median (full credit at 0.6 x median, between 10% and 40%); songs played
  on 3+ days get extra; only skips under 15 seconds count against, and an artist is left out only
  after 5+ such skips, nearly all their plays, with no like, playlist song or follow (`TasteTest`). `Radio.songs` now mixes Monochrome in (a third,
  two thirds for a Monochrome seed, all when the server has nothing), so song/album/artist/
  playlist radio, autoplay, smart shuffle and the daylist get it; radio is now offered for
  Monochrome songs, albums and artists. Home adds "Made for you" mixes (`data/ForYou.kt`:
  your mix plus one per top genre), "New on Monochrome in <genre>", "Albums for you" and
  "Artists you might like" (kept 12 hours, pull down to refresh). Search's browse page adds
  "Explore Monochrome" genre tiles opening `ExploreScreen` (route `explore/`).
- **In 1.9.1: server artists filled in from Monochrome.** With Monochrome
  on, a server artist's page and Releases add Monochrome's releases of the artist with the same
  name (`DetailScreens.withMonochromeReleases`, via `Monochrome.findArtist`, kept a week in prefs
  "monochrome-photos"), or show them in place of the server's when Monochrome ranks higher in
  Servers; Popular pools the server's top songs with Monochrome's (`withMonochromeExtras`,
  ranked by plays), and Fans also like falls back to Monochrome's. Skipped in the phone-only
  pass so the page opens at once. Not compiled yet.
- **Floe Monochrome 1.9.0** (versionCode 82), tag `floe-monochrome-v1.9.0` (2026-12-18): everything listed below as "Not released yet" went out in it.
- **Not released yet (2026-12-18), in both apps: Library offline.** A Downloaded filter in
  Your Library (`LibraryScreen.DownloadedMusic`, shown once anything is downloaded) lists the
  downloaded lists and every downloaded song from the phone alone. `Downloads` now keeps each
  downloaded song's details (`filesDir/downloaded-songs.json`, `Downloads.info`) and list names
  and covers (prefs "downloads" key "names"; `DownloadButton` passes them); songs downloaded
  before this are looked up once (`Downloads.fillIn`: kept server answers first, then the
  server). Your Library's playlists and likes are also kept by Floe (`LibrarySnapshot`,
  `filesDir/library.json`) and stand in when neither the server nor its kept answers give
  them. `importedAlbums` no longer records "not an album" when its search couldn't be asked
  (offline, or the phone-only pass), which used to stick. The exact cause of the blank Library
  offline wasn't reproduced (no device here). Not compiled yet.
- **Not released yet (2026-12-18): Monochrome in Settings > Servers, and Settings reorganized.**
  `Settings.serverRanks` now always holds `MONOCHROME_RANK` ("monochrome", last by default; the
  Servers list shows it while Monochrome is on; `FloeApp.api` drops it when building
  `MergedSubsonic`). `Settings.aboveMonochrome(key)`/`rankOf(key)` decide: Search shows a song,
  album or artist that's on both from whichever ranks higher (`SearchScreen`, using
  `Monochrome.ServerLibrary(keep = …)`), and a Monochrome song a higher-ranked server has plays
  from that server (`PlaybackService.serverCopy`: one title search, 4s at most, matched on title,
  artist and length by `ServerLibrary.copiesOf`; downloaded Monochrome songs stay on the phone).
  Server songs never switch to Monochrome when it ranks higher (that would stream what you
  already have). Settings: new sections Monochrome (switch, access, session server, cache,
  credit; out of Developer options and Storage), Sharing (Share as, public address) and Genres
  (Floe genres); Deezer previews moved to Beyond your server. Developer options keeps only the
  Premium tab. Floe's Settings got the same reorganization (without the Monochrome section). Not compiled yet.
- **Not released yet (2026-12-18): Monochrome's official API as a second way in.** Settings >
  Developer options > Monochrome access: "website" (as before: `tracks.monochrome.st` catalog,
  Turnstile session through `MonochromeSession`/`MonochromeCheckActivity`) or "api"
  (`Settings.monochromeAccess`, prefs keys `monochrome_access`, `monochrome_session_url`,
  `monochrome_session_token`; set into `Monochrome.useApi`/`apiServer` from `FloeApp`). Monochrome's
  usage policy forbids putting an API key in an app, so the key lives on the user's own
  session server (`floe-monochrome/session-server/monochrome_session_server.py`, stdlib Python),
  which Floe POSTs to with `Authorization: Bearer <password>` and gets `{session, expires}` back
  (`api/MonochromeKeySession.kt`; renewed 30 min early or on 401). In API mode: catalog from
  `conductor.monochrome.st/catalog/...` (`Monochrome.apiGet`), artist bio, singles and
  compilations, and similar artists from `/v2/discover/artist/{id}/similar` (Deezer as a fallback).
  Playback hands the player the unresolved `/v2/play/{id}?q=` address, and
  `player/MonochromeApiSource.kt` asks for the link when the song opens (links are short-lived;
  kept per track and quality for seeks). It reports each outcome to `/v2/report/{rid}`, and on
  failure asks again with `failed=rid` (410 gets a fresh link), three tries in all. Downloads use
  the same source. A 429 waits for Retry-After (at most 30s, twice). A 404 at one quality steps
  down. Settings credits Monochrome with a link to monochrome.st. Not compiled yet.
- **Not released yet (2026-12-18): Monochrome artist pages made like server ones.** Popular
  (`DetailScreens.monochromePopular`) pools Monochrome's top songs with a search for the artist
  (`Monochrome.artistSongs`), keeps one version of each song (their own album's, not a
  compilation's or a remaster, else the earliest), searches for the album version of top songs
  found only on compilations, fills in album names, and ranks by online play counts, which
  also gives "N listeners". The header photo is Deezer's photo of the artist with exactly that
  name (`Monochrome.photoFor`, prefs "monochrome-photos"), as TIDAL's picture is often a logo;
  a photo the user picked stays. Fans also like: Deezer's related artists
  (`ArtworkSources.deezerRelated`) found on Monochrome by exact name (`Monochrome.similar`, kept
  a week in prefs "monochrome-photos"), swapped for the server's artist of that name when there
  is one (`DetailScreens.monochromeSimilar`). The About card and About page show for Monochrome
  artists too (`monochromeInfo`: bio found by name, Last.fm link; "on Monochrome"). Not
  compiled yet.
- **Not released yet (2026-12-18), in both Floe and Floe Monochrome:** Settings > Backup.
  "Back up everything" writes one zip (`data/FloeBackup.kt`: every settings file, listening
  history, and the files folder minus caches); "Restore a backup" reads one from either app,
  keeps this install's Connect id, downloaded-songs list and Monochrome switches, adds listens,
  and restarts. Shared cache (`data/SharedCache.kt`): each app reads the other's covers, server
  answers (only when both are signed in to the same server as the same user), lyrics and credits
  through `SharedCacheProvider` (process `:share`, answers only the other package with the same
  signature) before going to the network. Downloads too: before fetching a song,
  `Downloads.fetch` asks the other app's `SharedDownloadsProvider` (main process, as it owns
  the Media3 cache) and copies its download, at the quality it was kept at. Keep `FloeBackup.kt`, `SharedCache.kt` and `SharedDownloads.kt` identical in
  `floe/` and `floe-monochrome/`. Not compiled yet.
- Released: **Floe 1.8.3** (versionCode 81), tag `floe-v1.8.3` (2026-12-18): an album's date is its original release's (`api/Models.kt releaseDateOf`: OpenSubsonic `originalReleaseDate` first, and only a date in the server's `year`, else the day is looked up by `ReleaseDates`). 1.8.2's launch tests failed on the same five out-of-date smoke checks as 1.8.0. Before: **1.8.2** (versionCode 80), tag `floe-v1.8.2` (2026-12-17): listens keep their genre (`player/Items.kt` used to drop it, so every listen was logged without one; `data/AlbumGenres.kt` looks up the albums of old genre-less listens once and `FloeApp.allPlays` falls back to them), stats and Rewind rank by minutes, one colour per album (`rememberCoverColor(shared = true)` is the player's dominant colour; header tone in `CoverColor.headerTone`, a luminance of 0.075 at saturation 0.35–0.6; Encore header gradient even, reaching 40dp past the header over the actions row), album header spacing and preview card measured against Spotify, Recents scrolls back to the start and includes artists, the mini player and player tick a song saved in a playlist (`inOwnPlaylist`). 1.8.1's launch tests failed only on Save all covers, the collection count and Unhide. Before: **1.8.1** (versionCode 79), tag `floe-v1.8.1`: no ripple circles on Encore (`ui/components/IconButton.kt` wraps Material's IconButton and adds `Modifier.roundClickable`; use them, not material3's), the mini player opens the player in 140ms with no dimming (`PlayerSheet.quickOpen`), tab bar icons, tap dip and labels measured against Spotify, Search's top bar returns on any scroll up, Search tiles and Discover spacing, Discover picks an artist then an album, Home spacing and text sizes. 1.8.0's launch tests ran for the first time in a while and failed on out-of-date checks in `.github/scripts/floe-smoke-test.sh` (vibe mix section, Save all covers, collection count, Unhide, Show everything). Before: **1.8.0** (versionCode 78), tag `floe-v1.8.0`: credits, playlist folders, lyrics translation, podcasts, Deezer previews (developer option), Recents on Home, full release dates for year-only albums, and the Spotify-matched icons, song menu, bottom fade, Search spacing, saved check and Liked cover (2026-12-17). Before: 1.7.2 (versionCode 77). Before: 1.7.1 (versionCode 76); launch tests could not run (Docker Hub refused the Navidrome image again). Before: 1.7.0 (versionCode 75). Its launch tests could not run: Docker Hub refused `docker pull deluan/navidrome` ("authentication required") on 2026-12-16, twice. Before: 1.6.21, 1.6.20, 1.6.19 (launch tests skipped). Before: 1.6.18, 1.6.17 (launch tests skipped), 1.6.16. Launch tests on API 28, 34
  and 36 passed. Gildroid Manager is at **1.3.1** (versionCode 6), tag `v1.3.1`.
- **In 1.8.0 (see `docs/plan2.md`):**
  - **Credits** (`api/Credits.kt`, `ui/components/CreditsViews.kt`): the scroll player's Credits
    card and sheet, and "View credits" in the song menu. From MusicBrainz (release search, up to 3
    release lookups with recording-level relations, then a recording search) merged with
    OpenSubsonic `contributors`; kept in `filesDir/credits`, "nothing found" for 7 days.
  - **Playlist folders** (`data/PlaylistFolders.kt`, `ui/screens/FolderScreens.kt`), kept on the
    phone in prefs "playlist_folders". Library's "+" opens Playlist / Folder; folders nest; deleting
    one moves its contents up. Dragging is off inside folders.
  - **Lyrics translation** (`data/LyricsTranslation.kt`, `ui/screens/TranslateViews.kt`): the
    Translate pill in full lyrics, shown when the song's language (TextClassifier, Android 10+)
    isn't the target; Gemini translates line for line (needs the Gemini key); cached in
    `filesDir/translations`. Not on the scroll player's lyrics card.
  - **Podcasts** (`api/Podcasts.kt`, `data/PodcastStore.kt`, `ui/screens/PodcastScreens.kt`):
    Apple's directory (search, top charts) and the shows' own RSS feeds. Episode ids are
    `pod:<show>/<base64 audio URL>`; `Audiobooks.isSpoken` covers books and episodes (speed, no
    stats/scrobbles/lyrics). Home chip, Library items + Podcasts pill, Search tile, Podcasts page,
    resume points, downloads, new-episode notifications (ReleaseWorker, prefs "episode_alerts").
    Settings > Beyond your server > Podcasts turns it all off. Not done: chapters, "keep newest N"
    download rules; Search results have no Podcasts pill (the Podcasts page has its own search).
- **In 1.8.0:** developer option "Deezer previews"
  (prefs "deezer_previews", off; turned off with developer options). `api/DeezerPreview.kt`
  looks a song up on Deezer by artist and title (3 s timeouts, matched on artist, title without
  brackets or " - ..." and length within 4 s; kept 20 min as links expire) and the clip players
  in ArtistPreviewScreen (previews and Discover something new) and RewindScreen play its
  30-second MP3, else the server's stream as before. User asked for it as a developer option
  (2026-12-16) because it's probably faster; not measured.
- **Shipped in 1.7.2** (versionCode 77):
  - Lyrics crash fixed (ScrollPlayer LiveLines: `drop(start).take(4)`, not subList; the outgoing
    song's index could pass the new song's line count during AnimatedContent).
  - **Opus duration fixed.** 1.7.1's gapless Opus broke converted songs: Navidrome sends a
    converted stream with an estimated Content-Length (`estimateContentLength=true`) and
    ignores Range, and ExoPlayer's Ogg extractor reads the duration from a seek near the
    "end", so a 6-minute song showed 1:05 and ended there (user, 2026-12-16). Now Opus is asked
    for WITHOUT estimateContentLength (MP3 keeps it): no length means OggExtractor uses an
    unseekable seeker, the duration falls back to the library's (`PlayerConnection.durationMs`),
    and `seekTo` is ignored (it checks `isCurrentMediaItemSeekable`) until the song is fully
    cached, when the cache knows the real length. The switch's text says so. Untested on a
    phone: ask the user to check length and skipping. Toggling gapless empties converted
    (not "@0") keys from `musicCache` and unfinished converted downloads
    (`FloeApp.dropConverted`, `Downloads.dropUnfinished`). Once, FloeApp empties converted keys
    (prefs "opus_purged"), and Downloads drops and re-fetches downloads whose first bytes are
    "OggS" (`dropOpus`, prefs "opus_checked" in "downloads"), since 1.7.1's were made with a
    guessed length. If this fails too, fall back to MP3 only (commit 745072b did that).
- 1.6.17 shipped: Home shelves/chips sized as Spotify's, Rewind tab
  redrawn after Wrapped, faster cached lyrics, Spotify-style About the artist card, bios from
  Wikipedia/Bandcamp, card animations. See `docs/notes/spotify-measurements.md`.
- Plan for the Spotify features Floe lacks (radio, autoplay, Smart Shuffle, new releases, equalizer, widget...): `docs/plan.md` (done). What's left after it (podcasts, folders, credits, translation...): `docs/plan2.md`, not started; all of it goes out together as 1.8.
- **Shipped in 1.7.1** (versionCode 76):
  - Settings › Playback (new section, as Spotify's Playback page): "Track transitions" with
    Gapless playback (prefs "gapless", on), then "Listening controls" with Autoplay and the
    Equalizer (moved from Streaming). Gapless on makes converted streams Opus on
    Android 10+ (`Server.convertTo`, set in FloeApp); see Unreleased for the duration fix.
  - Daylist toggle (Settings › Look › What shows, prefs "home_daylist", on). The daylist is now
    a shelf as Spotify's "Soundtrack your Wednesday afternoon" (user's screenshot 2026-12-16):
    `MixCard`s with only a line under the picture (11dp below); the daylist's picture is a glow
    per part of the day (afternoon yellow→blue as Spotify's) with "daylist" bottom left (16sp
    bold, 14dp in, 13dp up); then "<Artist> Mix" cards for the 5 artists you play most then.
- **Shipped in 1.7.0** (versionCode 75):
  - Library layout sheet: "Audiobooks filter" and "Hidden filter" switches (settings booksChip,
    hiddenChip; prefs library_books_chip / library_hidden_chip, on by default) hide those pills;
    a chosen pill that goes away resets to everything. The sheet now scrolls.
    "Shuffle button" switch (libraryShuffle, prefs library_shuffle) hides Shuffle all by the layout button.
  - Phase 1 of `docs/plan.md` (compile-checked on the branch 2026-12-16; see its status note): `player/Radio.kt`
    (similar songs → similar artists' top songs → genre → random; a third own artist, no artist
    twice in a row). "Go to song/album/playlist/artist radio" in the menus (MenuGlyph.RADIO),
    source PlaySource("Radio", "<name> Radio"). Autoplay setting (prefs "autoplay", on) and
    `PlayerConnection.autoplay()`; queue sheet heading "Autoplay: similar music". Smart Shuffle:
    `cycleShuffle()` off → shuffle → smart (playlists and Liked songs), FloeIcons.SmartShuffle /
    Sparkle, sparkle on added queue rows. API: `similarSongs` / `similarSongs2`.
  - Phase 2 of `docs/plan.md` (compile-checked on the branch 2026-12-16; see its status note): What's New and its
    notifications (new deps: WorkManager 2.10.0, POST_NOTIFICATIONS), the equalizer, and the
    Now playing widget (new dep: Glance 1.1.1). `WorldAlbum.released` holds Deezer's full date.
  - Phase 3 of `docs/plan.md` (compile-checked on the branch 2026-12-16; see its status note): hide song and taste
    exclusion (`PlaylistPrefs`), recommended songs under your playlists, the daylist card on Home,
    and share cards (song menu "Share as image", lyrics line picker).
- **Shipped in 1.6.21** (versionCode 74):
  - Album page "More by" (Encore), measured on the user's screenshot: Show all (14sp bold grey,
    opens the artist's Releases) at the heading's end; `MoreByCard` 156dp on 360dp ((width-48)/2),
    13dp under the heading, name 13.5sp/18sp up to 2 lines, "2011 • Album" (dates filled by
    ReleaseDates). Header says Single/EP/Compilation via `releaseNoun` (ReleasesScreen.kt).
  - Encore menus (`SongSheet`, Rows.kt) open as Spotify's, measured on the user's 2026-12-16
    video: a long menu opens with the sheet's top 40% down the screen and a pull up stretches
    it to its full length (`rememberSheetStretch`: nested scroll grows/shrinks the content's
    height, flings settle; M3's own partial state is fixed at 50%, so it isn't used). Album
    menu (`album =` param) in Spotify's order: Share, Add/Remove Your Library (PlusCheck),
    Download (as the list "album:id"), Go to artist, Add to Queue, Add to playlist, then Play
    next, Go to Queue and Floe's own. Title 16sp (Spotify 35px cap).
  - Album header line shows the full release date as Spotify does ("Album • Oct 4, 1990"),
    from OpenSubsonic releaseDate via `releaseShort` (Common.kt); year alone when that's all.
    This year's releases show the day alone ("Single • Jan 19"). Encore album footer "3 songs • 8 min"
    is 16sp white, measured on the user's 2026-12-16 screenshot.
  - Albums with no full day from their server (a year alone, as most tags give, or nothing, as
    Bandcamp's Subsonic server) get one from `data/ReleaseDates.kt` (`app.releaseDates`, prefs "release-dates-2" (the old "release-dates" is dropped once, as it could hold singles' dates), misses retried
    after a week): the album's Bandcamp page guessed as <artist letters>.bandcamp.com/album/<slug>
    (JSON-LD datePublished, else "released Month d, yyyy"), else MusicBrainz release-group
    first-release-date (an album's over a same-named single's; `MusicBrainz.releaseDates`, one search per artist, up to 3 pages, 3 tries
    when busy; a busy miss isn't saved), else Deezer's artist albums matched by PlayCounts.key
    (earliest per title; Deezer often dates re-uploads: Erang's Tome II 2020 vs MB 2012). Not testable from the container (bandcamp.com
    not allowed); Deezer checked on Erang. `rememberFoundDates` + `Album.datedWith` (Common.kt)
    fill them in on the album page, the artist page (sorted by date now) and Releases.
- **Shipped in 1.6.20** (versionCode 73):
    A found date must sit in the server's year (and month), so remasters don't stand in; albums
    with a year skip the Bandcamp guess. Until 2026-12-17 only albums with no year were looked up.
  - Free audiobooks (LibriVox recordings on the Internet Archive; public domain, no key).
    `api/Audiobooks.kt`: archive.org advancedsearch (collection:librivoxaudio, English,
    sorted by downloads; subjects list) and /metadata/<id> (chapters = 64Kbps MP3 files);
    covers archive.org/services/img/<id>. Chapters are Songs with id "book:<id>/<file>",
    albumId "book:<id>", coverArt the https cover: `Items.playable` streams them from the
    Archive; scrobbles, play log, lyrics and likes skip them; `Cover` and `Items.artworkUri`
    take https covers. `data/BookProgress.kt` (prefs "books") keeps chapter + position per
    book, noted in `PlaybackService.saveQueue`. UI in `ui/screens/AudiobookScreens.kt`:
    Home's Audiobooks chip (Continue listening, Popular, subject shelves), Search browse
    "Audiobooks" tiles (charts + subjects) and an Audiobooks section in results, BooksScreen
    (route books/<popular|subject|search:words>), BookScreen (route book/<id>; Play/Resume,
    Start from the beginning, chapters). nav.album("book:…") opens the book. Setting
    "Free audiobooks" (Beyond your server, Audiobooks), on by default. From the user's
    2026-12-16 recording of Spotify's audiobooks. Also:
    - Save to Your Library: `data/SavedBooks.kt` (prefs "saved-books", `app.savedBooks`);
      PlusCheck on BookScreen; Library gets `LibraryType.BOOK` (key "bk-<id>") and an
      "Audiobooks" chip shown once a book is saved; its menu removes/pins it (no playlist add).
    - Downloads: DownloadButton("book:<id>", chapters) on BookScreen. `Downloads.fetch` takes
      book ids from the Archive at kbps 0 (size guessed at 64 kbps), key "<id>@0", which
      `Items.playable` now uses as the book cache key.
    - Speed: `settings.bookSpeed` (0.5–3.5x); `PlaybackService.onMediaItemTransition` sets
      it for book chapters and 1x for music; `player.setBookSpeed` applies it live.
      `SpeedButton` / `SpeedSheet` (NowPlayingScreen.kt) take shuffle's place in both players.
    - Search's top tiles: Audiobooks (navy) takes Recently played's place while the setting
      is on, as in Spotify; it opens books/all (BackBar + AudiobooksHome).
    - Sleep: "End of chapter" / "At the end of this chapter" / "Stops after this chapter"
      when a book is playing (same `sleepAtEndOfSong`).
- **Shipped in 1.6.19**:
  - Artist page "Not in your library" drops releases Deezer filed under the artist by name
    alone: no fans, on a label none of the artist's followed releases uses (Erang: "Unbound"
    and "유리 숲의 오후", label "erang", vs Katabaz Records). `WorldSearch.strangers`.
  - Tapping the Home tab goes back to the All chip, and tapping the Search tab while typing
    leaves the typing page (clears the query), as on Spotify (`LocalHomeTaps`,
    `LocalSearchTaps`, counted in `selectTab` in `MainActivity.kt`).
  - Pages forget their scroll once you leave them: the SaveableStateHolder drops the state of
    every route no longer on the back stack (`visited` in `FloeUi`). Before, an album opened
    again days later came back scrolled to where you'd left it.
  - Headphones icon (mini player, Connect) redrawn from Spotify's: half-circle band, flat-
    topped cups leaning 21°, smooth joins, about 22.7x21.7 of 24 units (`FloeIcons.Headphones`);
    20.5dp in the full player's device row, as Spotify draws it smaller there.
- **Shipped in 1.6.18**:
  - Setting "Highlight what's playing on Home" (Look, What shows), off by default: Home no
    longer colours the playing album/playlist/artist, as Spotify's doesn't
    (`Settings.homeHighlight`, `LocalShowPlaying` in `Common.kt`, read by `isSource`).
  - Settings regrouped: Account, Servers (now with "Look at the server again"), Streaming,
    Look (sub-headings Theme / What shows / Player / Seasonal), Lyrics, Beyond your server
    (was Search + Play counts), Stats (was Listening stats + Your collection), Vibe mix,
    Storage, About (`SettingsScreen.kt`, `SubHeading`).
  - Bios: a "none found" is only kept when every source answered (errors no longer cache
    "none" for 3 days); Bandcamp tries name.bandcamp.com first (checked by og:site_name),
    then search; cache moved to prefs "bios2" so old "none"s are retried (`Bios.kt`).
  - The signed-in server can be renamed (Settings.homeName; tap any server row to rename,
    pencil removed so names don't wrap); artist About page says "on <server name>" when
    you have more than one server (`ServersSettings.kt`, `AboutArtistScreen.kt`).
  - Bios use MusicBrainz (by the server's musicBrainzId, else an exact-name search): its
    Wikidata link gives the right Wikipedia article (your language, English, else any) and
    its Bandcamp link the right page, ahead of the name guesses; last resort, a line of its
    facts ("… group from Stockholm, Sweden, formed in …"), credited "From MusicBrainz"
    (`MusicBrainz.artist`, `Bios.find`).
  - Spotify-style player: no ripple/box when its buttons are pressed (`LocalRippleConfiguration
    provides null` around `ScrollPlayer`), as Spotify's (2026-12-16 recording).
  - Your Library's layout button opens a "Library layout" sheet like Spotify's: List/Grid,
    a "Pins section" switch, and List/Grid/Compact for the pins (dimmed when off). With the
    section on, the sort row reads "Pins", pinned things show in their own layout, then a
    sort line ("Recents") and the rest. One LazyVerticalGrid with Fixed(lcm of column
    counts) and spans holds all layouts (`LayoutSheet`, `Everything`, `CompactEntry`,
    `SortLine` in `LibraryScreen.kt`; `Settings.libraryGrid/pinsSection/pinsLayout`; the
    grid/list choice is now kept across launches).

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
  story: `RewindScreen.kt`, `RewindCards.kt`, `RewindPen.kt`, `RewindRiver.kt`; stats: `data/Stats.kt`, `StatsScreen.kt`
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
