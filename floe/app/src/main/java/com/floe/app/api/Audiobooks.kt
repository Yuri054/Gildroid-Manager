package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A free audiobook: a LibriVox recording, kept on the Internet Archive under [id]. */
data class Book(
    val id: String,
    val title: String,
    val author: String,
    /** How long it runs, as the Archive gives it ("10:17:59"), or empty. */
    val runtime: String = "",
    val description: String = "",
) {
    val cover: String get() = Audiobooks.coverUrl(id)
}

/** A chapter of a [Book]: one file of it. */
data class Chapter(val file: String, val title: String, val seconds: Int)

/** A [Book] with what's in it. */
data class BookDetail(val book: Book, val chapters: List<Chapter>, val language: String, val year: String)

/**
 * Free audiobooks: LibriVox's public-domain recordings, as the Internet Archive keeps them.
 * Anyone may stream, keep and share them. Their search answers popular-first (by downloads),
 * by subject or by words; an item's metadata lists its chapters, one MP3 each.
 *
 * In the player a chapter is a song whose id starts [PREFIX] ("book:<book id>/<file>"), its
 * album id "book:<book id>" and its cover the book's picture: Floe streams it from the Archive
 * and leaves it out of scrobbles, your stats, lyrics and likes.
 */
object Audiobooks {
    const val PREFIX = "book:"

    /** Whether [id] (a song's, an album's) is an audiobook's. */
    fun isBook(id: String?): Boolean = id?.startsWith(PREFIX) == true

    /**
     * Whether [id] is spoken word, an audiobook's chapter or a podcast's episode (played at the
     * chosen speed), or an internet radio station: kept out of scrobbles, stats, lyrics, likes and radio.
     */
    fun isSpoken(id: String?): Boolean = isBook(id) || Podcasts.isEpisode(id) || Stations.isStation(id)

    /** The book a chapter's song id or a book's album id belongs to. */
    fun bookOf(id: String): String = id.removePrefix(PREFIX).substringBefore('/')

    fun coverUrl(id: String) = "https://archive.org/services/img/$id"

    /** Where a chapter's song plays from. */
    fun streamUrl(songId: String): String {
        val rest = songId.removePrefix(PREFIX)
        val book = rest.substringBefore('/')
        val file = rest.substringAfter('/')
        return "https://archive.org/download/$book/" + file.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    /**
     * Subjects to browse by, as the Archive tags the recordings: a name to show and what to ask
     * for. Each has a few hundred books or more.
     */
    val subjects: List<Pair<String, String>> = listOf(
        "Mystery" to "subject:mystery",
        "Horror & ghost stories" to "subject:(horror OR ghost)",
        "Science fiction" to "subject:\"science fiction\"",
        "Adventure" to "subject:adventure",
        "Romance" to "subject:romance",
        "Fantasy" to "subject:fantasy",
        "Children's" to "subject:children",
        "Humour" to "subject:humor",
        "Poetry" to "subject:poetry",
        "History" to "subject:history",
        "Biography" to "subject:biography",
        "Philosophy" to "subject:philosophy",
    )

    private val lists = HashMap<String, List<Book>>()
    private val details = HashMap<String, BookDetail>()

    /**
     * Books, the most downloaded first: all of them, those of a [subject] (one of [subjects]'s
     * queries), or those whose title or author has [words]. English recordings only for now.
     */
    suspend fun books(subject: String? = null, words: String? = null, rows: Int = 30, page: Int = 1): List<Book> {
        val q = buildString {
            append("collection:librivoxaudio AND mediatype:audio AND language:(english OR eng)")
            if (subject != null) append(" AND ").append(subject)
            val w = words?.replace(Regex("[^\\p{L}\\p{N} ']"), " ")?.trim().orEmpty()
            if (w.isNotEmpty()) append(" AND (title:($w) OR creator:($w))")
        }
        val key = "$q|$rows|$page"
        synchronized(lists) { lists[key] }?.let { return it }
        val url = "https://archive.org/advancedsearch.php?q=" + enc(q) +
            listOf("identifier", "title", "creator", "runtime", "description").joinToString("") { "&fl[]=$it" } +
            "&sort[]=downloads+desc&rows=$rows&page=$page&output=json"
        val docs = JSONObject(get(url)).optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val found = (0 until docs.length()).mapNotNull { i ->
            val d = docs.optJSONObject(i) ?: return@mapNotNull null
            val id = d.optString("identifier").ifEmpty { return@mapNotNull null }
            Book(
                id = id,
                title = tidyTitle(text(d, "title")).ifEmpty { return@mapNotNull null },
                author = text(d, "creator"),
                runtime = text(d, "runtime"),
                description = plain(text(d, "description")),
            )
        }
        synchronized(lists) { lists[key] = found }
        return found
    }

    /** A book and its chapters, in order. */
    suspend fun book(id: String): BookDetail {
        synchronized(details) { details[id] }?.let { return it }
        val json = JSONObject(get("https://archive.org/metadata/" + enc(id)))
        val meta = json.optJSONObject("metadata") ?: throw IOException("The Internet Archive has no book $id")
        val files = json.optJSONArray("files")
        val all = (0 until (files?.length() ?: 0)).mapNotNull { files?.optJSONObject(it) }
        // The 64 kbps copies: plenty for speech and the least data; the originals otherwise.
        val mp3s = all.filter { it.optString("format") == "64Kbps MP3" }
            .ifEmpty { all.filter { it.optString("format").let { f -> f == "VBR MP3" || f == "128Kbps MP3" } } }
        val chapters = mp3s
            .sortedWith(compareBy<JSONObject> { it.optString("track").substringBefore('/').toIntOrNull() ?: Int.MAX_VALUE }.thenBy { natural(it.optString("name")) })
            .map { f ->
                val name = f.optString("name")
                Chapter(name, chapterTitle(f.optString("title"), name), seconds(f.optString("length")))
            }
        val detail = BookDetail(
            Book(
                id = id,
                title = tidyTitle(text(meta, "title")),
                author = text(meta, "creator"),
                runtime = text(meta, "runtime"),
                description = plain(text(meta, "description")),
            ),
            chapters,
            language = text(meta, "language"),
            year = text(meta, "date").take(4),
        )
        synchronized(details) { details[id] = detail }
        return detail
    }

    /** [detail]'s chapters as songs for the player. */
    fun songs(detail: BookDetail): List<Song> = detail.chapters.mapIndexed { i, c ->
        Song(
            id = PREFIX + detail.book.id + "/" + c.file,
            title = c.title,
            artist = detail.book.author,
            album = detail.book.title,
            albumId = PREFIX + detail.book.id,
            coverArt = detail.book.cover,
            duration = c.seconds,
            track = i + 1,
        )
    }

    /** "1:02:03", "65:06" or "3906.2" in seconds. */
    fun seconds(length: String): Int {
        if (':' in length) return length.split(':').fold(0) { a, p -> a * 60 + (p.trim().toIntOrNull() ?: 0) }
        return length.toDoubleOrNull()?.toInt() ?: 0
    }

    /** "10:17:59" as "10 hr 18 min", "45 min". */
    fun runtimeText(runtime: String): String {
        val s = seconds(runtime)
        if (s <= 0) return ""
        val h = s / 3600
        val m = (s % 3600 + 30) / 60
        return if (h > 0) "$h hr $m min" else "$m min"
    }

    // The chapter's own title less its number ("01 - A Scandal in Bohemia"), else from the file.
    private fun chapterTitle(title: String, file: String): String {
        val t = title.trim().replace(Regex("^\\d+\\s*[-–.:]\\s*"), "").trim()
        if (t.isNotEmpty()) return t
        return file.substringBeforeLast('.').replace('_', ' ')
    }

    // "Alice's Adventures in Wonderland, by Lewis Carroll" as just the title.
    private fun tidyTitle(title: String) = title.replace(Regex(",\\s+by\\s+.*$", RegexOption.IGNORE_CASE), "").trim()

    // A field that may be a string or a list of them.
    private fun text(o: JSONObject, key: String): String {
        val v = o.opt(key) ?: return ""
        return if (v is org.json.JSONArray) (0 until v.length()).joinToString(", ") { v.optString(it) } else v.toString()
    }

    // The Archive's descriptions are HTML.
    private fun plain(html: String): String = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT)
        .toString().replace(Regex("[\\u00a0\\s]+"), " ").trim()

    // File names with their numbers padded, so chapter 10 comes after 9.
    private fun natural(name: String) = name.replace(Regex("\\d+")) { it.value.padStart(6, '0') }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(address: String): String = withContext(Dispatchers.IO) {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("The Internet Archive answered $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
