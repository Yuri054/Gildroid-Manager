package com.floe.app.data

import android.content.Context
import com.floe.app.FloeApp
import com.floe.app.api.WorldAlbum
import com.floe.app.api.WorldSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** A release by an artist you follow, out in the last [NewReleases.WEEKS] weeks. */
data class NewRelease(
    val artistId: String,
    val artist: String,
    val title: String,
    /** "Album", "EP", "Single" or "Compilation". */
    val type: String,
    /** "2026-11-28". */
    val date: String,
    /** On your server: the album to open. */
    val albumId: String? = null,
    val coverArt: String? = null,
    /** Not on your server: what Deezer knows, to preview it or find it on Bandcamp. */
    val world: WorldAlbum? = null,
) {
    val key: String get() = albumId ?: world?.id ?: "$artist|$title"

    fun toJson(): JSONObject = JSONObject()
        .put("artistId", artistId).put("artist", artist).put("title", title).put("type", type).put("date", date)
        .put("albumId", albumId ?: "").put("coverArt", coverArt ?: "")
        .apply { world?.let { put("world", it.toJson()) } }

    companion object {
        fun from(o: JSONObject) = NewRelease(
            o.optString("artistId"), o.optString("artist"), o.optString("title"), o.optString("type"), o.optString("date"),
            o.optString("albumId").ifEmpty { null }, o.optString("coverArt").ifEmpty { null },
            o.optJSONObject("world")?.let(WorldAlbum::from),
        )
    }
}

/**
 * What's New: releases from the artists you follow (the ones you've starred), newest first.
 * Deezer's discography for each (only the artist's name is sent, one artist a second), and your
 * server's own albums with a known release date, for artists Deezer doesn't have. Checked once a
 * day, kept on the phone.
 */
class NewReleases(private val app: FloeApp) {
    companion object {
        const val WEEKS = 8L
        private const val DAY = 24 * 60 * 60_000L
    }

    private val prefs = app.getSharedPreferences("new-releases", Context.MODE_PRIVATE)
    private val _releases = MutableStateFlow(load())
    val releases: StateFlow<List<NewRelease>> = _releases.asStateFlow()

    /** While checking: how many artists are done, of how many. */
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()

    /** Releases you haven't opened What's New since: the dot on its entry. */
    private val _unseen = MutableStateFlow(unseenOf(_releases.value))
    val unseen: StateFlow<Int> = _unseen.asStateFlow()

    private val lock = Mutex()

    private fun load(): List<NewRelease> = runCatching {
        val a = JSONArray(prefs.getString("releases", "[]"))
        (0 until a.length()).map { NewRelease.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList()).filter { recent(it.date) }

    private fun seen(): Set<String> = prefs.getStringSet("seen", emptySet()).orEmpty()
    private fun unseenOf(list: List<NewRelease>): Int { val s = seen(); return list.count { it.key !in s } }

    /** Opening What's New: everything on it counts as seen. */
    fun markSeen() {
        prefs.edit().putStringSet("seen", _releases.value.mapTo(HashSet()) { it.key }).apply()
        _unseen.value = 0
    }

    private fun recent(date: String): Boolean = runCatching {
        val d = LocalDate.parse(date)
        !d.isAfter(LocalDate.now().plusDays(1)) && !d.isBefore(LocalDate.now().minusWeeks(WEEKS))
    }.getOrDefault(false)

    /** Checks again if the last look was a day ago or more. */
    fun refreshIfDue() {
        if (System.currentTimeMillis() - prefs.getLong("checkedAt", 0) < DAY) return
        app.scope.launch { runCatching { refresh() } }
    }

    /**
     * Looks again; returns the releases that weren't there before (for the notification).
     * Only one look at a time: a second call waits for the first and returns nothing new.
     */
    suspend fun refresh(): List<NewRelease> {
        if (lock.isLocked) { lock.withLock { }; return emptyList() }
        return lock.withLock { look() }
    }

    private suspend fun look(): List<NewRelease> {
        val api = app.api ?: return emptyList()
        val followed = runCatching { api.starred().artists }.getOrNull() ?: return emptyList()
        // Monochrome replaces the Deezer-found releases (and turns those features off).
        val worldOn = (app.settings.searchWorld.value || app.settings.worldDiscography.value) && !app.settings.monochrome.value
        val found = ArrayList<NewRelease>()
        _progress.value = 0 to followed.size
        try {
            followed.forEachIndexed { n, artist ->
                val mine = runCatching { api.artist(artist.id).albums }.getOrDefault(emptyList())
                val claimed = HashSet<String>()
                // Deezer, for the release dates and what's not on your server.
                if (worldOn) {
                    val disco = runCatching { WorldSearch.discography(artist.name) }.getOrNull().orEmpty()
                    disco.filter { recent(it.released) }.forEach { w ->
                        val owned = mine.firstOrNull { com.floe.app.api.PlayCounts.key(it.name) == com.floe.app.api.PlayCounts.key(w.title) }
                        owned?.let { claimed += it.id }
                        found += NewRelease(
                            artist.id, artist.name, owned?.name ?: w.title, w.type, w.released,
                            albumId = owned?.id, coverArt = owned?.coverArt, world = if (owned == null) w else null,
                        )
                    }
                    delay(1_000)
                }
                // Your server's own, where it (or the release dates Floe found) has a full date.
                mine.filter { it.id !in claimed }.forEach { a ->
                    val date = a.releaseDate ?: app.releaseDates.cached(a)
                    if (date != null && date.length == 10 && recent(date)) {
                        found += NewRelease(artist.id, artist.name, a.name, com.floe.app.ui.screens.releaseNoun(a), date, albumId = a.id, coverArt = a.coverArt)
                    }
                }
                _progress.value = n + 1 to followed.size
            }
        } finally {
            _progress.value = null
        }
        val list = found.distinctBy { it.key }.sortedByDescending { it.date }
        val first = prefs.getLong("checkedAt", 0) == 0L
        val before = _releases.value.mapTo(HashSet()) { it.key }
        withContext(Dispatchers.IO) {
            prefs.edit()
                .putString("releases", JSONArray(list.map { it.toJson() }).toString())
                .putLong("checkedAt", System.currentTimeMillis())
                .apply()
        }
        _releases.value = list
        _unseen.value = unseenOf(list)
        // The first look finds everything: none of it is news.
        return if (first) emptyList() else list.filter { it.key !in before }
    }
}
