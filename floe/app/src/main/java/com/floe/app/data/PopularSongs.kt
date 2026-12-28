package com.floe.app.data

import com.floe.app.api.Artist
import com.floe.app.api.ArtistInfo
import com.floe.app.api.GlobalCounts
import com.floe.app.api.LyricsSources
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** What an artist's page shows besides the artist and their albums, filled in as it comes. */
data class ArtistExtras(
    val popular: List<Song> = emptyList(),
    val similar: List<Artist> = emptyList(),
    val info: ArtistInfo? = null,
    val counts: GlobalCounts? = null,
)

/** An artist's Popular: the songs in order, and how often they're played, if that's known. */
data class Popular(val songs: List<Song>, val counts: GlobalCounts?)

/** Works out an artist's Popular without waiting for anything slow it can do without. */
object PopularSongs {
    const val SHOWN = 10

    fun key(s: Song) = PlayCounts.key(s.title).ifEmpty { s.id }

    /**
     * Each song once, [top] ones first: of several versions the plain one ("Song", not "Song (2004
     * Remaster)"), then the oldest. Which version doesn't depend on whether [top] has come yet.
     */
    fun pool(top: List<Song>, all: List<Song>): List<Song> =
        (top + all).distinctBy { it.id }.groupBy(::key).values.map { same ->
            same.minWith(compareBy({ if (LyricsSources.bareTitle(it.title) == it.title) 0 else 1 }, { it.year ?: 9999 }, { it.id }))
        }

    /** The most played of [pool] first; then [top]'s, then, if that's not enough, by [GlobalCounts.order]. */
    fun rank(pool: List<Song>, top: List<Song>, counts: GlobalCounts?): List<Song> {
        if (counts == null) return top.take(SHOWN)
        val counted = pool.filter { it.id in counts.songs }.sortedByDescending { counts.songs[it.id] }
        if (counted.isEmpty() && counts.order.isEmpty()) return top.take(SHOWN)
        val ordered = pool.filter { it.id in counts.order }.sortedByDescending { counts.order[it.id] }
        return (counted + top + ordered).distinctBy(::key).take(SHOWN)
    }

    /**
     * Finds Popular and hands it to [show]: first the server's own list ([top], which it may have
     * to look up on the internet), then, once, the settled one. With [weigh] on that's every song
     * of theirs ([all], quick to list) by [counts]; when enough of them are known it doesn't wait
     * for [top] at all. [top] and [all] give null when they fail; when both do, nothing settles.
     */
    suspend fun find(
        weigh: Boolean,
        top: suspend () -> List<Song>?,
        all: suspend () -> List<Song>?,
        counts: suspend (List<Song>) -> GlobalCounts?,
        show: suspend (Popular, settled: Boolean) -> Unit,
    ) = coroutineScope {
        var settled = false
        val theirs = async { top() }
        if (!weigh) {
            theirs.await()?.let { show(Popular(it.take(SHOWN), null), true) }
            return@coroutineScope
        }
        launch {
            val songs = theirs.await()
            if (!songs.isNullOrEmpty() && !settled) show(Popular(songs.take(SHOWN), null), false)
        }
        val own = all()
        if (!own.isNullOrEmpty()) {
            val pool = withContext(Dispatchers.Default) { pool(emptyList(), own) }
            val known = counts(pool)
            if (known != null && pool.count { it.id in known.songs } >= SHOWN) {
                settled = true
                show(Popular(withContext(Dispatchers.Default) { rank(pool, emptyList(), known) }, known), true)
                return@coroutineScope
            }
        }
        val songs = theirs.await()
        if (songs == null && own == null) return@coroutineScope
        val pool = withContext(Dispatchers.Default) { pool(songs.orEmpty(), own.orEmpty()) }
        val known = if (pool.isEmpty()) null else counts(pool)
        settled = true
        show(Popular(withContext(Dispatchers.Default) { rank(pool, songs.orEmpty(), known) }, known), true)
    }

    /** [block]'s answer, or null when it fails; leaving the page still stops it. */
    suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

/**
 * Artists' Popular as last worked out, so it's there the moment their page opens again: the last
 * few artists in memory, everyone's songs and plays in files in [dir].
 */
class PopularStore(private val dir: File) {
    private val memory = object : LinkedHashMap<String, ArtistExtras>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtistExtras>?) = size > 40
    }

    private fun file(key: String) =
        File(dir, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".json")

    fun now(key: String): ArtistExtras? = synchronized(memory) { memory[key] }
    fun keep(key: String, extras: ArtistExtras) { synchronized(memory) { memory[key] = extras } }

    /** What's in the files for [key], and when it was put there; null if nothing is. */
    fun read(key: String): Pair<Popular, Long>? = runCatching {
        val o = JSONObject(file(key).readText())
        val a = o.getJSONArray("songs")
        val songs = (0 until a.length()).map { Song.from(a.getJSONObject(it)) }
        Popular(songs, o.optJSONObject("counts")?.let(GlobalCounts::from)) to o.optLong("at")
    }.getOrNull()

    fun write(key: String, popular: Popular) {
        runCatching {
            dir.mkdirs()
            val shown = popular.songs.map { it.id }.toSet()
            val o = JSONObject().put("at", System.currentTimeMillis())
                .put("songs", JSONArray().apply { popular.songs.forEach { put(it.toJson()) } })
            // Only the plays of the songs shown: the rest are GlobalCountsStore's.
            popular.counts?.let { o.put("counts", it.copy(songs = it.songs.filterKeys { k -> k in shown }, order = emptyMap()).toJson()) }
            val f = file(key)
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun forget() {
        synchronized(memory) { memory.clear() }
        runCatching { dir.deleteRecursively() }
    }
}
