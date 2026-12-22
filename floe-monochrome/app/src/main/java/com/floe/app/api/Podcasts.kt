package com.floe.app.api

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A podcast: its feed, and what the directory or the feed says of it. [id] is made from the feed's address. */
data class Show(
    val id: String,
    val feed: String,
    val title: String,
    val author: String,
    val artwork: String?,
    val description: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("feed", feed).put("title", title).put("author", author)
        .put("artwork", artwork ?: "").put("description", description)

    companion object {
        fun from(o: JSONObject) = Show(
            o.optString("id"), o.optString("feed"), o.optString("title"), o.optString("author"),
            o.optString("artwork").ifEmpty { null }, o.optString("description"),
        )
    }
}

/** One of a [Show]'s episodes. [published] is ms since 1970 (0 when the feed doesn't say). */
data class Episode(
    val guid: String,
    val title: String,
    val published: Long,
    val seconds: Int,
    val description: String,
    val audio: String,
    val artwork: String?,
    /** The file that lists its chapters (`podcast:chapters`), where the feed names one. */
    val chaptersUrl: String? = null,
    /** Its chapters, where the feed itself lists them (Podlove's `psc:chapters`). */
    val chapters: List<EpisodeChapter> = emptyList(),
)

/** A show's feed as read: the show (with what the feed says of it) and its episodes, newest first. */
data class ShowFeed(val show: Show, val episodes: List<Episode>)

/**
 * Podcasts. Shows are found in Apple's public podcast directory (no account or key: only what you
 * search for is sent), and their episodes come from each show's own feed, straight from whoever
 * hosts it, so no one else sees what you listen to.
 *
 * In the player an episode is a song whose id is [PREFIX] + the show's id + "/" + its audio
 * address (encoded), its album id [PREFIX] + the show's id: it streams from its own address and
 * stays out of scrobbles, your stats, lyrics, likes and radio, as audiobooks do.
 */
object Podcasts {
    const val PREFIX = "pod:"
    /** The most episodes of a show kept from its feed. */
    private const val MOST = 300

    fun isEpisode(id: String?): Boolean = id?.startsWith(PREFIX) == true

    /** The show an episode's song id, or a show's album id, belongs to. */
    fun showOf(id: String): String = id.removePrefix(PREFIX).substringBefore('/')

    /** Where an episode's song plays from. */
    fun streamUrl(songId: String): String =
        String(Base64.decode(songId.removePrefix(PREFIX).substringAfter('/'), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))

    fun idOf(feed: String): String =
        MessageDigest.getInstance("SHA-1").digest(feed.trim().toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    /** [episode] of [show] as a song for the player. */
    fun song(show: Show, episode: Episode): Song = Song(
        id = PREFIX + show.id + "/" + Base64.encodeToString(episode.audio.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
        title = episode.title,
        artist = show.title,
        album = show.title,
        albumId = PREFIX + show.id,
        coverArt = episode.artwork ?: show.artwork,
        duration = episode.seconds,
    )

    /** Shows matching [words]. */
    suspend fun search(words: String): List<Show> {
        val body = get("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=40&term=" + URLEncoder.encode(words, "UTF-8"))
        return directoryShows(body)
    }

    /** The most listened-to shows in [country] (two letters, "us"), optionally in Apple's genre [genre]. */
    suspend fun top(country: String, genre: Int? = null): List<Show> {
        val cc = country.lowercase().ifBlank { "us" }
        val body = get("https://itunes.apple.com/$cc/rss/toppodcasts/limit=50" + (genre?.let { "/genre=$it" } ?: "") + "/json")
        val entries = JSONObject(body).optJSONObject("feed")?.optJSONArray("entry") ?: return emptyList()
        val ids = (0 until entries.length()).mapNotNull {
            entries.optJSONObject(it)?.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")?.takeIf { s -> s.isNotBlank() }
        }
        if (ids.isEmpty()) return emptyList()
        // The chart doesn't give feeds: one lookup gives them all, in the chart's order.
        val found = directoryShows(get("https://itunes.apple.com/lookup?entity=podcast&id=" + ids.joinToString(",")))
        return found
    }

    private fun directoryShows(body: String): List<Show> {
        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val r = results.optJSONObject(i) ?: return@mapNotNull null
            val feed = r.optString("feedUrl").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            Show(
                id = idOf(feed),
                feed = feed,
                title = r.optString("collectionName").ifBlank { r.optString("trackName") },
                author = r.optString("artistName"),
                artwork = r.optString("artworkUrl600").ifBlank { r.optString("artworkUrl100") }.ifBlank { null },
            )
        }.distinctBy { it.id }
    }

    /** Reads [show]'s feed: what it says of the show, and its newest [MOST] episodes, newest first. */
    suspend fun feed(show: Show): ShowFeed = withContext(Dispatchers.IO) {
        val conn = open(show.feed)
        try {
            if (conn.responseCode !in 200..299) throw IOException("The show's feed answered ${conn.responseCode}")
            conn.inputStream.use { parse(show, it) }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(show: Show, input: java.io.InputStream): ShowFeed {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(input, null)
        var title = show.title
        var author = show.author
        var artwork = show.artwork
        var about = show.description
        val episodes = ArrayList<Episode>()
        // Inside an <item>: what's been read of it so far.
        var inItem = false
        var inImage = false
        val item = HashMap<String, String>()
        val chapters = ArrayList<EpisodeChapter>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    val ns = parser.namespace.orEmpty()
                    val itunes = ns.contains("itunes")
                    when {
                        name == "item" -> { inItem = true; item.clear(); chapters.clear() }
                        name == "image" && !itunes -> inImage = true
                        name == "enclosure" && inItem -> {
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            val url = parser.getAttributeValue(null, "url").orEmpty()
                            if (url.isNotBlank() && (type.isEmpty() || type.startsWith("audio") || type.startsWith("video")) && "audio" !in item) item["audio"] = url
                        }
                        name == "image" && itunes -> {
                            val href = parser.getAttributeValue(null, "href")?.takeIf { it.isNotBlank() }
                            if (inItem) { if (href != null) item["image"] = href } else if (href != null) artwork = href
                        }
                        name == "chapters" && inItem -> parser.getAttributeValue(null, "url")?.takeIf { it.startsWith("http") }?.let { item["chapters"] = it }
                        name == "chapter" && inItem -> parser.getAttributeValue(null, "start")?.let { start ->
                            chapters += EpisodeChapter(Chapters.time(start), parser.getAttributeValue(null, "title").orEmpty().trim())
                        }
                        name == "url" && inImage && !inItem -> parser.nextText().trim().takeIf { it.startsWith("http") }?.let { if (artwork == null) artwork = it }
                        inItem && name == "title" && ns.isEmpty() -> item["title"] = parser.nextText().trim()
                        inItem && name == "guid" -> item["guid"] = parser.nextText().trim()
                        inItem && name == "pubDate" -> item["date"] = parser.nextText().trim()
                        inItem && name == "duration" && itunes -> item["duration"] = parser.nextText().trim()
                        inItem && name == "encoded" -> item["content"] = parser.nextText()
                        inItem && name == "description" && ns.isEmpty() -> item["description"] = parser.nextText()
                        inItem && name == "summary" && itunes -> item.putIfAbsent("summary", parser.nextText())
                        !inItem && name == "title" && ns.isEmpty() && !inImage -> parser.nextText().trim().takeIf { it.isNotBlank() }?.let { title = it }
                        !inItem && name == "author" && itunes -> parser.nextText().trim().takeIf { it.isNotBlank() }?.let { author = it }
                        !inItem && name == "description" && ns.isEmpty() -> parser.nextText().takeIf { it.isNotBlank() }?.let { about = plain(it) }
                        !inItem && name == "summary" && itunes && about.isBlank() -> about = plain(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> when {
                    parser.name == "image" && parser.namespace.isNullOrEmpty() -> inImage = false
                    parser.name == "item" -> {
                        inItem = false
                        val audio = item["audio"]
                        if (audio != null && episodes.size < MOST) episodes += Episode(
                            guid = item["guid"]?.ifBlank { null } ?: audio,
                            title = item["title"].orEmpty().ifBlank { "Episode" },
                            published = date(item["date"].orEmpty()),
                            seconds = Audiobooks.seconds(item["duration"].orEmpty()),
                            description = plain(item["content"] ?: item["description"] ?: item["summary"] ?: ""),
                            audio = audio,
                            artwork = item["image"],
                            chaptersUrl = item["chapters"],
                            chapters = chapters.toList(),
                        )
                    }
                }
            }
        }
        return ShowFeed(show.copy(title = title, author = author, artwork = artwork, description = about), episodes.sortedByDescending { it.published })
    }

    /** An RSS date ("Tue, 15 Dec 2026 09:00:00 GMT") in ms, or 0. */
    private fun date(s: String): Long = runCatching {
        ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    }.recoverCatching {
        // Some feeds write the day without a leading zero, or no day name, or "EST" for the zone.
        val tidy = s.trim().replace(Regex("^[A-Za-z]{3},\\s*"), "").replace(Regex("\\s+"), " ")
        java.text.SimpleDateFormat("d MMM yyyy HH:mm:ss Z", Locale.ENGLISH).parse(tidy)!!.time
    }.recoverCatching {
        java.text.SimpleDateFormat("d MMM yyyy HH:mm:ss z", Locale.ENGLISH).parse(s.trim().replace(Regex("^[A-Za-z]{3},\\s*"), ""))!!.time
    }.getOrDefault(0L)

    /** Show notes as plain text, paragraphs kept. */
    fun plain(html: String): String =
        android.text.Html.fromHtml(html.trim(), android.text.Html.FROM_HTML_MODE_COMPACT).toString()
            .replace('\uFFFC', ' ').replace(Regex("\n{3,}"), "\n\n").trim()

    /** What's at [address], as text. */
    suspend fun text(address: String): String = get(address)

    /** Opens [address] following its redirects; [range] asks for part of it ("bytes=0-99"). */
    internal fun open(address: String, range: String? = null): HttpURLConnection {
        // Feeds and their tracking prefixes redirect, sometimes from https to http and back:
        // followed by hand, as Java won't across the two.
        var url = URL(address)
        repeat(6) {
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
            range?.let { conn.setRequestProperty("Range", it) }
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: return conn
                conn.disconnect()
                url = URL(url, next)
            } else return conn
        }
        throw IOException("The show's feed redirects too many times")
    }

    private suspend fun get(address: String): String = withContext(Dispatchers.IO) {
        val conn = open(address)
        try {
            if (conn.responseCode !in 200..299) throw IOException("Apple's podcast directory answered ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
