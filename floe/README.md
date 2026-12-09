# Floe

A music player for your own [Navidrome](https://www.navidrome.org/) or Subsonic server
(Gonic, Airsonic and others that speak the Subsonic API). Part of the Gildroid family,
installed and updated with [Gildroid Manager](../).

- **Sign in** with the server's address, a username and a password. Floe keeps only a
  token made from the password and a random salt (`api/Server.kt`), never the password,
  unless the server can't check tokens (error 41, as with some LDAP sign-ins): then it
  keeps the password in the hex form the API takes. Plain `http://` addresses and
  certificates you've installed on the phone are allowed, for servers at home.
- **Home**: Shuffle all, your starred songs, and rows of recently added, recently
  played, most played, starred and random albums, each with See all.
- **Library**: every album (A to Z, by artist, newest, most played, random, a page at a
  time), artists by letter, playlists and everything starred. **Search** finds artists,
  albums and songs as you type.
- **Albums, artists and playlists**: play, shuffle, star; discs are kept apart. Songs
  have a menu (hold or tap the dots): play next, add to the queue, add to a playlist (or
  a new one), star, go to the album or artist. Your own playlists can lose songs or be
  deleted.
- **Playing** (`player/PlaybackService.kt`): Media3 ExoPlayer in a media session
  service, so it plays on in the background with the notification, lock screen,
  headphone, Bluetooth and car controls; pauses when headphones come out; and takes
  turns with other apps' sound. A mini player sits above the tabs; the full player has
  the cover, seeking, shuffle, repeat (all or one), star, a sleep timer (in so many
  minutes or at the end of the song) and the queue, which can be reordered, trimmed or
  saved as a playlist.
- **Caching**: songs are kept on the phone as they play (`CacheDataSource` over a
  `SimpleCache`, least recently played going first, 256 MB to 8 GB, 1 GB by default),
  keyed by song and quality rather than address, so they play again without the
  network. Covers are cached by Coil.
- **Quality**: separate settings for Wi-Fi and mobile data (metered connections).
  Below Original, the server converts to MP3 at that bitrate.
- **Scrobbling** (`player/ScrobbleTracker.kt`): "now playing" when a song starts, and a
  listen once it has played half its length or four minutes, as Last.fm counts them, for
  the server's play counts, Recently played and Last.fm. Can be turned off.
- **The queue is kept** (`data/QueueStore.kt`) and comes back paused where you were; play
  on headphones after Floe was closed picks it up too.
- Material You colours on Android 12+ (a glacier blue otherwise), light and dark, a crash
  report on the next launch after a crash, edge to edge.

## Building

`./gradlew assembleRelease` in this folder. CI (`.github/workflows/floe.yml`) runs the
unit tests, builds the APK, and on an emulator signs in to a real Navidrome server
started in Docker with three generated songs, plays them and checks playback carries on
in the background. "Run workflow" publishes the release as `floe-v<versionName>`.
