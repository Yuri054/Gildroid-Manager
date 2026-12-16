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
    private val prefs = app.getSharedPreferences("bios", Context.MODE_PRIVATE)
    private val memory = HashMap<String, Bio?>()
    /** Where lookups run, apart from whoever asked: one not needed any more just finishes on its own. */
    private val io = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    /** [serverBio] if there is one, else the best found elsewhere; null if none is anywhere. */
    suspend fun of(name: String, serverBio: String?): Bio? {
        clean(serverBio)?.let { return Bio(it, "your server") }
        if (name.isBlank()) return null
        val key = name.trim().lowercase()
        synchronized(memory) { if (memory.containsKey(key)) return memory[key] }
        stored(key)?.let { synchronized(memory) { memory[key] = it.bio }; return it.bio }
        val found = runCatching { find(name, app.settings.lastfmKey.value) }.getOrNull()
        synchronized(memory) { memory[key] = found }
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

    private suspend fun find(name: String, lastfmKey: String): Bio? = run {
        val lastfm = io.async { if (lastfmKey.isNotBlank()) runCatching { lastfm(name, lastfmKey) }.getOrNull() else null }
        val wiki = io.async { runCatching { wikipedia(name) }.getOrNull() }
        val bandcamp = io.async { runCatching { bandcamp(name) }.getOrNull() }
        lastfm.await()?.let { Bio(it, "Last.fm") }
            ?: wiki.await()?.let { Bio(it, "Wikipedia") }
            ?: bandcamp.await()?.let { Bio(it, "Bandcamp") }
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
    private suspend fun wikipedia(name: String): String? {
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
                }.getOrNull()
            }
        }
        // In order: the most specific page first.
        for (a in asks) a.await()?.let { found -> asks.forEach { it.cancel() }; return found }
        return null
    }

    /** The bio on their Bandcamp page, found by searching Bandcamp for artists by that name. */
    private suspend fun bandcamp(name: String): String? = withContext(Dispatchers.IO) {
        val search = get("https://bandcamp.com/search?item_type=b&q=" + enc(name), browser = true) ?: return@withContext null
        val want = plain(name)
        val page = Regex("""<div class="heading">\s*<a href="([^"?]+)[^"]*"[^>]*>\s*([^<]+?)\s*</a>""").findAll(search)
            .firstOrNull { plain(android.text.Html.fromHtml(it.groupValues[2], android.text.Html.FROM_HTML_MODE_COMPACT).toString()) == want }
            ?.groupValues?.get(1) ?: return@withContext null
        val body = get(page, browser = true) ?: return@withContext null
        val bio = Regex("""id="bio-text"[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: return@withContext null
        clean(html(bio))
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
fun rememberBioLoad(name: String?, serverBio: String?, ready: Boolean = true): BioLoad {
    val app = LocalFloe.current
    val load by produceState(BioLoad(false, null), name, serverBio, ready) {
        value = BioLoad(false, null)
        if (name == null || !ready) return@produceState
        value = BioLoad(true, runCatching { app.bios.of(name, serverBio) }.getOrNull())
    }
    return load
}

/** [name]'s biography; null while looking, or if there's none anywhere. */
@Composable
fun rememberBio(name: String?, serverBio: String?, ready: Boolean = true): Bio? = rememberBioLoad(name, serverBio, ready).bio
