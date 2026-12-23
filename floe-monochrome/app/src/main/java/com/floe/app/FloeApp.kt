@file:OptIn(UnstableApi::class)

package com.floe.app

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import com.floe.app.api.StarKind
import com.floe.app.api.Subsonic
import com.floe.app.data.CACHE_ALL
import com.floe.app.data.CACHE_RESERVE_BYTES
import com.floe.app.data.QueueStore
import com.floe.app.player.FreeSpaceEvictor
import com.floe.app.data.Settings
import com.floe.app.player.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import java.io.File

class FloeApp : Application(), ImageLoaderFactory {
    val settings: Settings by lazy(LazyThreadSafetyMode.NONE) { Settings(this) }

    /** For work that outlives a screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The server you're signed in to, or null. */
    val api: Subsonic? get() {
        val home = settings.server.value ?: return null
        val others = settings.otherServers.value
        val ranks = settings.serverRanks.value
        val monoOn = settings.monochrome.value
        val made = cachedApi
        if (made != null && made.server == home && cachedOthers == others && cachedRanks == ranks && cachedMonochrome == monoOn) return made
        val homeApi = Subsonic(home, responses)
        // Every server, in your order; each keeps its own copy of its answers. Monochrome is
        // folded into the same merging (for its songs kept with playlists on the phone) even
        // when it's the only source besides the home server. Without Monochrome, one server
        // stays the plain Subsonic wrapper the rest of Floe uses.
        val api: Subsonic = if (others.isEmpty() && !monoOn) homeApi else {
            val byKey = mapOf("" to homeApi) + others.associate { o ->
                o.key to Subsonic(o.server, com.floe.app.api.ResponseCache(File(filesDir, "responses-${o.key}")))
            }
            com.floe.app.api.MergedSubsonic(homeApi, ranks.mapNotNull { r -> val k = if (r == com.floe.app.data.HOME) "" else r; byKey[k]?.let { k to it } },
                playlistKeys = others.filter { it.playlists }.mapTo(HashSet()) { it.key },
            )
        }
        api.onPlaylistsChanged = { loadInPlaylists(force = true) }
        api.localLikes = localLikes
        (api as? com.floe.app.api.MergedSubsonic)?.guests = playlistGuests
        (api as? com.floe.app.api.MergedSubsonic)?.albumsSeen = albumsSeen
        // Albums you've hidden, and their songs, stay out of every list.
        val shown = com.floe.app.api.HidingSubsonic(api) { library.hidden.value.keys }
        cachedApi = shown
        cachedOthers = others
        cachedRanks = ranks
        cachedMonochrome = monoOn
        return shown
    }
    /** Hides an album, and its songs, from everywhere but Your Library's Hidden filter, or shows it again; says so. */
    fun hideAlbum(album: com.floe.app.api.Album, hide: Boolean = true) {
        if (hide) {
            library.hide(com.floe.app.data.LibraryOrder.HiddenAlbum(album.id, album.name, album.artist, album.coverArt))
            library.pin("al-${album.id}", false)
            say("Hidden. Find it under Hidden in Your Library")
        } else {
            library.unhide(album.id)
            say("No longer hidden")
        }
    }

    /** Your username on the server [id] (a playlist's, say) comes from. */
    fun userOn(id: String): String? = com.floe.app.api.ServerLinks.route(id)?.first?.user ?: settings.server.value?.user

    /** Forgets every server's kept answers. */
    fun clearResponses() {
        responses.clear()
        artistPopular.forget()
        filesDir.listFiles { f -> f.isDirectory && f.name.startsWith("responses-") }?.forEach { runCatching { it.deleteRecursively() } }
    }
    private var cachedOthers: List<com.floe.app.data.Settings.LinkedServer> = emptyList()
    private var cachedRanks: List<String> = emptyList()
    private var cachedMonochrome: Boolean = false

    /** The server's last answers, so screens show at once (see [com.floe.app.api.ResponseCache]). */
    val responses by lazy { com.floe.app.api.ResponseCache(File(filesDir, "responses")) }
    private var cachedApi: Subsonic? = null

    /** Songs as they're played, kept to play again without the network (least recently played go first). */
    val musicCache: SimpleCache by lazy {
        SimpleCache(
            File(filesDir, "music"),
            settings.cacheMb.value.let { mb ->
                if (mb == CACHE_ALL) FreeSpaceEvictor(filesDir, CACHE_RESERVE_BYTES)
                else LeastRecentlyUsedCacheEvictor(mb * 1024L * 1024L)
            },
            StandaloneDatabaseProvider(this),
        )
    }

    /** Empties what was kept as they played of songs the server converts; songs kept as they are ("@0") stay. */
    private fun dropConverted() {
        runCatching { musicCache.keys.toList().filter { it.substringAfterLast('@') != "0" }.forEach { musicCache.removeResource(it) } }
    }

    /** Songs downloaded to keep on the phone. */
    val downloads by lazy { com.floe.app.data.Downloads(this) }

    /** Every listen, for Stats and Floe Rewind. */
    val plays by lazy { com.floe.app.data.PlayLog(this) }

    /**
     * The play log as a list, shared by every screen that shows stats: read on a worker thread,
     * once, and again when it changes. A listen still going on is brought up to date every half
     * minute; those wait a few seconds and are taken together, rather than each screen reading
     * the whole log again every time.
     */
    @kotlin.OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val allPlays: StateFlow<List<com.floe.app.data.Play>?> by lazy {
        kotlinx.coroutines.flow.flow {
            emit(Unit)
            plays.changes.drop(1).debounce { if (plays.lastWasUpdate) 5_000L else 0L }.collect { emit(Unit) }
        }
            .mapLatest { kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { plays.all() }.getOrDefault(emptyList()) } }
            // Listens logged without a genre: their albums' are looked up once, in the background.
            .onEach { list -> api?.let { a -> scope.launch(Dispatchers.IO) { com.floe.app.data.AlbumGenres.fill(a, list) } } }
            // Listens to albums you've hidden stay out of stats, Rewind and the rest.
            .combine(library.hidden) { all, hidden -> if (hidden.isEmpty()) all else all.filter { it.albumId == null || it.albumId !in hidden } }
            // With Floe's genres on, listens are shown with them; the log itself keeps the tags'.
            // Songs with no genre tag of their own take their album's (as the server lists it), so
            // stats and Rewind still have a top genre.
            .combine(kotlinx.coroutines.flow.combine(com.floe.app.api.FloeGenres.version, com.floe.app.data.AlbumGenres.version) { a, b -> a to b }) { all, _ ->
                val active = com.floe.app.api.FloeGenres.active
                all.map { p ->
                    val g = (if (active) com.floe.app.api.FloeGenres.of(p.albumId, p.tagGenre) else p.genre)
                        ?.takeIf { it.isNotBlank() } ?: com.floe.app.api.FloeGenres.forUntagged(p.albumId) ?: com.floe.app.data.AlbumGenres.of(p.albumId)
                    if (g == p.genre) p else p.copy(genre = g)
                }
            }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(15_000), null)
    }
    val library by lazy { com.floe.app.data.LibraryOrder(this) }
    val themes by lazy { com.floe.app.data.ThemeStore(this) }

    /** Song lyrics, from the server or LRCLIB. */
    val lyrics by lazy { com.floe.app.data.LyricsRepo(this) }

    /** Lyrics translated line for line, with the Gemini key. */
    val translations by lazy { com.floe.app.data.LyricsTranslation(this) }
    val bios by lazy { com.floe.app.data.Bios(this) }
    val lyricsIndex by lazy { com.floe.app.data.LyricsIndex(this) }

    /** Vibe mixes, made by Gemini from your library. */
    val vibes by lazy { com.floe.app.ai.VibeMaker(this) }

    /**
     * Every song on your server (up to 30,000), kept for a few hours: what Vibe mixes are made
     * from, and what Monochrome's results are checked against so music you already have isn't
     * shown twice.
     */
    suspend fun serverLibrary(): List<com.floe.app.api.Song> = api?.let { vibes.library(it) }.orEmpty()

    /** Save all covers, in Settings. */
    val covers by lazy { com.floe.app.data.CoverSaver(this) }

    /** Album covers and artist photos you've picked in place of the server's. */
    val albumsSeen by lazy { com.floe.app.data.AlbumsSeen(this) }
    val wanted by lazy { com.floe.app.data.Wanted(this) }
    /** Where you are in each free audiobook. */
    val books by lazy { com.floe.app.data.BookProgress(this) }
    val savedBooks by lazy { com.floe.app.data.SavedBooks(this) }

    /** Podcasts you follow and where you are in their episodes, kept on the phone. */
    val podcasts by lazy { com.floe.app.data.PodcastStore(this) }
    /** Albums, playlists and Liked songs played from lately: Home's Recents. */
    val recents by lazy { com.floe.app.data.RecentlyPlayed(this) }

    /** Folders for your playlists, kept on the phone. */
    val folders by lazy { com.floe.app.data.PlaylistFolders(this) }
    /** Release dates for albums whose server gives none (Bandcamp's). */
    val releaseDates by lazy { com.floe.app.data.ReleaseDates(this) }
    /** What's New: releases from the artists you follow. */
    val newReleases by lazy { com.floe.app.data.NewReleases(this) }
    /** Songs hidden in playlists, and playlists left out of your taste. */
    val playlistPrefs by lazy { com.floe.app.data.PlaylistPrefs(this) }
    val globalCounts by lazy { com.floe.app.data.GlobalCountsStore(this) }
    /** Artist pages' Popular, Fans also like and About. */
    val artistPopular by lazy { com.floe.app.data.ArtistPopular(this) }

    /** Sets Floe's own genres for albums (a developer option). */
    val genreTagger by lazy { com.floe.app.data.GenreTagger(this) }

    /** Makes the server's answers be read afresh, so a change in how they're shown (Floe's genres, say) shows. */
    fun refreshApi() { cachedApi = null }
    val artwork by lazy { com.floe.app.data.ArtworkStore(File(filesDir, "artwork.json")) }

    /** Pick up where you left off, on another device. */
    val handOver by lazy { com.floe.app.data.HandOver(this) }
    /** What's only on the phone, the same on all your devices. */
    val sync by lazy { com.floe.app.data.Sync(this) }
    val autoDownloads by lazy { com.floe.app.data.AutoDownloads(this) }
    val dj by lazy { com.floe.app.player.Dj(this) }
    /** Turns the music down for a voice over it, or back up (set while [com.floe.app.player.PlaybackService] runs). */
    var talkOver: ((Boolean) -> Unit)? = null

    /** Likes kept on the phone changed on another device: hearts show it. */
    fun likesChanged() { _stars.update { it + localLikes.overrides() } }

    val queueStore: QueueStore by lazy { QueueStore(File(filesDir, "queue.json")) }

    val player: PlayerConnection by lazy { PlayerConnection(this, scope) { settings.server.value } }

    // Asked to look for the server again at once (the phone found a network).
    private val lookNow = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /**
     * While the server can't be reached, asks it again now and then (every 10 seconds, easing to a
     * minute) and at once when the phone joins a network, so greyed songs come back by themselves.
     */
    private fun watchForServer() {
        runCatching {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            cm?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { lookNow.trySend(Unit) }
                override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                    if (caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) lookNow.trySend(Unit)
                }
            })
        }
        scope.launch {
            com.floe.app.api.Reach.offline.collectLatest { offline ->
                if (!offline) return@collectLatest
                var wait = 10_000L
                while (true) {
                    kotlinx.coroutines.withTimeoutOrNull(wait) { lookNow.receive() }
                    // A good answer marks the server found, which ends this.
                    withContext(Dispatchers.IO) { runCatching { api?.ping() } }
                    wait = (wait * 3 / 2).coerceAtMost(60_000L)
                }
            }
        }
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short notes for the user ("Added to the queue", "Couldn't like that"). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    fun say(message: String) { _messages.tryEmit(message) }

    // Stars you've changed in this session, which win over what was loaded before.
    private val _stars = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val stars: StateFlow<Map<String, Boolean>> = _stars.asStateFlow()

    /** Songs from another server in your playlists, kept on the phone. */
    val playlistGuests by lazy { com.floe.app.data.PlaylistGuests(this) }

    /** Likes kept on the phone, for songs, albums and artists its server can't keep. */
    val localLikes by lazy { com.floe.app.data.LocalLikes(this) }

    /** Monochrome's album/artist/song details and covers seen on the phone, when that's on. */
    val monochromeCache by lazy {
        com.floe.app.data.MonochromeStore(this) { settings.monochromeCache.value }
    }

    /** Whether [id]'s server keeps no likes of its own, so the phone keeps them: Bandcamp's. */
    fun likesKeptHere(id: String): Boolean {
        val server = com.floe.app.api.ServerLinks.route(id)?.first ?: settings.server.value ?: return false
        return runCatching { java.net.URI(server.url).host.orEmpty() }.getOrDefault("").let { it == "bandcamp.com" || it.endsWith(".bandcamp.com") }
    }

    // Songs liked in this session, newest first, so Liked songs shows them at once.
    private val _likedNow = MutableStateFlow<List<com.floe.app.api.Song>>(emptyList())
    val likedNow: StateFlow<List<com.floe.app.api.Song>> = _likedNow.asStateFlow()

    /** Likes or unlikes [id]; give the song/album/artist where it's to hand, so lists can show it straight away. */
    fun setStarred(
        id: String, kind: StarKind, starred: Boolean,
        song: com.floe.app.api.Song? = null,
        album: com.floe.app.api.Album? = null,
        artist: com.floe.app.api.Artist? = null,
    ) {
        // An audiobook's chapters aren't on your server to like.
        if (com.floe.app.api.Audiobooks.isSpoken(id)) return
        val mono = com.floe.app.api.Monochrome.isId(id)
        // Monochrome has no library of yours, and some servers (Bandcamp's) keep no likes: the
        // phone keeps these itself, and the server is never asked.
        if (mono || likesKeptHere(id)) {
            _stars.update { it + (id to starred) }
            if (kind == StarKind.SONG) _likedNow.update { now ->
                val rest = now.filter { it.id != id }
                if (starred && song != null) listOf(song.copy(starred = true)) + rest else rest
            }
            when (kind) {
                StarKind.SONG -> localLikes.set(id, starred, song)
                StarKind.ALBUM -> localLikes.setAlbum(id, starred, album)
                StarKind.ARTIST -> localLikes.setArtist(id, starred, artist)
            }
            // A server that may keep them one day is told too, for songs; its answer doesn't matter.
            if (!mono && kind == StarKind.SONG) api?.let { a ->
                scope.launch { runCatching { a.setStarred(id, kind, starred) } }
            }
            return
        }
        val api = api ?: return
        _stars.update { it + (id to starred) }
        if (kind == StarKind.SONG) _likedNow.update { now ->
            val rest = now.filter { it.id != id }
            if (starred && song != null) listOf(song.copy(starred = true)) + rest else rest
        }
        scope.launch {
            runCatching { api.setStarred(id, kind, starred) }.onFailure { e ->
                _stars.update { it + (id to !starred) }
                say(e.message ?: "Couldn't change the like.")
            }
        }
    }

    // Every song in one of your own playlists, so a song shows as saved there too. Loaded once
    // when a song list first needs it, and again after any playlist changes.
    // Song id to the ids of your playlists that hold it.
    private val _inPlaylists = MutableStateFlow<Map<String, Set<String>>?>(null)
    val inPlaylists: StateFlow<Map<String, Set<String>>?> = _inPlaylists.asStateFlow()

    /** Notes at once which of your playlists now hold [songId], before the server is asked again. */
    fun noteSavedIn(songId: String, playlistIds: Set<String>) {
        _inPlaylists.update { it.orEmpty() + (songId to playlistIds) }
    }
    private var inPlaylistsJob: kotlinx.coroutines.Job? = null

    fun loadInPlaylists(force: Boolean = false) {
        if (!force && (_inPlaylists.value != null || inPlaylistsJob?.isActive == true)) return
        val api = api ?: return
        inPlaylistsJob?.cancel()
        inPlaylistsJob = scope.launch {
            // Several changes in a row (a Done with many ticks) settle before one reload.
            if (force) kotlinx.coroutines.delay(600)
            val user = settings.server.value?.user
            val mine = runCatching { api.playlists() }.getOrNull()
                ?.filter { it.owner.isEmpty() || it.owner == user || it.owner == userOn(it.id) } ?: return@launch
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            val ids = kotlinx.coroutines.coroutineScope {
                mine.map { p ->
                    async { gate.withPermit { p.id to runCatching { api.playlist(p.id).songs.map { it.id } }.getOrDefault(emptyList()) } }
                }.awaitAll()
            }
            val where = HashMap<String, MutableSet<String>>()
            ids.forEach { (playlist, songs) -> songs.forEach { where.getOrPut(it) { HashSet() } += playlist } }
            _inPlaylists.value = where
        }
    }

    fun signOut() {
        inPlaylistsJob?.cancel()
        _inPlaylists.value = null
        player.stopAndClear()
        queueStore.clear()
        _stars.value = localLikes.overrides()
        _likedNow.value = emptyList()
        vibes.forget()
        covers.forget()
        com.floe.app.api.AlbumCovers.clear()
        artwork.clear()
        lyrics.forget()
        clearResponses()
        settings.setServer(null)
    }

    /** Lets your other devices play here, while that's on in Settings (Floe Connect). */
    val connectReceiver by lazy { com.floe.app.connect.ConnectReceiver(this) }

    private val _connectOpen = MutableStateFlow(false)
    /** Whether the Connect sheet (where it plays) is open. */
    val connectOpen: StateFlow<Boolean> = _connectOpen.asStateFlow()
    fun showConnect(open: Boolean = true) { _connectOpen.value = open }

    override fun onCreate() {
        super.onCreate()
        // The other Floe app reading this one's caches runs this process: nothing else starts.
        if (com.floe.app.data.SharedCache.isProviderProcess()) return
        CrashLog.install(this)
        com.floe.app.data.SharedCache.init(this)
        // One listening history across Floe and Floe Monochrome: the other's listens are
        // brought in at start and every five minutes (data/SharedPlays.kt).
        scope.launch(Dispatchers.IO) {
            while (true) {
                if (settings.keepStats.value) runCatching { com.floe.app.data.SharedPlays.sync(this@FloeApp, plays) }
                kotlinx.coroutines.delay(5 * 60_000L)
            }
        }
        scope.launch {
            settings.server.collect { s ->
                withContext(Dispatchers.IO) { com.floe.app.data.SharedCache.setSignIn(this@FloeApp, s?.url, s?.user) }
            }
        }
        // Monochrome playback sessions need a WebView to get their Turnstile check; its
        // album/artist details and covers are kept on the phone while that's chosen in Settings.
        com.floe.app.api.Monochrome.init(this, monochromeCache)
        // A photo you picked for a Monochrome artist stays; otherwise a better one may be found for them.
        com.floe.app.api.Monochrome.hasPickedPhoto = { artwork.of(it) != null }
        // Whether radio and recommendations bring in Monochrome's music.
        com.floe.app.api.Monochrome.enabled = { settings.monochrome.value }
        com.floe.app.data.NotInterested.init(this)
        com.floe.app.player.Radio.explorer = { n -> com.floe.app.data.ForYou.exploreFor(this, n) }
        // How Floe gets in to Monochrome: the website's check, or its API with a session from the
        // user's own session server. Set from here so the player's threads never read Settings.
        scope.launch {
            var lastServer: Pair<String, String>? = null
            combine(settings.monochromeAccess, settings.monochromeSessionUrl, settings.monochromeSessionToken) { access, url, token ->
                Triple(access == "api", url.trim(), token)
            }.collect { (api, url, token) ->
                val server = url.takeIf { it.isNotEmpty() }?.let { it to token }
                com.floe.app.api.Monochrome.useApi = { api }
                com.floe.app.api.Monochrome.apiServer = { server }
                // A session from another server, or with another key, isn't asked to stand in.
                if (lastServer != null && lastServer != server) com.floe.app.api.Monochrome.keySession?.invalidate()
                lastServer = server
            }
        }
        // Downloads left unfinished carry on.
        scope.launch(Dispatchers.IO) { downloads.cache }
        watchForServer()
        // Downloads that look after themselves, and syncing with your other devices: once the
        // first screen's up, then now and then while Floe's running.
        scope.launch {
            kotlinx.coroutines.delay(6_000)
            launch { runCatching { autoDownloads.run() } }
            while (true) {
                sync.start(maxAgeMs = 25 * 60_000L)
                kotlinx.coroutines.delay(30 * 60_000L)
            }
        }
        // Floe 1.7.1 kept converted songs as Opus with a guessed length as they played, and the
        // player misjudged how long those were (a six-minute song ending at a minute), so what
        // was kept of converted songs goes, once; songs kept as they are ("@0") stay.
        if (!getSharedPreferences("floe", MODE_PRIVATE).getBoolean("opus_purged", false)) {
            scope.launch(Dispatchers.IO) {
                dropConverted()
                getSharedPreferences("floe", MODE_PRIVATE).edit().putBoolean("opus_purged", true).apply()
            }
        }
        // Gapless playback: converted songs come as Opus where the phone plays it. Turned on or
        // off, what was kept of converted songs goes, so half a song in one format isn't finished in the other.
        scope.launch {
            var first = true
            settings.gapless.collect { on ->
                val to = if (on && android.os.Build.VERSION.SDK_INT >= 29) "opus" else "mp3"
                val changed = !first && to != com.floe.app.api.Server.convertTo
                com.floe.app.api.Server.convertTo = to
                first = false
                if (changed) launch(Dispatchers.IO) { dropConverted(); downloads.dropUnfinished() }
            }
        }
        // The daily look for new releases, if you've asked to hear of them.
        runCatching { com.floe.app.data.ReleaseWorker.reschedule(this) }
        // Likes kept on the phone win over what their servers say, from the start.
        _stars.value = localLikes.overrides()
        scope.launch {
            settings.connectReceive.collect { on ->
                withContext(Dispatchers.IO) { if (on) connectReceiver.start() else connectReceiver.stop() }
            }
        }
        // Which cover each album has, before anything reads songs (the saved queue, say).
        val albumCovers = filesDir.resolve("album-covers.txt")
        runCatching { if (albumCovers.isFile) com.floe.app.api.AlbumCovers.load(albumCovers.readLines()) }
        com.floe.app.api.Renames.load(filesDir.resolve("renames.json"))
        com.floe.app.api.Credits.load(filesDir.resolve("credits"))
        com.floe.app.api.FloeGenres.load(filesDir.resolve("floe-genres.json"), settings.floeGenres.value)
        com.floe.app.data.AlbumGenres.load(this)
        scope.launch(Dispatchers.IO) {
            // Open the cover cache now, so the first screen doesn't wait while it reads its index.
            runCatching { imageLoader.diskCache?.openSnapshot("floe-warm-up")?.close() }
            while (true) {
                kotlinx.coroutines.delay(15_000)
                if (com.floe.app.api.AlbumCovers.changed) runCatching {
                    val tmp = filesDir.resolve("album-covers.txt.tmp")
                    tmp.writeText(com.floe.app.api.AlbumCovers.dump())
                    if (!tmp.renameTo(albumCovers)) { albumCovers.delete(); tmp.renameTo(albumCovers) }
                }
            }
        }
        // Covers lived in the cache folder before 1.0.1, where Android may clear them; they're kept now.
        scope.launch(Dispatchers.IO) { runCatching { cacheDir.resolve("covers").deleteRecursively() } }
        com.floe.app.player.Items.artwork = { artwork.of(it)?.let(com.floe.app.api.ArtworkSources::wikimediaSized) }
        com.floe.app.player.Items.artworkAuthority = "$packageName.artwork"
        com.floe.app.api.ArtworkSources.userAgent = "Floe/${BuildConfig.VERSION_NAME} (Android music player)"
        com.floe.app.api.LyricsSources.userAgent = com.floe.app.api.ArtworkSources.userAgent
        com.floe.app.api.PlayCounts.userAgent = com.floe.app.api.ArtworkSources.userAgent
        covers.runIfWanted()
        // With Monochrome on, read the library in the background so the first search can hide
        // Monochrome's copies of what's already here without waiting for it.
        if (settings.monochrome.value) scope.launch(Dispatchers.IO) { runCatching { serverLibrary() } }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        // Covers from the phone show at once; only ones coming over the network fade in.
        .transitionFactory(com.floe.app.data.NetworkCrossfade(120))
        // Kept under the cover's name, not its address with the sign-in in it.
        .components { add(com.floe.app.data.CoverKeys { imageLoader.diskCache }) }
        .eventListener(com.floe.app.data.CoverSources)
        // Wikimedia and others ask apps to name themselves; some refuse a library's default name.
        .okHttpClient {
            okhttp3.OkHttpClient.Builder()
                // OkHttp allows 5 at a time to one server; Save all covers alone takes 4 of them.
                .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
                .addInterceptor { chain ->
                    chain.proceed(chain.request().newBuilder().header("User-Agent", com.floe.app.api.ArtworkSources.userAgent).build())
                }
                .build()
        }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache { DiskCache.Builder().directory(filesDir.resolve("covers")).maxSizeBytes(2048L * 1024 * 1024).build() }
        // Cover art doesn't change; keep it however the server marks it.
        .respectCacheHeaders(false)
        .build()
}
