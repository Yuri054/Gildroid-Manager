# Floe Monochrome

This is a **separate app** from Floe: its application ID is
`io.github.yuri054.floe.monochrome` and its launcher name is "Floe Monochrome", so it can be
installed beside the normal Floe without sharing its data or replacing it.

It carries Floe's developer option for streaming music that isn't on your server through
Monochrome's music API (`tracks.monochrome.st`). The option is off by default: tap the
version in Settings > About seven times to show Developer options, then turn on
**Monochrome**. While it is on, Monochrome results omit music already on your server, and
"Albums you want", the Deezer-based "Music beyond your server" search, full discographies
and the Deezer part of What's New are off.

Monochrome's current playback API needs a session obtained with Cloudflare Turnstile. The
first song played may show Cloudflare's "Verify you are human" check in a transparent
overlay — the same check the Monochrome web player shows. Once passed, the session is kept
and later songs don't ask again until it expires.

Monochrome albums and artists now have the same controls as the rest of Floe: preview,
saved/liked status, download, share, playlists and the cover/photo picker. Playlists stay
server-side; Monochrome's songs joined to one are kept on the phone, as songs from another
server are, because a Subsonic playlist can't hold them. Their genres come from
Monochrome's own tags where it gives them, otherwise from the same Last.fm, Deezer and Floe
genres look-ups as your library. Opened albums and artists, their names, dates and songs are
cached on the phone; **Settings > Storage > Monochrome cache** controls that, and
**Save all covers** fetches their covers ahead too.

Otherwise this is Floe: a music player for your own
[Navidrome](https://www.navidrome.org/) or Subsonic server (Gonic, Airsonic and others that
speak the Subsonic API). Part of the Gildroid family, installed and updated with
[Gildroid Manager](../).

- **Sign in** with the server's address, a username and a password. Floe keeps only a
  token made from the password and a random salt (`api/Server.kt`), never the password,
  unless the server can't check tokens (error 41, as with some LDAP sign-ins): then it
  keeps the password in the hex form the API takes. Plain `http://` addresses and
  certificates you've installed on the phone are allowed, for servers at home.
- **Layout**: three tabs, Home, Search and Your Library, with the song that's on in a
  floating card above them, tinted from its cover (`ui/components/CoverColor.kt`, using
  Palette); swipe it sideways to skip. Material 3 throughout.
- **Home**: a greeting, quick tiles (Liked songs, Shuffle all, Vibe mix, recent albums)
  and shelves: Jump back in, Recently added, Your playlists, Most played, Liked albums,
  Discover, each with Show all.
- **Search**: genres to browse as coloured tiles (each opens its albums, with a play
  button that shuffles the genre); as you type, a top result, songs, artists and albums,
  with chips to show one kind.
- **Your Library**: Liked songs, your playlists, liked albums and artists, filtered by
  kind, sorted by recent or A to Z, as a list or a grid; + makes a playlist.
- **Albums, artists and playlists**: a header in the cover's colour, like (heart), menu, shuffle
  and a big play button. Artists have Popular songs, their discography and similar
  artists (where the server knows them); albums end with more by the artist. Songs have a
  menu (hold or tap the dots): play next, add to the queue, add to a playlist (or a new
  one), like, go to the album or artist. Your own playlists can lose songs or be deleted.
- **Vibe mix** (`ai/`, `api/Gemini.kt`): describe a mood ("late-night drive", "focus, no
  vocals") and Gemini picks 15, 30 or 50 songs from your library, in a running order, with
  a name. Play it, shuffle it, save it as a playlist, or make another. It uses your own
  Gemini API key, set in Settings and kept only on the phone, and is off without one.
  Floe lists the library (search3 with an empty query, in pages; a random sample on
  servers that don't allow that), sends Gemini numbered lines of title, artist, album,
  genre, year and a like mark (liked songs first, then a random pick if the library is
  over about 100k tokens), and asks for JSON with the numbers, so every song it picks is
  one you have. The model is picked in Settings from the ones the key can use.
  **From your listening** sends your most played artists, songs and genres (from Your
  stats) as well, puts your most played songs first in the list, and asks for about a third
  favourites and the rest songs you rarely play that fit; a typed vibe is optional then.
- **Playing** (`player/PlaybackService.kt`): Media3 ExoPlayer in a media session
  service, so it plays on in the background with the notification, lock screen,
  headphone, Bluetooth and car controls; pauses when headphones come out; and takes
  turns with other apps' sound. The full player, in the cover's colour, says what it's
  playing from and has the cover, seeking, shuffle, repeat (all or one), like, a sleep timer (in so many
  minutes or at the end of the song) and the queue, which can be reordered, trimmed or
  saved as a playlist. Its bottom row has lyrics, Android's own panel for choosing where it
  plays (`player/Output.kt`) and the queue.
- **Lyrics** (`api/Lyrics.kt`, `data/LyricsRepo.kt`): shown in place of the cover. From the
  server first (OpenSubsonic's synced `getLyricsBySongId`, then the classic `getLyrics`),
  then LRCLIB, a free database with no key, which gets the artist, title, album and length
  (Find lyrics online in Settings turns it off). Synced lyrics follow the song, and tapping
  a line goes to it.
- **Evenly loud, and overlapped**: volume levelling from the files' ReplayGain tags, and a
  crossfade of up to 12 seconds (`player/Mixer.kt`), both in Settings.
- **On every device**: what's playing is kept on your server, so another device can carry on from
  it (`data/HandOver.kt`); and pins, hidden albums, themes, podcasts, listening history and the
  rest can sync through your own server (`data/Sync.kt`, off until you turn it on).
- **The DJ** (`player/Dj.kt`): sets of songs from your listening and like it, with a word in the
  phone's own voice between them.
- **Internet radio** (`api/Stations.kt`): the stations kept on your server, from Search.
- **Caching**: songs are kept on the phone as they play (`CacheDataSource` over a
  `SimpleCache`, least recently played going first, 256 MB to 64 GB or as much as fits while leaving 1 GB free (`player/FreeSpaceEvictor.kt`), 1 GB by default),
  keyed by song and quality rather than address, so they play again without the
  network. Covers are cached by Coil in app storage (up to 2 GB); **Save all covers**
  (`data/CoverSaver.kt`) fetches every album and artist cover ahead in the two sizes the
  screens ask for, skipping ones already saved, and runs again when Floe starts on an
  unmetered network (at most twice a day, half a minute after starting, skipping covers it
  has recorded as saved).
- **Screens open at once** (`api/ResponseCache.kt`): the server's last answers to calls that
  only read (album lists, albums, artists, playlists, genres, liked songs) are kept on the phone.
  A screen shows them straight away, then asks the server again quietly; offline, they stay.
- **Artwork** (`ui/screens/ArtworkScreen.kt`): Change the cover (album menu) or Change
  the photo (artist page) searches Deezer, iTunes, MusicBrainz with the Cover Art Archive,
  Wikipedia, and for artists TheAudioDB and Wikidata, none of which need a key of yours
  (`api/Artwork.kt`; only the words searched for are sent, plus an artist's MusicBrainz id
  where the server knows it). The choice is kept on the phone (`data/ArtworkStore.kt`) and used wherever that
  cover shows, the notification included; Use the server's puts it back. Subsonic has no
  way to send pictures to the server, so other apps still show the server's.
- **Quality**: separate settings for Wi-Fi and mobile data (metered connections), both
  Original by default.
  Below Original, the server converts to MP3 at that bitrate.
- **Scrobbling** (`player/ScrobbleTracker.kt`): "now playing" when a song starts, and a
  listen once it has played half its length or four minutes, as Last.fm counts them, for
  the server's play counts, Recently played and Last.fm. Can be turned off.
- **Your stats and Floe Rewind** (`data/PlayLog.kt`, `data/Stats.kt`, `ui/screens/StatsScreen.kt`,
  `ui/screens/RewindScreen.kt`): every listen is logged on the phone (SQLite, kept on sign-out).
  Your stats (Library) shows top artists, songs, albums and genres, hours, streaks and when you
  listen, for 7 days, a month, a year or all time. Floe Rewind recaps each month and year with
  10+ plays as swipeable pages you can share as pictures, play or save as a playlist; Home shows
  the newest one early in the month (and in December and January for the year). Settings can
  turn logging off, clear it, or back it up to a JSON file you pick and restore from one
  (`data/PlayBackup.kt`; restoring adds only listens not already there).
- **The queue is kept** (`data/QueueStore.kt`) and comes back paused where you were; play
  on headphones after Floe was closed picks it up too.
- **Themes** (`ui/theme/`, `data/ThemeStore.kt`, [THEMES.md](THEMES.md)): JSON theme files set
  the colours (dark and/or light), fonts, corners and a few layout choices (bar titles and
  buttons, grouped settings, a glow from the cover, the mini player, the tab bar). Built in:
  Floe Classic (Material You on Android 12+, a glacier blue otherwise; the default),
  Nightglow, Wavelength and Encore. Import your own, or export the one in use. A crash report shows on the next
  launch after a crash; edge to edge.

## Building

`./gradlew assembleRelease` in this folder. CI (`.github/workflows/floe.yml`) runs the
unit tests, builds the APK, and on an emulator signs in to a real Navidrome server
started in Docker with three generated songs, plays them and checks playback carries on
in the background. "Run workflow" publishes the release as `floe-v<versionName>`.
