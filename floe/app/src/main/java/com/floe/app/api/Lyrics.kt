package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One line of a song's words; [startMs] is when it's sung, for synced lyrics. */
data class LyricLine(val startMs: Long?, val text: String)

/** A song's words, and where they came from ("your server" or "LRCLIB"). */
data class Lyrics(val lines: List<LyricLine>, val source: String, val instrumental: Boolean = false) {
    /** No words at all, as some files' tags have: as good as none. */
    val blank: Boolean get() = !instrumental && lines.all { it.text.isBlank() }

    val synced: Boolean get() = lines.isNotEmpty() && lines.all { it.startMs != null }

    /** The line being sung at [positionMs], or -1 before the first. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var at = -1
        for (i in lines.indices) { if (lines[i].startMs!! <= positionMs) at = i else break }
        return at
    }
}

object LyricsSources {
    const val SERVER = "your server"
    const val LRCLIB = "LRCLIB"
    const val LYRICS_OVH = "lyrics.ovh"

    /**
     * Where lookups run side by side. Not tied to the one asking: a lookup no longer needed is
     * left to finish (or time out) on its own, rather than holding up the answer.
     */
    private val io = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    /** Sent to LRCLIB, which asks apps to name themselves. */
    var userAgent = "Floe (Android music player)"

    /**
     * OpenSubsonic's getLyricsBySongId answer. Prefers synced lyrics; each structured
     * lyric's "offset" (in ms) is applied to its lines.
     */
    fun openSubsonic(response: JSONObject): Lyrics? {
        val all = response.optJSONObject("lyricsList").list("structuredLyrics")
        val best = all.firstOrNull { it.optBoolean("synced") && it.list("line").isNotEmpty() }
            ?: all.firstOrNull { it.list("line").isNotEmpty() }
            ?: return null
        val synced = best.optBoolean("synced")
        val offset = best.optLong("offset", 0L)
        val lines = best.list("line").map { l ->
            LyricLine(if (synced && l.has("start")) (l.optLong("start") - offset).coerceAtLeast(0) else null, l.optString("value"))
        }
        return Lyrics(lines, SERVER)
    }

    /** The classic getLyrics answer: plain text, or nothing. */
    fun classic(response: JSONObject): Lyrics? {
        val text = response.optJSONObject("lyrics")?.optString("value").orEmpty()
        if (text.isBlank()) return null
        return Lyrics(plain(text), SERVER)
    }

    /** LRCLIB's /api/get answer. */
    fun lrclib(body: String): Lyrics? {
        val o = JSONObject(body)
        if (o.optBoolean("instrumental")) return Lyrics(emptyList(), LRCLIB, instrumental = true)
        o.str("syncedLyrics")?.let { lrc -> lrc(lrc).takeIf { it.isNotEmpty() }?.let { return Lyrics(it, LRCLIB) } }
        o.str("plainLyrics")?.takeIf { it.isNotBlank() }?.let { return Lyrics(plain(it), LRCLIB) }
        return null
    }

    fun plain(text: String): List<LyricLine> =
        text.replace("\r\n", "\n").trim().split('\n').map { LyricLine(null, it.trim()) }

    private val stamp = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    /** Lines of an LRC file, "[mm:ss.xx] words"; a line with several stamps is sung several times. */
    fun lrc(text: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in text.replace("\r\n", "\n").split('\n')) {
            val stamps = mutableListOf<Long>()
            var rest = raw.trim()
            while (true) {
                val m = stamp.find(rest) ?: break
                val (min, sec, frac) = m.destructured
                val fracMs = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.toLong() }
                stamps += min.toLong() * 60_000 + sec.toLong() * 1_000 + fracMs
                rest = rest.substring(m.range.last + 1).trimStart()
            }
            stamps.forEach { out += LyricLine(it, rest) }
        }
        return out.sortedBy { it.startMs }
    }

    /** The server's lyrics for [song]: OpenSubsonic's synced ones if it has them, else the classic call. */
    suspend fun fromServer(api: Subsonic, song: Song): Lyrics? {
        runCatching { openSubsonic(api.call("getLyricsBySongId", "id" to song.id)) }.getOrNull()?.let { return it }
        if (song.artist.isBlank()) return null
        return runCatching { classic(api.call("getLyrics", "artist" to song.artist, "title" to song.title)) }.getOrNull()
    }

    /**
     * The names to look a song up by: as tagged, then without what tagging adds ("(2004 Remaster)",
     * "- Live", "(feat. Someone)") and with only the first of several artists.
     */
    fun lookups(artist: String, title: String): List<Pair<String, String>> {
        val bare = bareTitle(title)
        val first = artist.split(Regex("""\s*(,|;|/|&|\bfeat\.?|\bft\.?|\bfeaturing\b|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull { it.isNotBlank() }?.trim() ?: artist
        return listOf(artist to title, artist to bare, first to title, first to bare).distinct()
    }

    /** [title] without what tagging adds: "(2004 Remaster)", "- Live", "(feat. Someone)". */
    fun bareTitle(title: String): String {
        var t = title
        for (r in ADDED) t = t.replace(r, "")
        return t.trim().ifEmpty { title }
    }

    /** What [bareTitle] takes off. Made once: an artist's page asks about every song of theirs. */
    private val ADDED = listOf(
        Regex("""\s*[\[(][^\])]*\b(remaster(ed)?|remix|mix|live|version|edit|mono|stereo|demo|bonus|deluxe|feat\.?|ft\.?|featuring|explicit|clean|acoustic|instrumental|radio)\b[^\])]*[\])]""", RegexOption.IGNORE_CASE),
        Regex("""\s+-\s+.*\b(remaster(ed)?|remix|mix|live|version|edit|mono|stereo|demo|bonus|single)\b.*$""", RegexOption.IGNORE_CASE),
        Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE),
    )

    /**
     * LRCLIB, a free lyrics database with timed lyrics for most songs: only the artist, title,
     * album and length are sent. Timed lyrics win over plain ones. Those of a version whose length is
     * far from ours would be out of time, so only its words are used, and only if nothing's nearer.
     * [onMissed] is told when it couldn't be asked, so finding nothing doesn't mean there's nothing.
     */
    suspend fun fromLrclib(song: Song, onMissed: () -> Unit = {}): Lyrics? = withContext(Dispatchers.IO) {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val near = { o: JSONObject -> song.duration <= 0 || kotlin.math.abs(o.optDouble("duration", 0.0) - song.duration) <= 8 }
        var plainFound: Lyrics? = null
        val others = mutableListOf<JSONObject>()
        // Asked twice before giving up: a hiccup shouldn't cost a song its lyrics.
        suspend fun ask(address: String): String? {
            repeat(2) { go ->
                try {
                    return get(address)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (go == 0) kotlinx.coroutines.delay(700)
                }
            }
            onMissed()
            return null
        }
        fun consider(o: JSONObject): Lyrics? {
            val l = lrclib(o.toString()) ?: return null
            if (l.synced || l.instrumental) return l
            if (plainFound == null) plainFound = l
            return null
        }
        // The exact match first: one call, and it's how LRCLIB is meant to be asked.
        val exact = buildString {
            append("https://lrclib.net/api/get?artist_name=${enc(song.artist)}&track_name=${enc(song.title)}")
            if (song.album.isNotBlank()) append("&album_name=${enc(song.album)}")
            if (song.duration > 0) append("&duration=${song.duration}")
        }
        // The exact match and every search go out at once: a song LRCLIB doesn't have is then
        // known about as soon as the slowest answers, rather than after each in turn. The exact
        // match still wins, then the searches in order: by each way of naming the song, and
        // lastly by its words in any field.
        val searches = lookups(song.artist, song.title).map { (a, t) -> "https://lrclib.net/api/search?artist_name=${enc(a)}&track_name=${enc(t)}" } +
            lookups(song.artist, song.title).last().let { (a, t) -> "https://lrclib.net/api/search?q=${enc("$a $t")}" }
        run {
            val exactAsk = io.async { ask(exact) }
            val asks = searches.map { address -> io.async { ask(address) } }
            exactAsk.await()?.let { runCatching { consider(JSONObject(it)) }.getOrNull() }?.let { asks.forEach { a -> a.cancel() }; return@withContext it }
            for (search in asks) {
                val found = search.await() ?: continue
                val arr = runCatching { org.json.JSONArray(found) }.getOrNull() ?: continue
                val (close, far) = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.partition(near)
                others += far
                val candidates = close
                    .sortedWith(compareBy({ if (it.str("syncedLyrics") != null) 0 else 1 }, { if (song.duration > 0) kotlin.math.abs(it.optDouble("duration", 0.0) - song.duration) else 0.0 }))
                for (c in candidates) consider(c)?.let { asks.forEach { a -> a.cancel() }; return@withContext it }
            }
            plainFound ?: otherVersion(others, song)
        }
    }

    /**
     * The words from another version of [song] among LRCLIB's answers [found], the nearest in length:
     * the same title by the same artist, so the same words, but without their times.
     */
    fun otherVersion(found: List<JSONObject>, song: Song): Lyrics? {
        val title = MusicBrainz.plain(bareTitle(song.title))
        val artists = lookups(song.artist, song.title).map { MusicBrainz.plain(it.first) }.filter { it.isNotEmpty() }
        if (title.isEmpty() || artists.isEmpty()) return null
        return found
            .filter { o ->
                val by = MusicBrainz.plain(o.optString("artistName"))
                MusicBrainz.plain(bareTitle(o.optString("trackName"))) == title && artists.any { " $by ".contains(" $it ") }
            }
            .sortedBy { kotlin.math.abs(it.optDouble("duration", 0.0) - song.duration) }
            .firstNotNullOfOrNull { o -> lrclib(o.toString())?.takeIf { !it.instrumental && it.lines.isNotEmpty() } }
            ?.let { l -> l.copy(lines = l.lines.map { LyricLine(null, it.text) }) }
    }

    /** lyrics.ovh, plain words only: a last try when LRCLIB has nothing. */
    suspend fun fromLyricsOvh(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        // Every way of naming it at once; the first that has words, in order, wins.
        run {
            val asks = lookups(song.artist, song.title).map { (a, t) ->
                io.async {
                    val body = runCatching { get("https://api.lyrics.ovh/v1/${enc(a)}/${enc(t)}") }.getOrNull()
                    body?.let { runCatching { JSONObject(it).optString("lyrics") }.getOrNull() }.orEmpty()
                }
            }
            for (ask in asks) {
                val text = ask.await()
                if (text.isNotBlank()) { asks.forEach { it.cancel() }; return@withContext Lyrics(plain(text), LYRICS_OVH) }
            }
            null
        }
    }

    /** The body, or null for "not found". */
    private fun get(address: String): String? {
        val conn = URL(address).openConnection() as HttpURLConnection
        // Short enough that a source that's down doesn't hold the lyrics card up for long.
        conn.connectTimeout = 6_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw IOException("${URL(address).host} answered $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
