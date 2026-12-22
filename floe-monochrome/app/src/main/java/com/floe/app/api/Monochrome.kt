package com.floe.app.api

import android.content.Context
import com.floe.app.data.MonochromeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Monochrome's music API (`tracks.monochrome.st`, the replacement for the retired
 * `*.monochrome.tf` instances): search, releases, artists, and direct FLAC streams for music
 * that isn't on the user's own server. A developer option
 * ([com.floe.app.data.Settings.monochrome]); Floe only asks it when that's on.
 *
 * Things found here carry `mc:` ids ([TRACK_PREFIX], [ALBUM_PREFIX], [ARTIST_PREFIX]), so a
 * screen can tell them from the server's and ask this object rather than the Subsonic API.
 * Nothing is ever sent to the user's server for them.
 *
 * Two ways in ([com.floe.app.data.Settings.monochromeAccess], set into [useApi]):
 * - "website": the catalog at `tracks.monochrome.st` and a playback session got through the
 *   same Cloudflare check as Monochrome's web player ([MonochromeSession]).
 * - "api": Monochrome's official API (docs.monochrome.st) at `conductor.monochrome.st`, with a
 *   session from the user's own session server, which holds their API key
 *   ([MonochromeKeySession]; the key itself never comes to the phone, as Monochrome's usage
 *   policy asks). Catalog under `/catalog`, streams from `/v2/play` with each one's outcome
 *   reported at `/v2/report` ([report]) and a failed source retried with `failed=` ([retryStream]),
 *   and similar artists from `/v2/discover`. A 429 is waited out as long as Retry-After says.
 */
object Monochrome {
    private const val BASE = "https://tracks.monochrome.st"
    private const val PREFIX = "mc:"
    const val TRACK_PREFIX = PREFIX + "t:"
    const val ALBUM_PREFIX = PREFIX + "al:"
    const val ARTIST_PREFIX = PREFIX + "ar:"
    internal const val CONDUCTOR = "https://conductor.monochrome.st"
    internal const val WEB_ORIGIN = "https://monochrome.st"
    internal const val TURNSTILE_SITE_KEY = "0x4AAAAAAGmew3RJQYpSCpQZ"
    internal const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 Floe"
    private const val KEEP_MS = 5 * 60_000L

    @Volatile private var sessions: MonochromeSession? = null
    @Volatile private var keySessions: MonochromeKeySession? = null

    /** Whether to use Monochrome's official API rather than the website's way (set by the app). */
    @Volatile var useApi: () -> Boolean = { false }

    /** The user's session server's address and password, for the API (set by the app). */
    @Volatile var apiServer: () -> Pair<String, String>? = { null }

    /** The API's session source, for Settings to test and show problems. */
    val keySession: MonochromeKeySession? get() = keySessions

    private fun sessionSource(): MonochromeSessions? = if (useApi()) keySessions else sessions

    /** Reports to Monochrome go out on their own, so playback never waits for them. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The API's stream links handed out, by URL: their `rid` and whether they're lossless, for [report]. */
    private val handedOut = ConcurrentHashMap<String, Handed>()

    private class Handed(val rid: String, val lossless: Boolean, val at: Long = System.currentTimeMillis())
    @Volatile private var store: MonochromeStore? = null

    /** Albums, artists and songs already seen, so a playlist can find a Monochrome song's details again. */
    private val seenSongs = ConcurrentHashMap<String, Song>()

    /** Gives the API the app context it needs to get a playback session through Turnstile. */
    fun init(context: Context, store: MonochromeStore? = null) {
        if (sessions == null) sessions = MonochromeSession(context)
        if (keySessions == null) keySessions = MonochromeKeySession(context) { apiServer() }
        this.store = store
        if (photos == null) photos = context.getSharedPreferences("monochrome-photos", Context.MODE_PRIVATE)
    }

    /** Photos found for Monochrome's artists (see [photoFor]), by Monochrome's artist id. */
    @Volatile private var photos: android.content.SharedPreferences? = null

    /** Whether the user picked a picture of their own in place of [coverArt] (set by the app). */
    @Volatile var hasPickedPhoto: (String) -> Boolean = { false }

    /**
     * A photo of the artist, as the server's artists have. Monochrome's own artist pictures are
     * TIDAL's, which for many bands is their logo (Megadeth's is), so Deezer's photo of the
     * artist with exactly that name is used where there is one. Kept on the phone; a miss is
     * asked about again after a week.
     */
    private suspend fun photoFor(raw: String, name: String): String? {
        val p = photos ?: return null
        val now = System.currentTimeMillis()
        p.getString(raw, null)?.let { line ->
            val at = line.substringBefore('|').toLongOrNull() ?: 0L
            val url = line.substringAfter('|', "")
            if (url.isNotEmpty()) return url
            if (now - at < 7L * 24 * 60 * 60 * 1000) return null
        }
        val found = runCatching { ArtworkSources.deezerArtistPhoto(name) }
        // Only a real answer is kept, so being offline doesn't count as a miss.
        found.onSuccess { p.edit().putString(raw, "$now|${it.orEmpty()}").apply() }
        return found.getOrNull()
    }

    /** [r] with Deezer's photo of the artist, unless the user picked one in place of Monochrome's. */
    private suspend fun withPhoto(raw: String, r: ArtistResult): ArtistResult {
        val a = r.detail.artist
        if (a.coverArt?.let(hasPickedPhoto) == true) return r
        val photo = photoFor(raw, a.name) ?: return r
        return r.copy(detail = ArtistDetail(a.copy(coverArt = photo), r.detail.albums))
    }

    /** [a] with Deezer's photo of them, as on their own page, unless the user picked one. */
    private suspend fun withPhoto(a: Artist): Artist {
        if (a.coverArt?.let(hasPickedPhoto) == true) return a
        return a.copy(coverArt = photoFor(rawArtist(a.id), a.name) ?: a.coverArt)
    }

    /** What a search on Monochrome found. */
    data class Results(val songs: List<Song> = emptyList(), val albums: List<Album> = emptyList(), val artists: List<Artist> = emptyList())

    /**
     * An artist's page: their details, releases, their best-known songs if Monochrome lists them,
     * and the biography its API gives.
     */
    data class ArtistResult(val detail: ArtistDetail, val topSongs: List<Song> = emptyList(), val bio: String? = null)

    private val releases = ConcurrentHashMap<String, Pair<Long, AlbumDetail>>()
    private val artists = ConcurrentHashMap<String, Pair<Long, ArtistResult>>()

    fun isId(id: String): Boolean = id.startsWith(PREFIX)
    fun isTrack(id: String): Boolean = id.startsWith(TRACK_PREFIX)
    fun isAlbum(id: String): Boolean = id.startsWith(ALBUM_PREFIX)
    fun isArtist(id: String): Boolean = id.startsWith(ARTIST_PREFIX)

    fun rawTrack(id: String): String = id.removePrefix(TRACK_PREFIX)
    fun rawAlbum(id: String): String = id.removePrefix(ALBUM_PREFIX)
    fun rawArtist(id: String): String = id.removePrefix(ARTIST_PREFIX)

    /** The Conductor play endpoint a track's stream is asked from, with the current session. */
    internal fun playApiUrl(songId: String, quality: String, session: String, failed: String? = null): String =
        "$CONDUCTOR/v2/play/${enc(rawTrack(songId))}?q=${enc(quality)}&s=${enc(session)}" +
            failed?.let { "&failed=${enc(it)}" }.orEmpty()

    /**
     * Monochrome's play endpoint's quality names. Floe's "Original" is lossless; a set
     * bitrate above 192 kbps is its "high", below that its "low".
     */
    internal fun qualityFor(bitrate: Int): String = when {
        bitrate <= 0 || bitrate >= 1000 -> "lossless"
        bitrate >= 192 -> "high"
        else -> "low"
    }

    /**
     * The returned audio URL must carry the session too when it points back at Monochrome's
     * own host (the same thing the web player does before it plays a resolved stream).
     */
    internal fun withSession(url: String, session: String): String {
        val host = runCatching { URL(url).host }.getOrNull() ?: return url
        if (host != "conductor.monochrome.st" && host != "tracks.monochrome.st") return url
        val encoded = enc(session)
        val fragmentAt = url.indexOf('#')
        val head = if (fragmentAt >= 0) url.substring(0, fragmentAt) else url
        val fragment = if (fragmentAt >= 0) url.substring(fragmentAt) else ""
        val replace = Regex("([?&])s=[^&]*")
        val base = if (replace.containsMatchIn(head)) {
            replace.replace(head) { m -> m.groupValues[1] + "s=" + encoded }
        } else {
            head + (if ('?' in head) "&" else "?") + "s=" + encoded
        }
        return base + fragment
    }

    /** Whether [url] is a Monochrome stream (for the browser User-Agent the player gives it). */
    fun isStreamUrl(url: String): Boolean = runCatching { URL(url).host }.getOrDefault("").let {
        it == "monochrome.st" || it.endsWith(".monochrome.st")
    }

    /**
     * Resolves a track (a Floe `mc:` id or Monochrome's own) to a playable audio URL.
     *
     * Both ways ask `/v2/play/{id}?q=...&s=<session>`, which answers with the audio URL. If the
     * session is rejected it is renewed once. With the website's session the URL carries the
     * session too; the API's links are short-lived and need none, and are kept with their `rid`
     * for [report]. The API also says when a quality has no source (404): a lower one is asked
     * for then. [failed] is the `rid` of a link that didn't play, so Monochrome picks another
     * source. Null when it can't be resolved (no session, no catalog entry, or the host is down).
     */
    suspend fun resolveStream(songId: String, bitrate: Int = 0, failed: String? = null): String? =
        resolve(rawTrack(songId), qualityFor(bitrate), failed)

    private suspend fun resolve(raw: String, asked: String, failed: String?): String? {
        val api = useApi()
        val manager = (if (api) keySessions else sessions) ?: return null
        if (raw.isBlank()) return null
        var quality = asked
        var session = manager.get() ?: return null
        var refreshed = false
        var busy = 0
        var attempts = 0
        while (attempts++ < 6) {
            val reply = playReply(raw, quality, session, if (api) failed else null, api)
            if (reply.code in 200..299) {
                val url = reply.url?.takeIf { it.isNotBlank() } ?: return null
                if (!api) return withSession(absolute(url), session)
                val link = absolute(url)
                reply.rid?.let { remember(link, Handed(it, reply.lossless)) }
                links["$raw@$asked"] = link to reply.expiresAtMs
                return link
            }
            when {
                reply.code == 401 && !refreshed -> {
                    refreshed = true
                    manager.invalidate()
                    session = manager.get(force = true) ?: return null
                }
                reply.code == 429 || reply.code == 503 -> {
                    // Monochrome asks clients to wait as long as it says, not to retry sooner.
                    if (++busy > 2) return null
                    val wait = if (api) reply.retryAfterSec.coerceIn(1L, 30L) else reply.retryAfterSec.coerceIn(1L, 5L)
                    delay(wait * 1000L)
                }
                api && reply.code == 404 && quality != "low" -> quality = if (quality == "lossless") "high" else "low"
                else -> return null
            }
        }
        return null
    }

    /** The API's stream links by `<track>@<quality>`, with when they run out, so a seek doesn't ask again. */
    private val links = ConcurrentHashMap<String, Pair<String, Long>>()

    /**
     * The track and quality of a play address that wasn't resolved ([unresolvedStreamUrl]), which
     * with the API is what the player is given; null for any other address.
     */
    fun unresolvedOf(url: String): Pair<String, String>? {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        if (u.host != "conductor.monochrome.st") return null
        val path = u.rawPath ?: return null
        if (!path.startsWith("/v2/play/")) return null
        val params = u.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
            it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
        }
        if ("s" in params) return null
        val raw = java.net.URLDecoder.decode(path.removePrefix("/v2/play/"), "UTF-8")
        if (raw.isBlank() || '/' in raw) return null
        return raw to (params["q"]?.takeIf { it.isNotBlank() } ?: "lossless")
    }

    /**
     * A stream link from the API for the track [raw] at [quality]: the one handed out already if
     * it has a little while left, else a new one ([fresh]: always a new one, after a 410).
     */
    suspend fun apiStream(raw: String, quality: String, fresh: Boolean = false): String? {
        val key = "$raw@$quality"
        val kept = links[key]
        if (kept != null) {
            if (!fresh && kept.second - 20_000L > System.currentTimeMillis()) return kept.first
            links.remove(key)
            handedOut.remove(kept.first)
        }
        return resolve(raw, quality, null)
    }

    private fun remember(link: String, h: Handed) {
        if (handedOut.size > 200) {
            val old = System.currentTimeMillis() - 6 * 60 * 60_000L
            handedOut.entries.removeIf { it.value.at < old }
        }
        handedOut[link] = h
    }

    /** What to tell the user when a [what] ("song", "preview") won't start, by the way Floe gets in. */
    fun cantStart(what: String): String =
        if (useApi()) "Monochrome couldn't start that $what" + (keySessions?.problem?.let { ": $it" } ?: ".")
        else "Monochrome couldn't start that $what. Its Cloudflare check may need another try."

    /** Whether [url] is a stream link the API handed out (and not reported on yet). */
    fun isApiStream(url: String): Boolean = handedOut.containsKey(url)

    /**
     * Tells Monochrome how its stream link [url] went, as its API asks of clients: whether it
     * played, how long it took to start ([ms]) and, if known, whether it was lossless. Sent once
     * per link, in the background; nothing for links the API didn't hand out.
     */
    fun report(url: String, ok: Boolean, ms: Long, lossless: Boolean? = null) {
        val h = handedOut.remove(url) ?: return
        background.launch { sendReport(h.rid, ok, ms, lossless ?: h.lossless) }
    }

    /**
     * After the API's link [failedUrl] didn't play: reports it, and asks for another source of
     * the track [raw] (`failed=<rid>`). Null when there's none.
     */
    suspend fun retryStream(raw: String, quality: String, failedUrl: String, ms: Long = 0L): String? {
        links.remove("$raw@$quality")
        val h = handedOut.remove(failedUrl) ?: return resolve(raw, quality, null)
        background.launch { sendReport(h.rid, false, ms, h.lossless) }
        return resolve(raw, quality, h.rid)
    }

    private suspend fun sendReport(rid: String, ok: Boolean, ms: Long, lossless: Boolean) {
        val session = keySessions?.get()
        val url = "$CONDUCTOR/v2/report/${enc(rid)}" + session?.let { "?s=${enc(it)}" }.orEmpty()
        val body = JSONObject().put("ok", ok).put("ms", ms.coerceAtLeast(0L)).put("lossless", lossless).toString()
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Content-Type", "text/plain")
            try {
                conn.outputStream.use { it.write(body.toByteArray()) }
                conn.responseCode
            } finally {
                conn.disconnect()
            }
        }
    }

    private class PlayReply(
        val code: Int,
        val url: String?,
        val retryAfterSec: Long = 0L,
        val rid: String? = null,
        val lossless: Boolean = false,
        val expiresAtMs: Long = 0L,
    )

    private suspend fun playReply(id: String, quality: String, session: String, failed: String?, api: Boolean): PlayReply = withContext(Dispatchers.IO) {
        val conn = URL(playApiUrl(id, quality, session, failed)).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        if (api) {
            conn.setRequestProperty("User-Agent", USER_AGENT)
        } else {
            conn.setRequestProperty("User-Agent", BROWSER_UA)
            conn.setRequestProperty("Referer", "$WEB_ORIGIN/")
        }
        try {
            val code = conn.responseCode
            if (code in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val o = runCatching { JSONObject(text) }.getOrNull()
                val got = o?.optString("url")
                PlayReply(
                    code, got?.takeIf { it.isNotBlank() },
                    rid = o?.optString("rid")?.takeIf { it.isNotBlank() },
                    lossless = o?.optBoolean("lossless") ?: false,
                    expiresAtMs = expiry(o?.opt("exp")),
                )
            } else {
                PlayReply(code, null, conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull() ?: 0L)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            PlayReply(0, null)
        } finally {
            conn.disconnect()
        }
    }

    /** When a stream link runs out: `exp` in seconds or milliseconds; five minutes when it isn't given. */
    private fun expiry(v: Any?): Long {
        val n = when (v) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull() ?: 0L
            else -> 0L
        }
        val now = System.currentTimeMillis()
        return when {
            n <= 0L -> now + 5 * 60_000L
            n > 100_000_000_000L -> n
            n > 1_000_000_000L -> n * 1000L
            else -> now + n * 1000L // a number of seconds from now
        }
    }

    private fun absolute(url: String): String = when {
        url.startsWith("http://") || url.startsWith("https://") -> url
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> "$CONDUCTOR$url"
        else -> "$CONDUCTOR/$url"
    }

    /**
     * Everything Monochrome calls [query], in parallel. A failed endpoint is left out rather than
     * failing the whole search, so the server's own results still show.
     */
    suspend fun search(query: String): Results = coroutineScope {
        val q = enc(query)
        val tracks = async { bodyOrNull("/search/tracks?q=$q&limit=25&offset=0") }
        val albums = async { bodyOrNull("/search/releases?q=$q&limit=25&offset=0") }
        val artists = async { bodyOrNull("/search/artists?q=$q&limit=25&offset=0") }
        val found = Results(
            songs = tracks.await()?.let(::searchTracks).orEmpty(),
            albums = albums.await()?.let(::searchReleases).orEmpty().map(::withGenre),
            artists = artists.await()?.let(::searchArtists).orEmpty(),
        )
        rememberSongs(found.songs)
        found
    }

    /** A release with its songs, in order. [id] may be a Floe `mc:` id or Monochrome's own. */
    suspend fun release(id: String): AlbumDetail {
        val raw = rawAlbum(id)
        val now = System.currentTimeMillis()
        val kept = releases[raw]?.takeIf { now - it.first < KEEP_MS }?.second
        val started = kept ?: withContext(Dispatchers.IO) { store?.release(raw) }
        val found = started ?: (parseRelease(get("/releases/${enc(raw)}"), raw)
            ?: throw IOException("Monochrome didn't list that release"))
        if (kept == null) {
            releases[raw] = now to found
            if (started == null) withContext(Dispatchers.IO) { store?.saveRelease(raw, found) }
            rememberSongs(found.songs)
        }
        return applyDetail(found)
    }

    /** An artist, their releases and their best-known songs. [id] may be a Floe `mc:` id or Monochrome's own. */
    suspend fun artist(id: String): ArtistResult {
        val raw = rawArtist(id)
        val now = System.currentTimeMillis()
        val kept = artists[raw]?.takeIf { now - it.first < KEEP_MS }?.second
        val started = kept ?: withContext(Dispatchers.IO) { store?.artist(raw) }
        val found = started ?: parseArtist(get("/artists/${enc(raw)}"), raw)
            ?: throw IOException("Monochrome didn't list that artist")
        if (kept == null) {
            artists[raw] = now to found
            if (started == null) withContext(Dispatchers.IO) { store?.saveArtist(raw, found) }
            rememberSongs(found.topSongs)
        }
        return withPhoto(raw, applyArtist(found))
    }

    /**
     * Artists fans of [artistId] (a Floe `mc:` id) called [name] also like, as Monochrome's
     * artists: Deezer's related artists, each found on Monochrome by exactly that name, with
     * Deezer's photo of them (kept for their own page too). Kept on the phone for a week.
     */
    suspend fun similar(artistId: String, name: String, limit: Int = 12): List<Artist> = coroutineScope {
        val raw = rawArtist(artistId)
        val p = photos
        val now = System.currentTimeMillis()
        p?.getString("similar:$raw", null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                if (now - o.optLong("at") < 7L * 24 * 60 * 60 * 1000) {
                    val a = o.getJSONArray("artists")
                    return@coroutineScope (0 until a.length()).map { i ->
                        a.getJSONObject(i).let { x -> Artist(x.getString("id"), x.getString("name"), 0, x.optString("coverArt").ifEmpty { null }) }
                    }
                }
            }
        }
        val fromApi = if (useApi()) {
            runCatching {
                searchArtists(apiGet("/v2/discover/artist/${enc(raw)}/similar?name=${enc(name)}&limit=${limit.coerceIn(1, 24)}", prefix = ""))
            }.getOrDefault(emptyList())
                .filter { it.id != artistId }.distinctBy { it.id }.take(limit)
                .map { async { withPhoto(it) } }.map { it.await() }
        } else emptyList()
        val found = fromApi.ifEmpty { deezerSimilar(artistId, name, limit) }
        p?.edit()?.putString("similar:$raw", JSONObject().put("at", now).put("artists", JSONArray().apply {
            found.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("coverArt", it.coverArt.orEmpty())) }
        }).toString())?.apply()
        found
    }

    /** Deezer's related artists of [name], each found on Monochrome by exactly that name, with Deezer's photo. */
    private suspend fun deezerSimilar(artistId: String, name: String, limit: Int): List<Artist> = coroutineScope {
        val p = photos
        val now = System.currentTimeMillis()
        val deezer = ArtworkSources.deezerArtist(name) ?: return@coroutineScope emptyList()
        val related = ArtworkSources.deezerRelated(deezer.first, limit * 2)
        related.map { (who, photo) ->
            async {
                val body = bodyOrNull("/search/artists?q=${enc(who)}&limit=5&offset=0") ?: return@async null
                val want = ArtworkSources.plainName(who)
                val a = searchArtists(body).firstOrNull { ArtworkSources.plainName(it.name) == want } ?: return@async null
                if (photo != null) p?.edit()?.putString(rawArtist(a.id), "$now|$photo")?.apply()
                a.copy(coverArt = photo ?: a.coverArt)
            }
        }.mapNotNull { it.await() }.filter { it.id != artistId }.distinctBy { it.id }.take(limit)
    }

    /** Monochrome's artist called exactly [name], by name; kept a week (a miss for a day). */
    suspend fun findArtist(name: String): Artist? {
        val want = ArtworkSources.plainName(name)
        if (want.isEmpty()) return null
        val p = photos
        val now = System.currentTimeMillis()
        p?.getString("artist-of:$want", null)?.let { line ->
            val at = line.substringBefore('|').toLongOrNull() ?: 0L
            val rest = line.substringAfter('|', "")
            val fresh = now - at < (if (rest.isEmpty()) 24L else 7L * 24) * 60 * 60 * 1000
            if (fresh) return if (rest.isEmpty()) null else runCatching { Artist.from(JSONObject(rest)) }.getOrNull()
        }
        val body = bodyOrNull("/search/artists?q=${enc(name)}&limit=5&offset=0") ?: return null
        val found = searchArtists(body).firstOrNull { ArtworkSources.plainName(it.name) == want }
        p?.edit()?.putString("artist-of:$want", "$now|" + (found?.toJson()?.toString() ?: ""))?.apply()
        return found
    }

    /**
     * Songs by the artist [artistId] (a Floe `mc:` id) called [name], found by searching for
     * [query] (their name, or their name and a song's title): more than the few Monochrome lists
     * as an artist's top songs, and usually the album versions of them.
     */
    suspend fun artistSongs(artistId: String, name: String, query: String = name): List<Song> {
        val body = bodyOrNull("/search/tracks?q=${enc(query)}&limit=25&offset=0") ?: return emptyList()
        val songs = searchTracks(body).filter { s ->
            s.artistId == artistId || s.artist.split(", ").any { it.equals(name, ignoreCase = true) }
        }
        rememberSongs(songs)
        return songs.map(::withGenre)
    }

    /** Keeps song details in memory for adding to playlists; the full pages keep them across starts. */
    fun rememberSongs(songs: List<Song>) {
        songs.filter { isTrack(it.id) }.forEach { seenSongs[it.id] = it }
    }

    /** A Monochrome song seen before, in this start or on the phone. */
    suspend fun seenSong(id: String): Song? {
        seenSongs[id]?.let { return it }
        val found = withContext(Dispatchers.IO) { store?.song(id) } ?: return null
        seenSongs[id] = found
        return found
    }

    /** Monochrome albums seen before, for Floe genres, Save all covers and the like. */
    suspend fun cachedAlbums(): List<Album> = withContext(Dispatchers.IO) { store?.albums().orEmpty() }.map(::withGenre)

    /** Monochrome artists seen before, for Save all covers. */
    suspend fun cachedArtists(): List<Artist> = withContext(Dispatchers.IO) { store?.artists().orEmpty() }

    /** Forgets every Monochrome page, cover list and song kept on the phone. */
    fun clearCache() {
        store?.clear()
        releases.clear()
        artists.clear()
        seenSongs.clear()
    }

    /** A place to ask for a downloaded Monochrome song when the file on the phone already has every byte. */
    internal fun unresolvedStreamUrl(songId: String, bitrate: Int = 0): String =
        "$CONDUCTOR/v2/play/${enc(rawTrack(songId))}?q=${enc(qualityFor(bitrate))}"

    // ---------------------------------------------------------------- reading replies

    internal fun searchTracks(body: String): List<Song> = searchList(body, "tracks").mapNotNull { track(it) }

    internal fun searchReleases(body: String): List<Album> =
        searchList(body, "releases", "albums").mapNotNull { album(it) }

    internal fun searchArtists(body: String): List<Artist> = searchList(body, "artists").mapNotNull { artist(it) }

    internal fun parseRelease(body: String, fallbackId: String = ""): AlbumDetail? {
        val root = JSONObject(body)
        val data = root.optJSONObject("data") ?: root
        val release = data.optJSONObject("release") ?: root.optJSONObject("release") ?: data
        val rawTracks = listAt(data, "tracks").ifEmpty { listAt(release, "tracks") }
        val mapped = rawTracks.mapNotNull { track(it) }
        val first = mapped.firstOrNull()
        val found = album(
            release, fallbackId = fallbackId, fallbackTitle = first?.album.orEmpty(),
            fallbackCover = first?.coverArt, fallbackArtist = first?.artist.orEmpty(),
            fallbackArtistId = first?.artistId?.let(::rawArtist).orEmpty(),
            fallbackGenre = genreOf(release) ?: genreOf(data),
        ) ?: return null
        // Every song belongs to this release, even when a track object didn't repeat its id.
        val songs = mapped.map {
            val tag = it.tagGenre ?: found.tagGenre
            it.copy(
                album = found.name,
                albumId = found.id,
                coverArt = it.coverArt?.takeIf { c -> !isId(c) } ?: found.coverArt,
                artist = it.artist.ifEmpty { found.artist },
                artistId = it.artistId ?: found.artistId,
                year = it.year ?: found.year,
                genre = FloeGenres.of(found.id, tag) ?: it.genre,
                tagGenre = tag,
            )
        }
        val album = found.copy(
            songCount = if (found.songCount > 0) found.songCount else songs.size,
            duration = if (found.duration > 0) found.duration else songs.sumOf { it.duration },
        )
        return AlbumDetail(album, songs)
    }

    internal fun parseArtist(body: String, fallbackId: String = ""): ArtistResult? {
        val root = JSONObject(body)
        val data = root.optJSONObject("data") ?: root
        val obj = data.optJSONObject("artist") ?: root.optJSONObject("artist") ?: data
        val found = artist(obj, fallbackId) ?: return null
        val raw = rawArtist(found.id)
        // Monochrome usually leaves an artist's genres empty too. If it has any, they stand in
        // for its releases that don't give one; otherwise Floe genres fills them in.
        val artistGenre = genreOf(obj) ?: genreOf(data)
        val releaseKeys = listOf("releases", "albums", "singles", "eps", "compilations")
        val releaseList = (releaseKeys.flatMap { listAt(data, it) } + releaseKeys.flatMap { listAt(obj, it) } +
            listOfNotNull(data.optJSONObject("latestRelease"), obj.optJSONObject("latestRelease")))
            .mapNotNull { album(it, fallbackArtist = found.name, fallbackArtistId = raw, fallbackGenre = artistGenre) }
            .distinctBy { it.id }
        val top = (listAt(data, "tracks") + listAt(data, "topTracks") + listAt(data, "popularTracks") +
            listAt(obj, "tracks") + listAt(obj, "topTracks") + listAt(obj, "popularTracks"))
            .mapNotNull { track(it) }
            .distinctBy { it.id }
        // An artist with no avatar or banner gets their first release's cover rather than a blank.
        val art = found.coverArt?.takeIf { !isId(it) }
            ?: releaseList.firstNotNullOfOrNull { it.coverArt?.takeIf { c -> !isId(c) } }
            ?: found.coverArt
        return ArtistResult(
            ArtistDetail(
                found.copy(
                    albumCount = if (found.albumCount > 0) found.albumCount else releaseList.size,
                    coverArt = art,
                ),
                releaseList,
            ),
            top,
            bioOf(obj) ?: bioOf(data),
        )
    }

    /**
     * The biography the API gives, as plain text. TIDAL's biographies mark links as
     * `[wimpLink artistId="…"]Name[/wimpLink]` and break lines with `<br/>`.
     */
    private fun bioOf(o: JSONObject): String? {
        val raw = when (val v = o.opt("biography") ?: o.opt("bio")) {
            is String -> v
            is JSONObject -> v.text("text", "content", "summary")
            else -> ""
        }.trim()
        if (raw.isEmpty() || raw == "null") return null
        return raw
            .replace(Regex("""\[/?wimpLink[^\]]*]"""), "")
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
            .ifEmpty { null }
    }

    /** Genres or tags Monochrome gives, if it has any; many artists have an empty list. */
    private fun genreOf(o: JSONObject): String? {
        for (key in listOf("genres", "tags", "genre", "genreNames")) {
            val names = when (val v = o.opt(key)) {
                is JSONArray -> (0 until v.length()).mapNotNull { i ->
                    when (val e = v.opt(i)) {
                        is String -> e.trim()
                        is JSONObject -> e.text("name", "value", "tag").trim()
                        else -> null
                    }
                }
                is String -> v.split(';', ',', '/').map { it.trim() }
                else -> emptyList()
            }.filter { it.isNotEmpty() && it != "null" }.distinct()
            if (names.isNotEmpty()) return names.joinToString("; ")
        }
        return null
    }

    private fun withGenre(album: Album): Album =
        album.copy(genre = FloeGenres.of(album.id, album.tagGenre))

    private fun withGenre(song: Song): Song =
        song.copy(genre = FloeGenres.of(song.albumId, song.tagGenre))

    /** A whole release with the genres Floe is showing now, which may have changed since it was kept. */
    private fun applyDetail(d: AlbumDetail): AlbumDetail {
        val album = withGenre(d.album)
        val songs = d.songs.map { s ->
            val tag = s.tagGenre ?: album.tagGenre
            s.copy(genre = FloeGenres.of(album.id, tag) ?: s.genre, tagGenre = tag)
        }
        return AlbumDetail(album, songs)
    }

    private fun applyArtist(d: ArtistResult): ArtistResult = ArtistResult(
        ArtistDetail(d.detail.artist, d.detail.albums.map(::withGenre)),
        d.topSongs.map(::withGenre),
    )

    private fun searchList(body: String, vararg keys: String): List<JSONObject> {
        val root = JSONObject(body)
        val data = root.optJSONObject("data")
        for (container in listOfNotNull(root, data)) {
            for (key in keys) listAt(container, key).takeIf { it.isNotEmpty() }?.let { return it }
            // Classic-shaped replies list tracks under items.
            if ("tracks" in keys) listAt(container, "items").takeIf { it.isNotEmpty() }?.let { return it }
        }
        return emptyList()
    }

    private fun listAt(o: JSONObject, key: String): List<JSONObject> = when (val v = o.opt(key)) {
        is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
        is JSONObject -> listOf(v)
        else -> emptyList()
    }

    private fun track(o: JSONObject, albumTitle: String = "", albumId: String = "", albumCover: String? = null): Song? {
        val raw = idOf(o, "trackId", "id")
        val title = o.text("title", "name")
        if (raw.isEmpty() || title.isEmpty()) return null
        val people = artistsOf(o)
        val artistName = people.map { it.second }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            .ifBlank { o.text("artistName", "artist").ifBlank { "Unknown Artist" } }
        val artistRaw = people.firstOrNull { it.first.isNotBlank() }?.first
            ?: o.text("artistId", "artist_id")
        val release = o.optJSONObject("release") ?: o.optJSONObject("album")
        val releaseRaw = idOf(o, "releaseId", "albumId").ifBlank { release?.let { idOf(it, "releaseId", "id") }.orEmpty() }
            .ifBlank { rawAlbum(albumId) }
        val albumName = o.text("releaseTitle", "albumTitle")
            .ifBlank { release?.text("title", "name").orEmpty() }
            .ifBlank { albumTitle }
        val duration = seconds(o.opt("duration") ?: o.opt("durationMs") ?: o.opt("duration_ms"))
        val date = o.text("releaseDate", "date", "release_date").ifBlank { release?.text("releaseDate", "date").orEmpty() }
        val releaseId = releaseRaw.takeIf { it.isNotBlank() }?.let { ALBUM_PREFIX + it }
            ?: albumId.takeIf { isAlbum(it) }
        val rawGenre = genreOf(o)
        return Song(
            id = TRACK_PREFIX + raw,
            title = NameTags.clean(title),
            artist = artistName,
            artistId = artistRaw.takeIf { it.isNotBlank() }?.let { ARTIST_PREFIX + it },
            album = NameTags.clean(albumName),
            albumId = releaseId,
            coverArt = image(o, "artwork", "cover", "image", "coverArt", "thumbnail") ?: albumCover ?: releaseId,
            duration = duration,
            track = intOf(o, "trackNumber", "track_number"),
            year = date.take(4).toIntOrNull()?.takeIf { it in 1000..2999 },
            genre = FloeGenres.of(releaseId, rawGenre),
            tagGenre = rawGenre,
            // Where the catalogue says how loud a song is, as TIDAL's does.
            replayGain = (o.opt("replayGain") as? Number)?.toFloat()?.takeIf { it != 0f && it in -40f..40f }?.let { ReplayGain(it, null) },
        )
    }

    private fun album(
        o: JSONObject,
        fallbackId: String = "",
        fallbackTitle: String = "",
        fallbackCover: String? = null,
        fallbackArtist: String = "",
        fallbackArtistId: String = "",
        fallbackGenre: String? = null,
    ): Album? {
        val raw = idOf(o, "releaseId", "id").ifBlank { fallbackId }
        val title = o.text("title", "name").ifBlank { fallbackTitle }
        if (raw.isEmpty() || title.isEmpty()) return null
        val people = artistsOf(o)
        val artist = people.map { it.second }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            .ifBlank { fallbackArtist.ifBlank { "Unknown Artist" } }
        val artistId = people.firstOrNull { it.first.isNotBlank() }?.first ?: fallbackArtistId
        val date = o.text("releaseDate", "release_date", "date").trim().take(10)
        val count = intOf(o, "trackCount", "numberOfTracks", "numberOfSongs") ?: o.optJSONArray("tracks")?.length()
        val types = releaseTypes(o)
        val rawGenre = genreOf(o) ?: fallbackGenre
        return Album(
            id = ALBUM_PREFIX + raw,
            name = NameTags.clean(title),
            artist = artist,
            artistId = artistId.takeIf { it.isNotBlank() }?.let { ARTIST_PREFIX + it },
            coverArt = image(o, "artwork", "cover", "image", "coverArt", "thumbnail") ?: fallbackCover ?: (ALBUM_PREFIX + raw),
            songCount = count ?: 0,
            duration = seconds(o.opt("duration") ?: o.opt("durationMs") ?: o.opt("duration_ms")),
            year = date.take(4).toIntOrNull()?.takeIf { it in 1000..2999 },
            genre = FloeGenres.of(ALBUM_PREFIX + raw, rawGenre),
            releaseDate = date.takeIf { it.isNotBlank() },
            releaseTypes = types,
            compilation = o.optBoolean("isCompilation") || "compilation" in types,
            tagGenre = rawGenre,
        )
    }

    private fun artist(o: JSONObject, fallbackId: String = "", fallbackName: String = ""): Artist? {
        val raw = idOf(o, "artistId", "id").ifBlank { fallbackId }
        val name = o.text("name", "displayName", "artistName").ifBlank { fallbackName }
        if (raw.isEmpty() || name.isEmpty()) return null
        return Artist(
            id = ARTIST_PREFIX + raw,
            name = name,
            albumCount = intOf(o, "albumCount", "album_count", "releasesCount") ?: 0,
            // Some artists have no avatar; their banner, or the first album's artwork, fills in.
            coverArt = image(o, "avatar", "banner", "image", "picture", "artwork", "cover", "coverArt", "thumbnail") ?: (ARTIST_PREFIX + raw),
        )
    }

    private fun releaseTypes(o: JSONObject): List<String> {
        val type = o.text("type", "releaseType", "release_type").lowercase()
        return when {
            type.contains("compilation") -> listOf("compilation")
            type.contains("single") -> listOf("single")
            type.contains("ep") -> listOf("ep")
            type.contains("album") -> listOf("album")
            else -> emptyList()
        }
    }

    /** The artist(s): an `artists` array, the classic `artistNames`/`artistIds` pair, or a lone `artist`. */
    private fun artistsOf(o: JSONObject): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        listAt(o, "artists").forEach { a ->
            val name = a.text("name", "displayName", "artistName")
            val id = idOf(a, "artistId", "id")
            if (name.isNotBlank() || id.isNotBlank()) out += id to name
        }
        if (out.isEmpty()) {
            val names = o.optJSONArray("artistNames")
            val ids = o.optJSONArray("artistIds")
            if (names != null) {
                for (i in 0 until names.length()) {
                    val name = names.optString(i).trim()
                    if (name.isNotEmpty()) out += ids?.optString(i).orEmpty() to name
                }
            }
        }
        if (out.isEmpty()) {
            val a = o.optJSONObject("artist")
            if (a != null) {
                val name = a.text("name", "displayName", "artistName")
                val id = idOf(a, "artistId", "id")
                if (name.isNotBlank() || id.isNotBlank()) out += id to name
            } else {
                val name = o.text("artistName", "artist")
                if (name.isNotBlank()) out += o.text("artistId", "artist_id") to name
            }
        }
        return out
    }

    private fun JSONObject.text(vararg keys: String): String {
        for (key in keys) {
            when (val v = opt(key)) {
                is String -> if (v.isNotBlank() && v != "null") return v
                is Number -> return v.toString()
                is JSONObject -> v.text("name", "title", "displayName").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return ""
    }

    private fun idOf(o: JSONObject, vararg keys: String): String {
        for (key in keys) {
            when (val v = o.opt(key)) {
                is String -> if (v.isNotBlank()) return v
                is Number -> return v.toLong().toString()
                is JSONObject -> idOf(v, "artistId", "trackId", "releaseId", "id").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return ""
    }

    private fun intOf(o: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            val v = o.opt(key)
            if (v is Number) return v.toInt()
            if (v is String) v.trim().toIntOrNull()?.let { return it }
        }
        return null
    }

    /** A cover or artist photo. New replies give an address; older ones a TIDAL image id. */
    private fun image(o: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            imageValue(o.opt(key))?.let { return it }
        }
        return null
    }

    /** Some replies wrap a picture in an object, or give a list of them; take the first usable one. */
    private fun imageValue(v: Any?): String? = when (v) {
        is JSONObject -> image(v, "url", "href", "src", "name", "id")
        is JSONArray -> (0 until v.length()).firstNotNullOfOrNull { i -> imageValue(v.opt(i)) }
        else -> v?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let {
            when {
                it.startsWith("https://") -> it
                // Covers are shown straight from their address; make sure it's a secure one.
                it.startsWith("http://") -> "https://" + it.removePrefix("http://")
                else -> "https://resources.tidal.com/images/${it.replace('-', '/')}/640x640.jpg"
            }
        }
    }

    /**
     * Durations on the Tracks API are milliseconds; some older instances gave seconds. Treat
     * anything long enough to be milliseconds (over an hour) as milliseconds.
     */
    private fun seconds(v: Any?): Int {
        val ms = when (v) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull() ?: 0L
            else -> 0L
        }
        if (ms <= 0) return 0
        return if (ms > 4_000L) (ms / 1000L).toInt() else ms.toInt()
    }

    /** A catalog page: from the API's `/catalog` with the API, else from `tracks.monochrome.st`. */
    private suspend fun get(path: String): String {
        if (useApi()) return apiGet(path.replace("&offset=0", ""))
        val r = fetch(BASE + path)
        if (r.code !in 200..299) throw IOException("Monochrome answered ${r.code}")
        return r.body
    }

    /**
     * A page of Monochrome's official API ([prefix] + [path]), with the session from the user's
     * session server. A rejected session is renewed once; a 429 is waited out as long as
     * Retry-After asks (up to half a minute, twice at most) rather than asked again sooner.
     */
    private suspend fun apiGet(path: String, prefix: String = "/catalog"): String {
        val manager = keySessions ?: throw IOException("Monochrome isn't ready")
        var session = manager.get()
            ?: throw IOException("No Monochrome session: ${manager.problem ?: "the session server didn't give one"}")
        var refreshed = false
        var busy = 0
        while (true) {
            val url = CONDUCTOR + prefix + path + (if ('?' in path) "&" else "?") + "s=" + enc(session)
            val r = fetch(url)
            when {
                r.code in 200..299 -> return r.body
                r.code == 401 && !refreshed -> {
                    refreshed = true
                    manager.invalidate()
                    session = manager.get(force = true)
                        ?: throw IOException("No Monochrome session: ${manager.problem ?: "the session server didn't give one"}")
                }
                (r.code == 429 || r.code == 503) && busy++ < 2 -> delay(r.retryAfterSec.coerceIn(1L, 30L) * 1000L)
                else -> throw IOException("Monochrome answered ${r.code}")
            }
        }
    }

    private class Fetched(val code: Int, val body: String, val retryAfterSec: Long)

    private suspend fun fetch(url: String): Fetched = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            Fetched(code, body, conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull() ?: 0L)
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun bodyOrNull(path: String): String? = try {
        get(path)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---------------------------------------------------------------- for MonochromeDiscover

    /** Whether Monochrome is on in Settings, for the radio and recommendations. */
    @Volatile var enabled: () -> Boolean = { false }

    /** A page of the official API outside `/catalog` ("/v2/discover/..."), or null without the API or when it fails. */
    internal suspend fun apiOrNull(path: String): String? {
        if (!useApi()) return null
        return try {
            apiGet(path, prefix = "")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** A catalog page ("/search/tracks?..."), by whichever way in is chosen, or null when it fails. */
    internal suspend fun catalogOrNull(path: String): String? = bodyOrNull(path)

    /** Deezer's public API at [path] ("/artist/27/radio"), or null when it fails or answers an error. */
    internal suspend fun deezer(path: String): JSONObject? = try {
        val r = fetch("https://api.deezer.com$path")
        if (r.code in 200..299) JSONObject(r.body).takeIf { !it.has("error") } else null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** The releases listed under [key] in a reply. */
    internal fun releasesIn(body: String, key: String): List<Album> = runCatching {
        val root = JSONObject(body)
        listAt(root.optJSONObject("data") ?: root, key).mapNotNull { album(it) }.map(::withGenre)
    }.getOrDefault(emptyList())

    /** The tracks listed under [key] in a reply, kept for playlists and likes. */
    internal fun tracksIn(body: String, key: String): List<Song> = runCatching {
        val root = JSONObject(body)
        listAt(root.optJSONObject("data") ?: root, key).mapNotNull { track(it) }.map(::withGenre)
    }.getOrDefault(emptyList()).also(::rememberSongs)

    /** Where recommendations keep what they found, beside the artist photos. */
    internal val discoverPrefs: android.content.SharedPreferences? get() = photos

    /**
     * What's on the user's server, reduced for comparing with Monochrome's catalog: song and
     * album title keys with their artists, and artist names. A song, album or artist from
     * Monochrome that [hasSong] / [hasAlbum] / [hasArtist] says is here is not shown again.
     * Only what [keep] takes counts: the server's music, unless told otherwise (Monochrome's own
     * results, to find which of the server's it has when it comes first).
     */
    class ServerLibrary(
        songs: List<Song> = emptyList(),
        albums: List<Album> = emptyList(),
        artists: List<Artist> = emptyList(),
        keep: (String) -> Boolean = { !isId(it) },
    ) {
        private val byTitle = HashMap<String, MutableList<Song>>()
        private val songArtists = HashMap<String, MutableSet<String>>()
        private val albumArtists = HashMap<String, MutableSet<String>>()
        private val artistNames = HashSet<String>()

        init {
            songs.filter { keep(it.id) }.forEach { s ->
                val title = PlayCounts.key(s.title)
                val artists = artistTokens(s.artist)
                if (title.isNotEmpty()) byTitle.getOrPut(title) { ArrayList() } += s
                if (title.isNotEmpty() && artists.isNotEmpty()) songArtists.getOrPut(title) { HashSet() } += artists
                val album = PlayCounts.key(s.album)
                if (album.isNotEmpty() && artists.isNotEmpty()) albumArtists.getOrPut(album) { HashSet() } += artists
                artistNames += artists
            }
            albums.filter { keep(it.id) }.forEach { a ->
                val title = PlayCounts.key(a.name)
                val artists = artistTokens(a.artist)
                if (title.isNotEmpty() && artists.isNotEmpty()) albumArtists.getOrPut(title) { HashSet() } += artists
                artistNames += artists
            }
            artists.filter { keep(it.id) }.forEach { a -> artistNames += artistTokens(a.name) }
        }

        /** The songs here that are [song] (same title, a shared artist, much the same length). */
        fun copiesOf(song: Song): List<Song> {
            val title = PlayCounts.key(song.title)
            val artists = artistTokens(song.artist)
            if (title.isEmpty() || artists.isEmpty()) return emptyList()
            return byTitle[title].orEmpty().filter { s ->
                artistTokens(s.artist).any { it in artists } &&
                    (song.duration <= 0 || s.duration <= 0 || kotlin.math.abs(song.duration - s.duration) <= 15)
            }
        }

        fun hasSong(song: Song): Boolean {
            val title = PlayCounts.key(song.title)
            val artists = artistTokens(song.artist)
            if (title.isEmpty() || artists.isEmpty()) return false
            return songArtists[title]?.any { it in artists } == true
        }

        fun hasAlbum(album: Album): Boolean {
            val title = PlayCounts.key(album.name)
            val artists = artistTokens(album.artist)
            if (title.isEmpty() || artists.isEmpty()) return false
            return albumArtists[title]?.any { it in artists } == true
        }

        fun hasArtist(artist: Artist): Boolean {
            val names = artistTokens(artist.name)
            if (names.isEmpty()) return false
            return names.any { it in artistNames }
        }

        /**
         * An artist name as its people: "Daft Punk, Pharrell Williams" and "Daft Punk feat.
         * Pharrell" are both ["daft punk", "pharrell williams"]. A shorter name isn't found
         * inside a longer one, so "Daft" isn't taken for "Daft Punk".
         */
        private fun artistTokens(name: String): Set<String> {
            val flat = java.text.Normalizer.normalize(name.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            return flat.split(Regex("""\s*(?:,|&|;|/|\band\b|\bwith\b|\bfeaturing\b|\bfeat\b|\bft\b|\bx\b)\s*"""))
                .map { it.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().removePrefix("the ").trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }
    }
}
