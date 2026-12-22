package com.floe.app.api

import android.util.Base64
import com.floe.app.FloeApp
import com.floe.app.player.PlaySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** An internet radio station kept on your server. [stream] is where it plays from. */
data class Station(val id: String, val name: String, val stream: String, val home: String)

/**
 * Internet radio: the stations your server keeps (`getInternetRadioStations`), which every
 * device signed in to it shares. Navidrome lets only admins add or remove them.
 *
 * In the player a station is a song whose id is [PREFIX] + its stream's address (encoded), its
 * artist what's on, where the station says. It streams straight from the station, is never kept
 * on the phone, and stays out of scrobbles, your stats, lyrics, likes and radio mixes.
 */
object Stations {
    const val PREFIX = "radio:"
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    fun isStation(id: String?): Boolean = id?.startsWith(PREFIX) == true

    fun streamUrl(songId: String): String = String(Base64.decode(songId.removePrefix(PREFIX), FLAGS))

    fun songId(stream: String) = PREFIX + Base64.encodeToString(stream.toByteArray(), FLAGS)

    private fun song(s: Station, stream: String) = Song(id = songId(stream), title = s.name, artist = "Internet radio")

    suspend fun all(api: Subsonic): List<Station> =
        api.call("getInternetRadioStations").optJSONObject("internetRadioStations").list("internetRadioStation").mapNotNull { o ->
            val stream = o.str("streamUrl") ?: return@mapNotNull null
            Station(o.optString("id"), o.str("name") ?: stream, stream, o.str("homePageUrl") ?: o.str("homepageUrl").orEmpty())
        }.sortedBy { it.name.lowercase() }

    suspend fun add(api: Subsonic, name: String, stream: String, home: String) {
        api.call("createInternetRadioStation", "streamUrl" to stream.trim(), "name" to name.trim(), "homepageUrl" to home.trim().ifEmpty { null })
    }

    suspend fun remove(api: Subsonic, id: String) { api.call("deleteInternetRadioStation", "id" to id) }

    /** Plays [station], with the rest of [all] either side of it for next and previous. */
    suspend fun play(app: FloeApp, station: Station, all: List<Station>) {
        val (songs, at) = queue(station, all)
        app.player.play(songs, at, source = PlaySource("Radio station", station.name))
    }

    /** [all] the stations as a queue, and where [station] is in it. */
    suspend fun queue(station: Station, all: List<Station>): Pair<List<Song>, Int> {
        val stream = runCatching { resolve(station.stream) }.getOrDefault(station.stream)
        val list = all.ifEmpty { listOf(station) }
        val at = list.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
        return list.mapIndexed { i, s -> song(s, if (i == at) stream else s.stream) } to at
    }

    /**
     * Where [address] really plays from: many stations give a little playlist file (.m3u or .pls)
     * that names it. HLS (.m3u8) the player reads itself.
     */
    suspend fun resolve(address: String): String = withContext(Dispatchers.IO) {
        val path = address.substringBefore('?').lowercase()
        if (!path.endsWith(".m3u") && !path.endsWith(".pls") && !path.endsWith(".asx")) return@withContext address
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("User-Agent", ArtworkSources.userAgent)
        try {
            if (conn.responseCode !in 200..299) throw IOException("The station answered ${conn.responseCode}")
            // Some answer with the stream itself, which never ends: only a little is read.
            val head = ByteArray(16 * 1024)
            var n = 0
            conn.inputStream.use { s -> while (n < head.size) { val r = s.read(head, n, head.size - n); if (r < 0) break; n += r } }
            firstAddress(String(head, 0, n, Charsets.UTF_8)) ?: address
        } finally {
            conn.disconnect()
        }
    }

    /** The first address in an .m3u, .pls or .asx file, or null. */
    fun firstAddress(playlist: String): String? =
        Regex("""https?://[^\s"'<>]+""").find(playlist.lineSequence().filter { !it.trimStart().startsWith("#") }.joinToString("\n"))?.value
}
