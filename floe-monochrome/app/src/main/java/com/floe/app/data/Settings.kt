package com.floe.app.data

import android.content.Context
import com.floe.app.api.Server
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("Follow the system"), LIGHT("Light"), DARK("Dark") }

/** Bitrates offered for streaming, in kbps; 0 is the original file. */
val BITRATES = listOf(0, 320, 256, 192, 128, 96)

fun bitrateLabel(kbps: Int) = if (kbps == 0) "Original" else "$kbps kbps"

/** How much music to keep on the phone as it plays, in MB; [CACHE_ALL] keeps as much as fits. */
val CACHE_SIZES = listOf(256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 65536, 0)
const val CACHE_ALL = 0

/** Free space "as much as fits" always leaves on the phone. */
const val CACHE_RESERVE_BYTES = 1024L * 1024 * 1024

fun cacheLabel(mb: Int) = if (mb == CACHE_ALL) "As much as fits" else sizeLabel(mb)

fun sizeLabel(mb: Int) = when {
    mb < 1024 -> "$mb MB"
    mb % 1024 == 0 -> "${mb / 1024} GB"
    else -> "%.1f GB".format(mb / 1024f)
}

/** The key of the server you signed in to, in [Settings.serverRanks]. */
const val HOME = "home"

/** Monochrome's place in [Settings.serverRanks] (shown in Settings while Monochrome is on). */
const val MONOCHROME_RANK = "monochrome"

class Settings(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.getSharedPreferences("floe", Context.MODE_PRIVATE)

    private val _server = MutableStateFlow(readServer())
    /** The server you're signed in to, or null before you sign in. */
    val server: StateFlow<Server?> = _server.asStateFlow()

    private fun readServer(): Server? {
        val url = prefs.getString("server_url", null) ?: return null
        val user = prefs.getString("server_user", null) ?: return null
        return Server(
            url = url,
            user = user,
            salt = prefs.getString("server_salt", "").orEmpty(),
            token = prefs.getString("server_token", "").orEmpty(),
            hexPassword = prefs.getString("server_hex", null),
        )
    }

    fun setServer(server: Server?) {
        prefs.edit().apply {
            if (server == null) {
                remove("server_url"); remove("server_user"); remove("server_salt"); remove("server_token"); remove("server_hex")
                // Signing out forgets your other servers too.
                remove("other_servers"); remove("server_ranks")
            } else {
                putString("server_url", server.url)
                putString("server_user", server.user)
                putString("server_salt", server.salt)
                putString("server_token", server.token)
                if (server.hexPassword != null) putString("server_hex", server.hexPassword) else remove("server_hex")
            }
        }.apply()
        _server.value = server
        if (server == null) {
            com.floe.app.api.ServerLinks.others = emptyMap()
            _others.value = emptyList()
            _ranks.value = listOf(HOME)
        }
    }

    /**
     * Another server to play music from, beside the one you signed in to. [key] marks its ids.
     * Its playlists show in Floe only if [playlists] is on.
     */
    data class LinkedServer(val key: String, val name: String, val server: Server, val playlists: Boolean = false)

    private val _others = MutableStateFlow(readOthers())
    /** Your other servers (see [com.floe.app.api.ServerLinks]). */
    val otherServers: StateFlow<List<LinkedServer>> = _others.asStateFlow()

    private val _ranks = MutableStateFlow(fixRanks(prefs.getString("server_ranks", "").orEmpty().split(',').filter { it.isNotBlank() }))
    /**
     * Every server's key, highest priority first ("home" is the one you signed in to): music on
     * more than one server is shown from the highest.
     */
    val serverRanks: StateFlow<List<String>> = _ranks.asStateFlow()

    init { com.floe.app.api.ServerLinks.others = _others.value.associate { it.key to it.server } }

    private fun readOthers(): List<LinkedServer> = runCatching {
        val array = org.json.JSONArray(prefs.getString("other_servers", "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            LinkedServer(
                o.getString("key"), o.optString("name"),
                Server(o.getString("url"), o.getString("user"), o.optString("salt"), o.optString("token"), o.optString("hex").ifEmpty { null }),
                playlists = o.optBoolean("playlists", false),
            )
        }
    }.getOrDefault(emptyList())

    private fun saveOthers(list: List<LinkedServer>) {
        val array = org.json.JSONArray()
        list.forEach { l ->
            array.put(
                org.json.JSONObject()
                    .put("key", l.key).put("name", l.name).put("url", l.server.url).put("user", l.server.user)
                    .put("salt", l.server.salt).put("token", l.server.token).put("hex", l.server.hexPassword.orEmpty())
                    .put("playlists", l.playlists),
            )
        }
        prefs.edit().putString("other_servers", array.toString()).apply()
        com.floe.app.api.ServerLinks.others = list.associate { it.key to it.server }
        _others.value = list
        setServerRanks(_ranks.value)
    }

    /** [ranks] with every server in it once, and nothing that's gone; new servers go last. */
    private fun fixRanks(ranks: List<String>): List<String> {
        // Monochrome is last until it's moved, so your servers come first.
        val all = listOf(HOME) + _othersOrRead().map { it.key } + MONOCHROME_RANK
        return (ranks.filter { it in all } + all).distinct()
    }

    private fun _othersOrRead(): List<LinkedServer> = runCatching { _others.value }.getOrNull() ?: readOthers()

    /**
     * Whether music from the server [key] ("" or [HOME] for the one signed in to, as
     * [com.floe.app.api.ServerLinks.keyOf] gives it) comes before Monochrome's.
     */
    fun aboveMonochrome(key: String): Boolean {
        val r = _ranks.value
        val i = r.indexOf(if (key.isEmpty()) HOME else key)
        val m = r.indexOf(MONOCHROME_RANK)
        return i >= 0 && (m < 0 || i < m)
    }

    /** Where [key] stands in [serverRanks] ("" is the signed-in server); unknown keys last. */
    fun rankOf(key: String): Int = _ranks.value.indexOf(if (key.isEmpty()) HOME else key).let { if (it < 0) Int.MAX_VALUE else it }

    fun setServerRanks(ranks: List<String>) {
        val fixed = fixRanks(ranks)
        prefs.edit().putString("server_ranks", fixed.joinToString(",")).apply()
        _ranks.value = fixed
    }

    /** Adds another server, ranked last; returns its key. */
    fun addServer(name: String, server: Server): String {
        val taken = _others.value.map { it.key }.toSet()
        val letters = "abcdefghijkmnpqrstuvwxyz23456789"
        var key: String
        do { key = "s" + (1..4).map { letters.random() }.joinToString("") } while (key in taken)
        saveOthers(_others.value + LinkedServer(key, name, server))
        return key
    }

    fun removeServer(key: String) = saveOthers(_others.value.filter { it.key != key })

    /** Whether the playlists on server [key] show in Floe. */
    fun setServerPlaylists(key: String, on: Boolean) = saveOthers(_others.value.map { if (it.key == key) it.copy(playlists = on) else it })

    fun renameServer(key: String, name: String) {
        if (key == HOME) { prefs.edit().putString("home_server_name", name.trim()).apply(); _homeName.value = name.trim(); return }
        saveOthers(_others.value.map { if (it.key == key) it.copy(name = name) else it })
    }

    private val _homeName = MutableStateFlow(prefs.getString("home_server_name", "").orEmpty())
    /** What you've named the server you signed in to; empty for its address. */
    val homeName: StateFlow<String> = _homeName.asStateFlow()

    private val _displayName = MutableStateFlow(prefs.getString("display_name", "").orEmpty())
    /** The name shown for you in Floe, set on this phone only; empty to use the server username. */
    val displayName: StateFlow<String> = _displayName.asStateFlow()
    fun setDisplayName(name: String) { prefs.edit().putString("display_name", name.trim()).apply(); _displayName.value = name.trim() }

    private val _profileStamp = MutableStateFlow(prefs.getLong("profile_stamp", 0L))
    /** When the profile picture was last set, so it redraws when changed; 0 when there's none. */
    val profileStamp: StateFlow<Long> = _profileStamp.asStateFlow()
    fun setProfileStamp(stamp: Long) { prefs.edit().putLong("profile_stamp", stamp).apply(); _profileStamp.value = stamp }

    private val _wifiBitrate = MutableStateFlow(prefs.getInt("wifi_bitrate", 0))
    val wifiBitrate: StateFlow<Int> = _wifiBitrate.asStateFlow()
    fun setWifiBitrate(kbps: Int) { prefs.edit().putInt("wifi_bitrate", kbps).apply(); _wifiBitrate.value = kbps }

    private val _downloadBitrate = MutableStateFlow(prefs.getInt("download_bitrate", 320))
    /** The quality songs are downloaded at, in kbps; 0 for the original file. */
    val downloadBitrate: StateFlow<Int> = _downloadBitrate.asStateFlow()
    fun setDownloadBitrate(kbps: Int) { prefs.edit().putInt("download_bitrate", kbps).apply(); _downloadBitrate.value = kbps }

    private val _mobileBitrate = MutableStateFlow(prefs.getInt("mobile_bitrate", 0))
    val mobileBitrate: StateFlow<Int> = _mobileBitrate.asStateFlow()
    fun setMobileBitrate(kbps: Int) { prefs.edit().putInt("mobile_bitrate", kbps).apply(); _mobileBitrate.value = kbps }

    private val _cacheMb = MutableStateFlow(prefs.getInt("cache_mb", 1024))
    val cacheMb: StateFlow<Int> = _cacheMb.asStateFlow()
    fun setCacheMb(mb: Int) { prefs.edit().putInt("cache_mb", mb).apply(); _cacheMb.value = mb }

    private val _connectReceive = MutableStateFlow(prefs.getBoolean("connect_receive", false))
    /** Let Floe on your other devices find this one on the Wi-Fi and play on it (Floe Connect). */
    val connectReceive: StateFlow<Boolean> = _connectReceive.asStateFlow()
    fun setConnectReceive(on: Boolean) { prefs.edit().putBoolean("connect_receive", on).apply(); _connectReceive.value = on }

    private val _scrobble = MutableStateFlow(prefs.getBoolean("scrobble", true))
    /** Tell the server what you play, for its play counts, "recently played" and Last.fm. */
    val scrobble: StateFlow<Boolean> = _scrobble.asStateFlow()
    fun setScrobble(on: Boolean) { prefs.edit().putBoolean("scrobble", on).apply(); _scrobble.value = on }

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme", null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    fun setThemeMode(mode: ThemeMode) { prefs.edit().putString("theme", mode.name).apply(); _themeMode.value = mode }

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()
    fun setDynamicColor(on: Boolean) { prefs.edit().putBoolean("dynamic_color", on).apply(); _dynamicColor.value = on }

    private val _accent = MutableStateFlow(prefs.getString("accent_colour", null) ?: "theme")
    /**
     * A green theme's accent (Encore's): "theme" keeps its green, "snow" and "polar" turn it to the
     * blue of Floe's Snow or Polar night logo.
     */
    val accent: StateFlow<String> = _accent.asStateFlow()
    fun setAccent(id: String) { prefs.edit().putString("accent_colour", id).apply(); _accent.value = id }

    private val _appIcon = MutableStateFlow(prefs.getString("app_icon", null) ?: "mono")
    /** The launcher icon: "mono" (light gray floes on gray, Floe Monochrome's own), "snow" (white floes on ice blue) or "polar" (ice-blue floes on near-black). */
    val appIcon: StateFlow<String> = _appIcon.asStateFlow()
    fun setAppIcon(id: String) {
        if (id == _appIcon.value) return
        prefs.edit().putString("app_icon", id).apply()
        _appIcon.value = id
        // One launcher entry at a time; the other is switched off. The launcher may take a moment.
        val pm = app.packageManager
        listOf("mono" to "com.floe.app.IconMono", "snow" to "com.floe.app.IconSnow", "polar" to "com.floe.app.IconPolar").forEach { (key, cls) ->
            runCatching {
                pm.setComponentEnabledSetting(
                    android.content.ComponentName(app.packageName, cls),
                    if (key == id) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    private val _geminiKey = MutableStateFlow(prefs.getString("gemini_key", "").orEmpty())
    /** The user's own Gemini API key for vibe mixes; empty turns them off. Kept only on this phone. */
    val geminiKey: StateFlow<String> = _geminiKey.asStateFlow()
    fun setGeminiKey(key: String) { prefs.edit().putString("gemini_key", key.trim()).apply(); _geminiKey.value = key.trim() }

    private val _lastfmKey = MutableStateFlow(prefs.getString("lastfm_key", "").orEmpty())
    /** The user's own Last.fm API key, for play counts of artists Kworb doesn't know, genres and biographies. Kept only on this phone. */
    val lastfmKey: StateFlow<String> = _lastfmKey.asStateFlow()
    fun setLastfmKey(key: String) { prefs.edit().putString("lastfm_key", key.trim()).apply(); _lastfmKey.value = key.trim() }

    private val _listenBrainzToken = MutableStateFlow(prefs.getString("listenbrainz_token", "").orEmpty())
    /** The user's own ListenBrainz token: without one it no longer says how often songs are played. */
    val listenBrainzToken: StateFlow<String> = _listenBrainzToken.asStateFlow()
    fun setListenBrainzToken(token: String) { prefs.edit().putString("listenbrainz_token", token.trim()).apply(); _listenBrainzToken.value = token.trim() }

    private val _globalCounts = MutableStateFlow(prefs.getBoolean("global_counts", true))
    /** Whether artist pages show how often songs are played around the world (see GlobalCountsStore). */
    val globalCounts: StateFlow<Boolean> = _globalCounts.asStateFlow()
    fun setGlobalCounts(on: Boolean) { prefs.edit().putBoolean("global_counts", on).apply(); _globalCounts.value = on }

    private val _lyricsLanguage = MutableStateFlow(prefs.getString("lyrics_language", "").orEmpty())
    /** The language lyrics in another language are translated into (a language tag, "en"); empty for off. Needs the Gemini key. */
    val lyricsLanguage: StateFlow<String> = _lyricsLanguage.asStateFlow()
    private val _lyricsLanguages = MutableStateFlow(prefs.getString("lyrics_languages", "").orEmpty().split(',').filter { it.isNotBlank() })
    /** Languages chosen before for lyrics, latest first, to offer near the top. */
    val lyricsLanguages: StateFlow<List<String>> = _lyricsLanguages.asStateFlow()
    fun setLyricsLanguage(tag: String) {
        _lyricsLanguage.value = tag
        if (tag.isNotEmpty()) _lyricsLanguages.value = (listOf(tag) + _lyricsLanguages.value.filter { it != tag }).take(4)
        prefs.edit().putString("lyrics_language", tag).putString("lyrics_languages", _lyricsLanguages.value.joinToString(",")).apply()
    }

    private val _geminiModel = MutableStateFlow(prefs.getString("gemini_model", null) ?: com.floe.app.api.Gemini.DEFAULT_MODEL)
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()
    fun setGeminiModel(model: String) { prefs.edit().putString("gemini_model", model).apply(); _geminiModel.value = model }

    private val _saveCovers = MutableStateFlow(prefs.getBoolean("save_covers", false))
    /** Fetch every album and artist cover ahead, so they show at once and without the network. */
    val saveCovers: StateFlow<Boolean> = _saveCovers.asStateFlow()
    fun setSaveCovers(on: Boolean) { prefs.edit().putBoolean("save_covers", on).apply(); _saveCovers.value = on }

    private val _keepStats = MutableStateFlow(prefs.getBoolean("keep_stats", true))
    /** Keep a log of what's played, on the phone, for Stats and Floe Rewind. */
    val keepStats: StateFlow<Boolean> = _keepStats.asStateFlow()
    fun setKeepStats(on: Boolean) { prefs.edit().putBoolean("keep_stats", on).apply(); _keepStats.value = on }

    private val _extraDetails = MutableStateFlow(prefs.getBoolean("extra_details", false))
    /** More about each song and album: lengths on song rows, and a details list in song menus. */
    val extraDetails: StateFlow<Boolean> = _extraDetails.asStateFlow()
    fun setExtraDetails(on: Boolean) { prefs.edit().putBoolean("extra_details", on).apply(); _extraDetails.value = on }

    private val _searchWorld = MutableStateFlow(prefs.getBoolean("search_world", true))
    /** Search also asks MusicBrainz, to show songs your server doesn't have, to open in Spotify. */
    val searchWorld: StateFlow<Boolean> = _searchWorld.asStateFlow()
    fun setSearchWorld(on: Boolean) { prefs.edit().putBoolean("search_world", on).apply(); _searchWorld.value = on }

    /** Artist pages also list, greyed, the releases your server doesn't have (from Deezer). */
    private val _worldDiscography = MutableStateFlow(prefs.getBoolean("world_discography", false))
    val worldDiscography: StateFlow<Boolean> = _worldDiscography.asStateFlow()
    fun setWorldDiscography(on: Boolean) { prefs.edit().putBoolean("world_discography", on).apply(); _worldDiscography.value = on }

    private val _lyricsOnline = MutableStateFlow(prefs.getBoolean("lyrics_online", true))
    /** When the server has no lyrics for a song, look on LRCLIB (sends the artist, title, album and length). */
    val lyricsOnline: StateFlow<Boolean> = _lyricsOnline.asStateFlow()
    fun setLyricsOnline(on: Boolean) { prefs.edit().putBoolean("lyrics_online", on).apply(); _lyricsOnline.value = on }

    /** Developer options, shown once the version in About is tapped seven times. */
    private val _developer = MutableStateFlow(prefs.getBoolean("developer", false))
    val developer: StateFlow<Boolean> = _developer.asStateFlow()
    fun setDeveloper(on: Boolean) {
        prefs.edit().putBoolean("developer", on).apply()
        _developer.value = on
        // Developer options are the only way to Monochrome; turning them off turns it off too.
        if (!on) setMonochrome(false)
    }

    private val _monochrome = MutableStateFlow(prefs.getBoolean("monochrome", false))
    /**
     * Developer option: use Monochrome's music API (tracks.monochrome.st) to search and play
     * music your server doesn't have. Turns off the Deezer-based beyond-your-server features
     * (Albums you want, search beyond your server, full discographies) while it's on.
     */
    val monochrome: StateFlow<Boolean> = _monochrome.asStateFlow()
    fun setMonochrome(on: Boolean) {
        prefs.edit().putBoolean("monochrome", on).apply()
        _monochrome.value = on
    }

    private val _monochromeAccess = MutableStateFlow(prefs.getString("monochrome_access", null) ?: "website")
    /**
     * How Floe gets Monochrome's playback session: "website", with the same Cloudflare check
     * as Monochrome's web player, or "api", from the user's own session server holding their
     * Monochrome API key (keys mustn't be kept in apps), using Monochrome's official API.
     */
    val monochromeAccess: StateFlow<String> = _monochromeAccess.asStateFlow()
    fun setMonochromeAccess(id: String) { prefs.edit().putString("monochrome_access", id).apply(); _monochromeAccess.value = id }

    private val _monochromeSessionUrl = MutableStateFlow(prefs.getString("monochrome_session_url", "").orEmpty())
    /** The address of the user's session server, for [monochromeAccess] "api". */
    val monochromeSessionUrl: StateFlow<String> = _monochromeSessionUrl.asStateFlow()
    private val _monochromeSessionToken = MutableStateFlow(prefs.getString("monochrome_session_token", "").orEmpty())
    /** The password the session server asks for (sent as "Authorization: Bearer"), or empty. */
    val monochromeSessionToken: StateFlow<String> = _monochromeSessionToken.asStateFlow()
    fun setMonochromeSessionServer(url: String, token: String) {
        prefs.edit().putString("monochrome_session_url", url.trim()).putString("monochrome_session_token", token.trim()).apply()
        _monochromeSessionUrl.value = url.trim()
        _monochromeSessionToken.value = token.trim()
    }

    private val _monochromeCache = MutableStateFlow(prefs.getBoolean("monochrome_cache", true))
    /**
     * Keep Monochrome's albums, artists and their covers on the phone, so they show again
     * without the network. "Save all covers" fetches their covers ahead too when this is on.
     */
    val monochromeCache: StateFlow<Boolean> = _monochromeCache.asStateFlow()
    fun setMonochromeCache(on: Boolean) {
        prefs.edit().putBoolean("monochrome_cache", on).apply()
        _monochromeCache.value = on
    }

    private val _christmas = MutableStateFlow(prefs.getBoolean("christmas", false))
    /** Snow and fairy lights over the app. */
    val christmas: StateFlow<Boolean> = _christmas.asStateFlow()
    fun setChristmas(on: Boolean) { prefs.edit().putBoolean("christmas", on).apply(); _christmas.value = on }

    private val _canvas = MutableStateFlow(prefs.getBoolean("canvas", true))
    /** Background videos behind the player, where a song or its album has one (see [Canvases]). */
    val canvas: StateFlow<Boolean> = _canvas.asStateFlow()
    fun setCanvas(on: Boolean) { prefs.edit().putBoolean("canvas", on).apply(); _canvas.value = on }

    private val _homeHighlight = MutableStateFlow(prefs.getBoolean("home_highlight", false))
    /**
     * Whether Home colours the album, playlist or artist that's playing in the accent. Off by
     * default, as Spotify's Home doesn't; Your Library and the song lists still show it.
     */
    val homeHighlight: StateFlow<Boolean> = _homeHighlight.asStateFlow()
    fun setHomeHighlight(on: Boolean) { prefs.edit().putBoolean("home_highlight", on).apply(); _homeHighlight.value = on }

    private val _audiobooks = MutableStateFlow(prefs.getBoolean("audiobooks", true))
    /** Free audiobooks from LibriVox: Home's Audiobooks chip and Search's Audiobooks tiles. */
    val audiobooks: StateFlow<Boolean> = _audiobooks.asStateFlow()
    fun setAudiobooks(on: Boolean) { prefs.edit().putBoolean("audiobooks", on).apply(); _audiobooks.value = on }

    private val _bookSpeed = MutableStateFlow(prefs.getFloat("bookSpeed", 1f))
    /** How fast audiobooks play. Music always plays at normal speed. */
    val bookSpeed: StateFlow<Float> = _bookSpeed.asStateFlow()
    fun setBookSpeed(speed: Float) { prefs.edit().putFloat("bookSpeed", speed).apply(); _bookSpeed.value = speed }

    private val _libraryGrid = MutableStateFlow(prefs.getBoolean("library_grid", false))
    /** Your Library as a grid of covers rather than a list (its Library layout sheet). */
    val libraryGrid: StateFlow<Boolean> = _libraryGrid.asStateFlow()
    fun setLibraryGrid(on: Boolean) { prefs.edit().putBoolean("library_grid", on).apply(); _libraryGrid.value = on }

    private val _pinsSection = MutableStateFlow(prefs.getBoolean("pins_section", false))
    /** Whether Your Library shows what's pinned under its own "Pins" heading, laid out by [pinsLayout]. */
    val pinsSection: StateFlow<Boolean> = _pinsSection.asStateFlow()
    fun setPinsSection(on: Boolean) { prefs.edit().putBoolean("pins_section", on).apply(); _pinsSection.value = on }

    private val _booksChip = MutableStateFlow(prefs.getBoolean("library_books_chip", true))
    /** Whether Your Library shows its Audiobooks chip (once a book is saved). */
    val booksChip: StateFlow<Boolean> = _booksChip.asStateFlow()
    fun setBooksChip(on: Boolean) { prefs.edit().putBoolean("library_books_chip", on).apply(); _booksChip.value = on }

    private val _libraryShuffle = MutableStateFlow(prefs.getBoolean("library_shuffle", true))
    /** Whether Your Library shows Shuffle all beside the layout button. */
    val libraryShuffle: StateFlow<Boolean> = _libraryShuffle.asStateFlow()
    fun setLibraryShuffle(on: Boolean) { prefs.edit().putBoolean("library_shuffle", on).apply(); _libraryShuffle.value = on }

    private val _eqOn = MutableStateFlow(prefs.getBoolean("eq_on", false))
    /** Whether the equalizer is on ([com.floe.app.player.Eq]). */
    val eqOn: StateFlow<Boolean> = _eqOn.asStateFlow()
    fun setEqOn(on: Boolean) { prefs.edit().putBoolean("eq_on", on).apply(); _eqOn.value = on }

    private val _eqLevels = MutableStateFlow(
        prefs.getString("eq_levels", "").orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() },
    )
    /** Each band's level, in millibels, lowest band first. */
    val eqLevels: StateFlow<List<Int>> = _eqLevels.asStateFlow()

    private val _eqPreset = MutableStateFlow(prefs.getInt("eq_preset", -1))
    /** The phone's preset the levels came from, or -1 for your own. */
    val eqPreset: StateFlow<Int> = _eqPreset.asStateFlow()
    fun setEq(levels: List<Int>, preset: Int) {
        prefs.edit().putString("eq_levels", levels.joinToString(",")).putInt("eq_preset", preset).apply()
        _eqLevels.value = levels; _eqPreset.value = preset
    }

    private val _gapless = MutableStateFlow(prefs.getBoolean("gapless", true))
    /**
     * Gapless playback: songs run straight into each other. Files streamed as they are already
     * do; with this on, songs the server converts come as Opus (Android 10 and later), which
     * says how much silence the encoder added so the player can cut it, rather than MP3. Opus is
     * asked for without a guessed length (see Server.streamUrl), so it can't be skipped through
     * until it's all on the phone.
     */
    val gapless: StateFlow<Boolean> = _gapless.asStateFlow()
    fun setGapless(on: Boolean) { prefs.edit().putBoolean("gapless", on).apply(); _gapless.value = on }

    private val _handOver = MutableStateFlow(prefs.getBoolean("hand_over", true))
    /** Pick up where you left off: keep what's playing on the server, and offer what another device played (see [HandOver]). */
    val handOver: StateFlow<Boolean> = _handOver.asStateFlow()
    fun setHandOver(on: Boolean) { prefs.edit().putBoolean("hand_over", on).apply(); _handOver.value = on }

    private val _sync = MutableStateFlow(prefs.getBoolean("sync", false))
    /** Keep what's only on the phone the same on your other devices, through the server (see [Sync]). */
    val sync: StateFlow<Boolean> = _sync.asStateFlow()
    fun setSync(on: Boolean) { prefs.edit().putBoolean("sync", on).apply(); _sync.value = on }

    private val _syncHistory = MutableStateFlow(prefs.getBoolean("sync_history", true))
    /** With [sync] on, your listening history too. */
    val syncHistory: StateFlow<Boolean> = _syncHistory.asStateFlow()
    fun setSyncHistory(on: Boolean) { prefs.edit().putBoolean("sync_history", on).apply(); _syncHistory.value = on }

    private val _autoDownload = MutableStateFlow(prefs.getBoolean("auto_download", true))
    /** Bring downloaded lists up to date, and fetch new podcast episodes, in the background (see [AutoDownloads]). */
    val autoDownload: StateFlow<Boolean> = _autoDownload.asStateFlow()
    fun setAutoDownload(on: Boolean) { prefs.edit().putBoolean("auto_download", on).apply(); _autoDownload.value = on }

    private val _autoDownloadMobile = MutableStateFlow(prefs.getBoolean("auto_download_mobile", false))
    /** With [autoDownload] on, over mobile data too. */
    val autoDownloadMobile: StateFlow<Boolean> = _autoDownloadMobile.asStateFlow()
    fun setAutoDownloadMobile(on: Boolean) { prefs.edit().putBoolean("auto_download_mobile", on).apply(); _autoDownloadMobile.value = on }

    private val _djVoice = MutableStateFlow(prefs.getBoolean("dj_voice", true))
    /** The DJ says a line between its sets (see [com.floe.app.player.Dj]). */
    val djVoice: StateFlow<Boolean> = _djVoice.asStateFlow()
    fun setDjVoice(on: Boolean) { prefs.edit().putBoolean("dj_voice", on).apply(); _djVoice.value = on }

    private val _loudness = MutableStateFlow(prefs.getString("loudness", null) ?: "normal")
    /** Volume levelling: how loud Floe aims to play ("off", "loud", "normal" or "quiet"; see [com.floe.app.player.Loudness]). */
    val loudness: StateFlow<String> = _loudness.asStateFlow()
    fun setLoudness(to: String) { prefs.edit().putString("loudness", to).apply(); _loudness.value = to }

    private val _crossfade = MutableStateFlow(prefs.getInt("crossfade", 0))
    /** How many seconds songs overlap by, one fading out as the next fades in; 0 for not at all. */
    val crossfade: StateFlow<Int> = _crossfade.asStateFlow()
    fun setCrossfade(seconds: Int) { prefs.edit().putInt("crossfade", seconds).apply(); _crossfade.value = seconds }

    private val _daylist = MutableStateFlow(prefs.getBoolean("home_daylist", true))
    /** Whether Home shows the daylist and its mixes ("Soundtrack your ..."). */
    val daylist: StateFlow<Boolean> = _daylist.asStateFlow()
    fun setDaylist(on: Boolean) { prefs.edit().putBoolean("home_daylist", on).apply(); _daylist.value = on }

    private val _releaseAlerts = MutableStateFlow(prefs.getBoolean("release_alerts", false))
    /** Whether a notification says when an artist you follow puts something out. */
    val releaseAlerts: StateFlow<Boolean> = _releaseAlerts.asStateFlow()
    fun setReleaseAlerts(on: Boolean) { prefs.edit().putBoolean("release_alerts", on).apply(); _releaseAlerts.value = on }

    private val _episodeAlerts = MutableStateFlow(prefs.getBoolean("episode_alerts", false))
    /** Whether a notification says when a podcast you follow puts out an episode. */
    val episodeAlerts: StateFlow<Boolean> = _episodeAlerts.asStateFlow()
    fun setEpisodeAlerts(on: Boolean) { prefs.edit().putBoolean("episode_alerts", on).apply(); _episodeAlerts.value = on }

    private val _podcasts = MutableStateFlow(prefs.getBoolean("podcasts", true))
    /** Podcasts: Home's Podcasts chip, Search's Podcasts tile and followed shows in Your Library. */
    val podcasts: StateFlow<Boolean> = _podcasts.asStateFlow()
    fun setPodcasts(on: Boolean) { prefs.edit().putBoolean("podcasts", on).apply(); _podcasts.value = on }

    private val _podcastsChip = MutableStateFlow(prefs.getBoolean("library_podcasts_chip", true))
    /** Whether Your Library shows its Podcasts chip (once you follow a show). */
    val podcastsChip: StateFlow<Boolean> = _podcastsChip.asStateFlow()
    fun setPodcastsChip(on: Boolean) { prefs.edit().putBoolean("library_podcasts_chip", on).apply(); _podcastsChip.value = on }

    private val _autoplay = MutableStateFlow(prefs.getBoolean("autoplay", true))
    /** Whether an album, playlist or Liked songs that runs out goes on with similar music. */
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()
    fun setAutoplay(on: Boolean) { prefs.edit().putBoolean("autoplay", on).apply(); _autoplay.value = on }

    private val _hiddenChip = MutableStateFlow(prefs.getBoolean("library_hidden_chip", true))
    /** Whether Your Library shows its Hidden chip (once an album is hidden). */
    val hiddenChip: StateFlow<Boolean> = _hiddenChip.asStateFlow()
    fun setHiddenChip(on: Boolean) { prefs.edit().putBoolean("library_hidden_chip", on).apply(); _hiddenChip.value = on }

    private val _pinsLayout = MutableStateFlow(prefs.getString("pins_layout", "LIST") ?: "LIST")
    /** How the Pins section lays out: "LIST", "GRID" or "COMPACT" (four small covers a row). */
    val pinsLayout: StateFlow<String> = _pinsLayout.asStateFlow()
    fun setPinsLayout(layout: String) { prefs.edit().putString("pins_layout", layout).apply(); _pinsLayout.value = layout }

    private val _premiumTab = MutableStateFlow(prefs.getBoolean("premium_tab", false))
    /** A joke Premium tab of absurd fake plans (a developer option); nothing is ever sold. */
    val premiumTab: StateFlow<Boolean> = _premiumTab.asStateFlow()
    fun setPremiumTab(on: Boolean) { prefs.edit().putBoolean("premium_tab", on).apply(); _premiumTab.value = on }

    private val _deezerPreviews = MutableStateFlow(prefs.getBoolean("deezer_previews", false))
    /** Whether previews play Deezer's 30-second clip where it has the song (a developer option; see [com.floe.app.api.DeezerPreview]). */
    val deezerPreviews: StateFlow<Boolean> = _deezerPreviews.asStateFlow()
    fun setDeezerPreviews(on: Boolean) { prefs.edit().putBoolean("deezer_previews", on).apply(); _deezerPreviews.value = on }

    private val _floeGenres = MutableStateFlow(prefs.getBoolean("floe_genres", false))
    /** Whether genres Floe set for albums are shown in place of their tags' (a developer option; see [com.floe.app.api.FloeGenres]). */
    val floeGenres: StateFlow<Boolean> = _floeGenres.asStateFlow()
    fun setFloeGenres(on: Boolean) {
        prefs.edit().putBoolean("floe_genres", on).apply()
        _floeGenres.value = on
        com.floe.app.api.FloeGenres.setOn(on)
    }

    /** How Share sends a song or album. */
    private val _shareMethod = MutableStateFlow(ShareMethod.of(prefs.getString("share_method", null)))
    val shareMethod: StateFlow<ShareMethod> = _shareMethod.asStateFlow()
    fun setShareMethod(m: ShareMethod) { prefs.edit().putString("share_method", m.id).apply(); _shareMethod.value = m }

    /**
     * The server's address as the internet reaches it (a Tailscale Funnel address, say), for
     * links from the server: they open there instead of at the address Floe signs in with.
     */
    private val _publicAddress = MutableStateFlow(prefs.getString("public_address", "").orEmpty())
    val publicAddress: StateFlow<String> = _publicAddress.asStateFlow()
    fun setPublicAddress(url: String) { prefs.edit().putString("public_address", url).apply(); _publicAddress.value = url }
}

enum class ShareMethod(val id: String, val label: String, val about: String) {
    SPOTIFY("spotify", "Spotify link", "Finds it on Spotify through Deezer and song.link. Sends the title and artist to them"),
    SONGLINK("songlink", "song.link page", "A page with every service that has it: Spotify, Apple Music, YouTube and more. Sends the title and artist to Deezer and song.link"),
    SERVER("server", "Link from your server", "Your server makes a page anyone can play it on, even if it's only on your server. Needs sharing on in Navidrome and a public address, such as Tailscale Funnel's");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: SPOTIFY
    }
}
