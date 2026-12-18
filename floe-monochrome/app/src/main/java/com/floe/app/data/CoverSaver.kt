package com.floe.app.data

import android.content.Context
import android.net.ConnectivityManager
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.floe.app.FloeApp
import com.floe.app.api.coverCacheKey
import com.floe.app.ui.components.COVER_LARGE
import com.floe.app.ui.components.COVER_SMALL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** How far Save all covers has got: [done] of [total] covers looked at, [fetched] of them new. */
data class CoverProgress(val done: Int, val total: Int, val fetched: Int, val failed: Int, val running: Boolean, val problem: String? = null)

/**
 * Fetches every album and artist cover into Coil's disk cache, in the sizes the screens
 * ask for, so they show at once and without the network. Covers already saved are
 * skipped without a request, so running it again only fetches what's new.
 */
class CoverSaver(private val app: FloeApp) {
    private val _progress = MutableStateFlow<CoverProgress?>(null)
    val progress: StateFlow<CoverProgress?> = _progress.asStateFlow()
    private var job: Job? = null

    val running: Boolean get() = job?.isActive == true

    private val prefs = app.getSharedPreferences("covers", Context.MODE_PRIVATE)

    /** Covers known to be saved (hashes of their [coverCacheKey]s), so a quick run needn't look each one up. */
    private val savedFile = java.io.File(app.filesDir, "covers-saved.txt")

    /**
     * On start: when the setting is on, the phone is on an unmetered network (Wi-Fi, say),
     * and the last check was over 12 hours ago. Waits a little first, so the screens get the
     * cache to themselves while they open, and skips covers it already knows are saved.
     */
    fun runIfWanted() {
        if (!app.settings.saveCovers.value || app.settings.server.value == null) return
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (cm.isActiveNetworkMetered) return
        if (System.currentTimeMillis() - prefs.getLong("checked_at", 0) < 12 * 60 * 60 * 1000L) return
        if (running) return
        job = app.scope.launch { delay(30_000); run(thorough = false) }
    }

    /** From Settings: looks every cover up in the cache. */
    fun start() {
        if (running) return
        job = app.scope.launch { run(thorough = true) }
    }

    /** Forgets which covers are saved (on signing out, or when the cache is cleared). */
    fun forget() {
        stop()
        runCatching { savedFile.delete() }
        prefs.edit().clear().apply()
    }

    private fun hash(url: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    fun stop() {
        job?.cancel()
        job = null
        _progress.value = _progress.value?.copy(running = false)
    }

    private suspend fun run(thorough: Boolean) {
        val api = app.api ?: return
        val server = app.settings.server.value ?: return
        _progress.value = CoverProgress(0, 0, 0, 0, running = true)
        try {
            // Every album, a page at a time, and every artist.
            val ids = LinkedHashSet<String>()
            var offset = 0
            while (true) {
                val page = api.albumList(com.floe.app.api.AlbumList.BY_NAME, 500, offset)
                page.mapNotNullTo(ids) { it.coverArt }
                _progress.value = CoverProgress(0, ids.size * 2, 0, 0, running = true)
                if (page.size < 500) break
                offset += 500
            }
            runCatching { api.artists() }.getOrDefault(emptyList()).mapNotNullTo(ids) { it.coverArt }
            // Monochrome's covers are kept as well as the server's, for the albums and artists
            // it has shown on the phone, so those show at once and offline too.
            val mono = if (app.settings.monochrome.value && app.settings.monochromeCache.value) {
                runCatching {
                    com.floe.app.api.Monochrome.cachedAlbums().mapNotNull { it.coverArt } +
                        com.floe.app.api.Monochrome.cachedArtists().mapNotNull { it.coverArt }
                }.getOrDefault(emptyList())
            } else emptyList()
            val urls = ids.flatMap { listOf(server.coverUrl(it, COVER_SMALL), server.coverUrl(it, COVER_LARGE)) } +
                mono.filter { it.startsWith("https://") }.distinct() +
                app.artwork.overrides.value.values.distinct()
            val loader = app.imageLoader
            val disk = loader.diskCache
            val known: MutableSet<String> = java.util.Collections.synchronizedSet(
                if (thorough) HashSet() else withContext(Dispatchers.IO) { runCatching { savedFile.readLines().toHashSet() }.getOrDefault(HashSet()) },
            )
            var done = 0
            var fetched = 0
            var failed = 0
            fun report() { _progress.value = CoverProgress(done, urls.size, fetched, failed, running = true) }
            report()
            val gate = Semaphore(4)
            coroutineScope {
                urls.chunked(200).forEach { chunk ->
                    chunk.map { url ->
                        async {
                            gate.withPermit {
                                val key = coverCacheKey(url)
                                val h = hash(key)
                                if (h !in known) {
                                    // A cover saved under its old name is moved over by the loader below, not fetched.
                                    val have = withContext(Dispatchers.IO) { disk?.openSnapshot(key)?.use { true } ?: false }
                                    if (have) {
                                        known += h
                                    } else {
                                        val request = ImageRequest.Builder(app)
                                            .data(url)
                                            .size(64) // Only the file is wanted; decode it small.
                                            .memoryCachePolicy(CachePolicy.DISABLED)
                                            .build()
                                        if (loader.execute(request) is ErrorResult) failed++ else { fetched++; known += h }
                                    }
                                }
                                done++
                                if (done % 20 == 0) report()
                            }
                        }
                    }.awaitAll()
                }
            }
            withContext(Dispatchers.IO) { runCatching { savedFile.writeText(synchronized(known) { known.joinToString("\n") }) } }
            prefs.edit().putLong("checked_at", System.currentTimeMillis()).apply()
            _progress.value = CoverProgress(done, urls.size, fetched, failed, running = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _progress.value = (_progress.value ?: CoverProgress(0, 0, 0, 0, false)).copy(running = false, problem = e.message ?: "Couldn't save the covers.")
        }
    }
}
