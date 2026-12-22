package com.floe.app.data

import android.content.Context
import android.net.ConnectivityManager
import com.floe.app.FloeApp
import com.floe.app.api.Podcasts
import com.floe.app.api.Reach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Downloads that look after themselves: songs added to a downloaded playlist or to a downloaded
 * Liked songs since its page was last open, and the newest episodes of the podcasts you've asked
 * for. Looked at when Floe opens and once a day ([ReleaseWorker]), on Wi-Fi unless you say
 * otherwise.
 */
class AutoDownloads(private val app: FloeApp) {
    private val prefs = app.getSharedPreferences("auto-downloads", Context.MODE_PRIVATE)
    private val _keep = MutableStateFlow(readKeep())
    /** How many of its newest episodes you haven't heard to keep downloaded, by show. */
    val keep: StateFlow<Map<String, Int>> = _keep.asStateFlow()
    private val gate = Mutex()

    /** Keeps the newest [count] unheard episodes of [showId] downloaded; 0 for none. */
    fun setKeep(showId: String, count: Int) {
        val now = if (count > 0) _keep.value + (showId to count) else _keep.value - showId
        _keep.value = now
        prefs.edit().putString("keep", JSONObject(now.mapValues { it.value }).toString()).apply()
        if (count == 0) app.downloads.remove("show:$showId")
    }

    private fun readKeep(): Map<String, Int> = runCatching {
        val o = JSONObject(prefs.getString("keep", "{}")!!)
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    private fun allowed(): Boolean {
        if (!app.settings.autoDownload.value || Reach.offline.value) return false
        return app.settings.autoDownloadMobile.value ||
            app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false
    }

    /** Fetches what's new. With [wait], comes back once it's on the phone, or after some minutes. */
    suspend fun run(wait: Boolean = false) = gate.withLock {
        if (!allowed()) return@withLock
        lists()
        for ((show, count) in _keep.value) quietly { episodes(show, count) }
        if (wait) withTimeoutOrNull(8 * 60_000L) { app.downloads.progress.first { it.isEmpty() } }
    }

    private suspend fun lists() {
        val api = app.api ?: return
        for (key in app.downloads.lists.value.keys) quietly {
            when {
                key == "liked" -> app.downloads.add(key, api.starred().songs)
                key.startsWith("playlist:") -> api.playlist(key.removePrefix("playlist:")).let { app.downloads.add(key, it.songs, it.playlist.name, it.playlist.coverArt) }
            }
        }
    }

    /** Brings [showId]'s downloads to its newest [count] unheard episodes, letting heard ones go. */
    suspend fun episodes(showId: String, count: Int) {
        if (!app.settings.podcasts.value) return
        val show = app.podcasts.show(showId) ?: return
        val feed = app.podcasts.feed(show)
        val heard = app.podcasts.progress.value
        val key = "show:$showId"
        val on = app.player.state.value.current?.id
        val songs = feed.episodes.map { Podcasts.song(feed.show, it) }
        val newest = songs.filter { heard[it.id]?.played != true }.take(count)
        // The one that's playing isn't taken away under you.
        val playing = songs.filter { it.id == on && it.id in app.downloads.lists.value[key].orEmpty() }
        app.downloads.download(key, (newest + playing).distinctBy { it.id }, feed.show.title, feed.show.artwork)
    }

    private inline fun quietly(block: () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
}
