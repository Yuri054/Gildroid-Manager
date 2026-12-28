package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * How often songs are streamed on Spotify, from kworb.net, which lists every artist's songs by
 * Spotify's own totals (Spotify gives them to no app). Its pages go by the artist's Spotify id:
 * the 3,000 or so biggest are in its own lists, the rest are found through MusicBrainz's links.
 * Names are shared, so a page only counts when songs on it are ones you have by the artist.
 */
object Kworb {
    /** An artist in its lists; [listeners] a month, for the 2,500 with the most. */
    data class Listed(val id: String, val name: String, val listeners: Long?)

    /** An artist's page: all their streams, and each song's by [PlayCounts.key]. */
    class Page(val streams: Long?, val songs: Map<String, Long>)

    class Found(val spotifyId: String, val counts: GlobalCounts)

    private const val SITE = "https://kworb.net/spotify"
    private const val LIST_KEPT_MS = 7L * 24 * 60 * 60 * 1000
    private const val PAGE_KEPT_MS = 60L * 60 * 1000
    private val ROW = Regex("<tr[^>]*>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL)
    private val CELL = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL)
    private val TAG = Regex("<[^>]+>")
    private val ARTIST = Regex("artist/(\\w+)_songs\\.html")
    private val CODE = Regex("&#(\\d+);")

    private val gate = Mutex()
    @Volatile private var lists: Pair<Long, Map<String, List<Listed>>>? = null
    /** The last few pages read: the same one is asked about again once more of the songs are known. */
    private val pages = object : LinkedHashMap<String, Pair<Long, Page>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, Page>>?) = size > 8
    }

    /** A name to match by: "Florence + The Machine" is "Florence and the Machine", "The Doors" is "Doors". */
    fun name(s: String): String =
        MusicBrainz.plain(s.replace("&", " and ").replace("+", " and ")).trim().removePrefix("the ").replace(" ", "")

    private fun text(html: String) = html.replace(TAG, "")
        .replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&apos;", "'")
        .replace(CODE) { m -> m.groupValues[1].toIntOrNull()?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }.orEmpty() }
        .replace("&amp;", "&").trim()

    private fun number(s: String) = s.replace(",", "").toLongOrNull()

    /** artists.html (by streams) and listeners.html (by monthly listeners) as one list. */
    fun parseLists(artists: String, listeners: String): List<Listed> {
        val all = LinkedHashMap<String, Listed>()
        fun read(html: String, monthly: Boolean) = ROW.findAll(html).forEach { row ->
            val id = ARTIST.find(row.value)?.groupValues?.get(1) ?: return@forEach
            val cells = CELL.findAll(row.value).map { text(it.groupValues[1]) }.toList()
            // By listeners there's a rank first: "1, Justin Bieber, 135,282,817, …".
            val at = if (monthly) 1 else 0
            val name = cells.getOrNull(at)?.ifEmpty { null } ?: return@forEach
            all[id] = Listed(id, name, if (monthly) cells.getOrNull(at + 1)?.let(::number) else all[id]?.listeners)
        }
        read(artists, false)
        read(listeners, true)
        return all.values.toList()
    }

    fun parsePage(html: String): Page {
        var streams: Long? = null
        val songs = HashMap<String, Long>()
        for (row in ROW.findAll(html)) {
            val cells = CELL.findAll(row.value).map { it.groupValues[1] }.take(2).toList()
            if (cells.size < 2) continue
            val n = number(text(cells[1])) ?: continue
            if ("/track/" !in cells[0]) {
                if (streams == null && text(cells[0]) == "Streams") streams = n
                continue
            }
            // "* " marks one they only feature on.
            val k = PlayCounts.key(text(cells[0]).removePrefix("*").trim())
            // Of several versions, the most streamed.
            if (k.isNotEmpty() && n > (songs[k] ?: -1)) songs[k] = n
        }
        return Page(streams, songs)
    }

    /**
     * How many of [songs] (by title) are on [page], or 0 when that's too few to be sure it's the
     * same artist: found by name alone it takes two, or their only one.
     */
    fun match(page: Page, songs: List<Song>, exact: Boolean): Int {
        val titles = songs.mapTo(HashSet()) { PlayCounts.key(it.title) }.apply { remove("") }
        val hits = titles.count { it in page.songs }
        return if (hits >= (if (exact) 1 else minOf(2, titles.size)) && hits > 0) hits else 0
    }

    /**
     * The streams of [artist]'s [songs]; null when it has no page for them. An error means it
     * couldn't tell. [knownId] is the Spotify id found last time, [mbid] their MusicBrainz id,
     * [kept] where its lists are kept.
     */
    suspend fun find(artist: String, songs: List<Song>, mbid: String?, knownId: String?, kept: File): Found? = withContext(Dispatchers.IO) {
        if (songs.isEmpty()) return@withContext null
        var failure: Throwable? = null
        suspend fun best(ids: List<String>, exact: Boolean): Pair<String, Page>? = coroutineScope {
            ids.map { id -> async { runCatching { page(id) }.onFailure { failure = it }.getOrNull()?.let { id to it } } }
                .awaitAll().filterNotNull()
                .map { it to match(it.second, songs, exact) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
        }
        val listed = runCatching { listed(kept) }.onFailure { failure = it }.getOrDefault(emptyMap())
        val want = name(artist)
        val found = knownId?.let { best(listOf(it), exact = true) }
            ?: listed[want]?.takeIf { want.isNotEmpty() }?.let { l -> best(l.map { it.id }.take(4), exact = false) }
            ?: runCatching { MusicBrainz.spotifyIds(artist, mbid) }.onFailure { failure = it }.getOrNull()
                ?.let { best(it.take(4), exact = !mbid.isNullOrBlank()) }
        if (found == null) {
            failure?.let { throw it }
            return@withContext null
        }
        val (id, page) = found
        Found(
            id,
            GlobalCounts(
                listed.values.asSequence().flatten().firstOrNull { it.id == id }?.listeners,
                page.streams,
                songs.mapNotNull { s -> page.songs[PlayCounts.key(s.title)]?.let { s.id to it } }.toMap(),
                PlayCounts.KWORB,
            ),
        )
    }

    private fun page(id: String): Page? {
        synchronized(pages) { pages[id]?.takeIf { System.currentTimeMillis() - it.first < PAGE_KEPT_MS } }?.let { return it.second }
        val page = parsePage(PlayCounts.get("$SITE/artist/${id}_songs.html") ?: return null)
        // Not a page of songs: the site has changed, or something else answered.
        if (page.songs.isEmpty()) throw IOException("kworb.net sent no songs")
        synchronized(pages) { pages[id] = System.currentTimeMillis() to page }
        return page
    }

    /** Its lists by [name], looked up once a week; last week's do when it can't be reached. */
    private suspend fun listed(kept: File): Map<String, List<Listed>> = gate.withLock {
        val now = System.currentTimeMillis()
        lists?.takeIf { now - it.first < LIST_KEPT_MS }?.let { return it.second }
        fun use(at: Long, all: List<Listed>) = all.groupBy { name(it.name) }.also { lists = at to it }
        val old = runCatching { read(kept.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (old != null && now - kept.lastModified() < LIST_KEPT_MS) return use(kept.lastModified(), old)
        val new = runCatching {
            coroutineScope {
                val a = async { PlayCounts.get("$SITE/artists.html").orEmpty() }
                val l = async { PlayCounts.get("$SITE/listeners.html").orEmpty() }
                parseLists(a.await(), l.await()).ifEmpty { throw IOException("kworb.net sent no artists") }
            }
        }
        new.getOrNull()?.let { all ->
            runCatching { kept.writeText(write(all)) }
            return use(now, all)
        }
        // Tried again in an hour.
        if (old != null) return use(now - LIST_KEPT_MS + PAGE_KEPT_MS, old)
        throw new.exceptionOrNull()!!
    }

    internal fun write(all: List<Listed>) = all.joinToString("\n") { "${it.id}\t${it.listeners ?: ""}\t${it.name}" }
    internal fun read(s: String) = s.lines().mapNotNull { line ->
        val p = line.split('\t', limit = 3)
        if (p.size == 3) Listed(p[0], p[2], p[1].toLongOrNull()) else null
    }
}
