package com.floe.app.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.floe.app.FloeApp
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** An artist's biography and where it came from ("your server", "Last.fm", "Wikipedia", "Bandcamp"). */
class Bio(val text: String, val source: String)

/**
 * Biographies for artists your server has none for. Many servers only have one when they're
 * set up with a Last.fm key, so even big bands come without; small ones may only have a few
 * lines on their Bandcamp page. In order: the server's, Last.fm's (with your key, if you've set
 * one), Wikipedia's opening, then the artist's Bandcamp page. Only the artist's name is sent.
 * What's found (or that nothing is) is kept on the phone for a while.
 */
class Bios(private val app: FloeApp) {
    // "bios2": a fresh start, so "none found"s kept by 1.6.17 (some only because a site didn't
    // answer) are looked up again.
    private val prefs = app.getSharedPreferences("bios2", Context.MODE_PRIVATE)
    private val memory = HashMap<String, Bio?>()
    /** Where lookups run, apart from whoever asked: one not needed any more just finishes on its own. */
    private val io = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    /** [serverBio] if there is one, else the best found elsewhere; null if none is anywhere. */
    suspend fun of(name: String, serverBio: String?, mbid: String? = null): Bio? {
        clean(serverBio)?.let { return Bio(it, "your server") }
        if (name.isBlank()) return null
        val key = name.trim().lowercase()
        synchronized(memory) { if (memory.containsKey(key)) return memory[key] }
        stored(key)?.let { synchronized(memory) { memory[key] = it.bio }; return it.bio }
        val trouble = java.util.concurrent.atomic.AtomicBoolean(false)
        val found = runCatching { find(name, app.settings.lastfmKey.value, mbid, trouble) }.getOrNull()
        synchronized(memory) { memory[key] = found }
        // "None" is only kept when every place answered: a site that didn't (no signal, say)
        // gets asked again next time rather than three days later.
        if (found == null && trouble.get()) return null
        prefs.edit().putString(key, JSONObject().apply {
            put("at", System.currentTimeMillis())
            found?.let { put("text", it.text); put("source", it.source) }
        }.toString()).apply()
        return found
    }

    private class Stored(val bio: Bio?)

    /** What was found before, while it's fresh: a month for a bio, three days for none. */
    private fun stored(key: String): Stored? = runCatching {
        val o = JSONObject(prefs.getString(key, null) ?: return null)
        val age = System.currentTimeMillis() - o.optLong("at")
        val text = o.optString("text")
        if (text.isNotEmpty()) {
            if (age < 30L * DAY) Stored(Bio(text, o.optString("source"))) else null
        } else if (age < 3L * DAY) Stored(null) else null
    }.getOrNull()

    /**
     * In order: Last.fm; the Wikipedia article MusicBrainz links them to (through Wikidata, in
     * your language or English, else any); Wikipedia by name; the Bandcamp page MusicBrainz
     * links; Bandcamp by name; and last, a line of MusicBrainz's facts about them.
     */
    private suspend fun find(name: String, lastfmKey: String, mbid: String?, trouble: java.util.concurrent.atomic.AtomicBoolean): Bio? = run {
        fun <T> Result<T>.noted(): T? = onFailure { trouble.set(true) }.getOrNull()
        val lastfm = io.async { if (lastfmKey.isNotBlank()) runCatching { lastfm(name, lastfmKey) }.noted() else null }
        val mb = io.async { runCatching { com.floe.app.api.MusicBrainz.artist(name, mbid) }.noted() }
        val linkedWiki = io.async { mb.await()?.let { a -> runCatching { linkedWikipedia(a) }.noted() } }
        val wiki = io.async { runCatching { wikipedia(name, trouble) }.noted() }
        val linkedBandcamp = io.async { mb.await()?.bandcamp?.let { url -> runCatching { get(url, browser = true)?.let { bioOf(it) } }.noted() } }
        val bandcamp = io.async { runCatching { bandcamp(name) }.noted() }
        lastfm.await()?.let { Bio(it, "Last.fm") }
            ?: linkedWiki.await()?.let { Bio(it, "Wikipedia") }
            ?: wiki.await()?.let { Bio(it, "Wikipedia") }
            ?: linkedBandcamp.await()?.let { Bio(it, "Bandcamp") }
            ?: bandcamp.await()?.let { Bio(it, "Bandcamp") }
            ?: mb.await()?.let { facts(it) }?.let { Bio(it, "MusicBrainz") }
    }

    /** The opening of the Wikipedia article MusicBrainz links [a] to, through Wikidata if it can. */
    private suspend fun linkedWikipedia(a: com.floe.app.api.MbArtist): String? = withContext(Dispatchers.IO) {
        val (lang, title) = a.wikidata?.let { q ->
            val body = get("https://www.wikidata.org/wiki/Special:EntityData/$q.json") ?: return@let null
            val links = JSONObject(body).optJSONObject("entities")?.optJSONObject(q)?.optJSONObject("sitelinks") ?: return@let null
            val wikis = links.keys().asSequence().filter { it.endsWith("wiki") && it !in NOT_LANGUAGES }.toList()
            val mine = java.util.Locale.getDefault().language + "wiki"
            val pick = listOf(mine, "enwiki").firstOrNull { it in wikis } ?: wikis.firstOrNull() ?: return@let null
            pick.removeSuffix("wiki").replace('_', '-') to (links.optJSONObject(pick)?.optString("title") ?: return@let null)
        } ?: a.wikipedia?.let { url ->
            val m = Regex("""https?://([a-z-]+)\.wikipedia\.org/wiki/(.+)""").find(url) ?: return@let null
            m.groupValues[1] to java.net.URLDecoder.decode(m.groupValues[2], "UTF-8").replace('_', ' ')
        } ?: return@withContext null
        val body = get("https://$lang.wikipedia.org/api/rest_v1/page/summary/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20"))
            ?: return@withContext null
        val o = JSONObject(body)
        if (o.optString("type") != "standard") return@withContext null
        clean(o.optString("extract"))
    }

    /** One line from what MusicBrainz knows: "Swedish early music group from Stockholm, Sweden, formed in 1989." */
    private fun facts(a: com.floe.app.api.MbArtist): String? {
        val group = a.type in setOf("Group", "Orchestra", "Choir")
        val what = a.note?.replaceFirstChar { it.uppercase() } ?: when (a.type) {
            "Group" -> "A group"; "Orchestra" -> "An orchestra"; "Choir" -> "A choir"; else -> return null
        }
        val year = { d: String? -> d?.take(4)?.takeIf { it.all(Char::isDigit) } }
        val parts = buildList {
            val where = listOfNotNull(a.area, a.country?.takeIf { it != a.area }).joinToString(", ")
            add(if (where.isNotEmpty()) "$what from $where" else what)
            year(a.begin)?.let { add((if (group) "formed in " else "born in ") + it) }
            year(a.end)?.let { add((if (group) "split up in " else "died in ") + it) }
        }
        if (parts.size == 1 && a.area == null) return null
        return clean(parts.joinToString(", ") + ".")
    }

    private suspend fun lastfm(name: String, key: String): String? = withContext(Dispatchers.IO) {
        val body = get("https://ws.audioscrobbler.com/2.0/?method=artist.getinfo&format=json&autocorrect=1&artist=${enc(name)}&api_key=${enc(key)}") ?: return@withContext null
        val o = JSONObject(body).optJSONObject("artist")?.optJSONObject("bio") ?: return@withContext null
        clean(html(o.optString("content").ifBlank { o.optString("summary") }))
    }

    /**
     * Wikipedia's opening paragraph about them: their page as a band, a musician and so on,
     * else the page of their bare name, but only one Wikipedia describes as making music.
     */
    private suspend fun wikipedia(name: String, trouble: java.util.concurrent.atomic.AtomicBoolean): String? {
        val titles = listOf("$name (band)", "$name (musician)", "$name (singer)", "$name (rapper)", "$name (group)", "$name (producer)", "$name (DJ)", "$name (composer)", name)
        val asks = titles.map { t ->
            io.async {
                runCatching {
                    val body = get("https://en.wikipedia.org/api/rest_v1/page/summary/" + URLEncoder.encode(t.replace(' ', '_'), "UTF-8").replace("+", "%20"))
                        ?: return@runCatching null
                    val o = JSONObject(body)
                    if (o.optString("type") != "standard") return@runCatching null
                    val about = o.optString("description") + " " + o.optString("extract").take(300)
                    if (!MUSIC.containsMatchIn(about)) return@runCatching null
                    o.optString("extract").trim().ifEmpty { null }
                }.onFailure { if (it !is kotlinx.coroutines.CancellationException) trouble.set(true) }.getOrNull()
            }
        }
        // In order: the most specific page first.
        for (a in asks) a.await()?.let { found -> asks.forEach { it.cancel() }; return found }
        return null
    }

    /**
     * The bio on their Bandcamp page. First their page at the usual address (the name in
     * lower case, letters and digits only: voxvulgaris.bandcamp.com), checked to be theirs by
     * the name it gives; else Bandcamp's search for artists by that name.
     */
    private suspend fun bandcamp(name: String): String? = withContext(Dispatchers.IO) {
        val want = plain(name)
        val guess = want.takeIf { it.isNotEmpty() && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }?.let { "https://$it.bandcamp.com/" }
        // A wrong guess just isn't theirs (or isn't there); only the search's failing counts as trouble.
        val direct = guess?.let { url ->
            runCatching { get(url, browser = true) }.getOrNull()?.takeIf { page -> siteName(page)?.let { n -> plain(n) } == want }
        }
        direct?.let { page -> bioOf(page)?.let { return@withContext it } }
        val search = get("https://bandcamp.com/search?item_type=b&q=" + enc(name), browser = true) ?: return@withContext null
        val page = Regex("""<div class="heading">\s*<a href="([^"?]+)[^"]*"[^>]*>\s*([^<]+?)\s*</a>""").findAll(search)
            .firstOrNull { plain(html(it.groupValues[2])) == want }
            ?.groupValues?.get(1) ?: return@withContext null
        if (direct != null && page.trimEnd('/') == guess?.trimEnd('/')) return@withContext null
        val body = get(page, browser = true) ?: return@withContext null
        bioOf(body)
    }

    /** The artist's name a Bandcamp page gives (og:site_name). */
    private fun siteName(page: String): String? =
        Regex("""<meta\s+property="og:site_name"\s+content="([^"]*)"""").find(page)?.groupValues?.get(1)?.let { n -> html(n) }

    /** The bio on a Bandcamp page, its "…" for the collapsed part left out. */
    private fun bioOf(page: String): String? {
        val bio = Regex("""id="bio-text"[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL).find(page)?.groupValues?.get(1) ?: return null
        return clean(html(bio.replace(Regex("""<span class="peekaboo-ellipsis"[^>]*>.*?</span>""", RegexOption.DOT_MATCHES_ALL), "")))
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(address: String, browser: Boolean = false): String? {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 6_000
        conn.readTimeout = 8_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", if (browser) "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36" else "Floe (Android music player)")
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) throw IOException("${conn.url.host} answered $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val DAY = 24L * 60 * 60 * 1000

        /** Wikidata's site links that aren't a language's Wikipedia. */
        private val NOT_LANGUAGES = setOf("commonswiki", "specieswiki", "metawiki", "wikidatawiki", "mediawikiwiki", "sourceswiki", "outreachwiki", "wikimaniawiki")

        /** What Wikipedia says of a page about someone who makes music. */
        private val MUSIC = Regex(
            """\b(band|musician|singer|songwriter|rapper|DJ|duo|trio|group|composer|producer|guitarist|vocalist|pianist|drummer|bassist|music|musical|recording artist|hip hop|rock|metal|punk|pop|jazz|electronic|folk|orchestra|ensemble)\b""",
            RegexOption.IGNORE_CASE,
        )

        private fun html(s: String) = android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_COMPACT).toString()

        private fun plain(s: String) = s.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")

        /** Without Last.fm's "Read more on Last.fm" and licence lines, and blank space tidied; null if nothing's left. */
        fun clean(text: String?): String? {
            if (text == null) return null
            return text
                .replace(Regex("""\s*Read more on Last\.fm\.?.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("""\s*User-contributed text is available under.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("""[ \t]+"""), " ")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
                .takeIf { it.length >= 20 }
        }
    }
}

/** A biography being looked for: [done] once the looking is over, [bio] what was found. */
class BioLoad(val done: Boolean, val bio: Bio?)

/** [name]'s biography: the server's [serverBio], else one found elsewhere. Waits until [ready]. */
@Composable
fun rememberBioLoad(name: String?, serverBio: String?, ready: Boolean = true, mbid: String? = null): BioLoad {
    val app = LocalFloe.current
    val load by produceState(BioLoad(false, null), name, serverBio, ready, mbid) {
        value = BioLoad(false, null)
        if (name == null || !ready) return@produceState
        value = BioLoad(true, runCatching { app.bios.of(name, serverBio, mbid) }.getOrNull())
    }
    return load
}

/** [name]'s biography; null while looking, or if there's none anywhere. */
@Composable
fun rememberBio(name: String?, serverBio: String?, ready: Boolean = true): Bio? = rememberBioLoad(name, serverBio, ready).bio
