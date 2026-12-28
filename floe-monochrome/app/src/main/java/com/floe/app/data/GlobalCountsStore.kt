package com.floe.app.data

import android.content.Context
import com.floe.app.FloeApp
import com.floe.app.api.GlobalCounts
import com.floe.app.api.Kworb
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/**
 * Play counts for an artist's songs, kept for three days so browsing doesn't keep asking:
 * Spotify's (through [Kworb]), else Last.fm's with a key, else ListenBrainz's. When none of them
 * count the songs, Deezer says which are the popular ones.
 */
class GlobalCountsStore(private val app: FloeApp) {
    private val prefs = app.getSharedPreferences("global_counts", Context.MODE_PRIVATE)
    private val keep = 3L * 24 * 60 * 60 * 1000
    /** For when a better source couldn't be asked. */
    private val keepUnsure = 60L * 60 * 1000

    /** Null when it's off, or none of them know the artist. */
    suspend fun of(artistId: String, artist: String, songs: List<Song>, musicBrainzId: String?): GlobalCounts? {
        if (!app.settings.globalCounts.value || artist.isBlank()) return null
        val lastfmKey = app.settings.lastfmKey.value
        val token = app.settings.listenBrainzToken.value
        val from = "sp" + (if (lastfmKey.isNotBlank()) "+lf" else "") + (if (token.isNotBlank()) "+lb" else "")
        val asked = songs.mapTo(HashSet()) { Integer.toString(it.id.hashCode(), 36) }
        prefs.getString(artistId, null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                // Good for any of the songs it was asked about, whatever their order.
                if (o.optString("from") == from && o.optString("asked").split(',').toHashSet().containsAll(asked) && System.currentTimeMillis() < o.optLong("until")) return GlobalCounts.from(o.getJSONObject("counts"))
            }
        }
        // A page showing what the phone has mustn't wait for the internet.
        if (currentCoroutineContext()[com.floe.app.api.FromPhoneOnly.Key] != null) return null
        var sure = true
        suspend fun <T> ask(block: suspend () -> T?): T? {
            val r = runCatching { block() }
            // Leaving the page isn't the source failing.
            currentCoroutineContext().ensureActive()
            if (r.isFailure) sure = false
            return r.getOrNull()
        }
        val mbid = musicBrainzId?.takeIf { it.isNotBlank() }
        var counts = ask { spotify(artistId, artist, songs, mbid) }
        if (counts == null && lastfmKey.isNotBlank()) counts = ask { PlayCounts.lastfm(lastfmKey, artist, songs) }
        if (counts == null) {
            val id = mbid ?: if (token.isNotBlank()) ask { findId(artistId, artist, songs, token) } else null
            if (id != null) counts = ask { PlayCounts.listenBrainz(id, songs, token) }
        }
        if (counts == null || counts.songs.isEmpty()) {
            val order = ask { PlayCounts.deezerOrder(artist, songs) }
            if (!order.isNullOrEmpty()) counts = counts?.copy(order = order) ?: GlobalCounts(null, null, emptyMap(), PlayCounts.DEEZER, order)
        }
        if (counts == null) return null
        prefs.edit().putString(artistId, JSONObject().put("from", from).put("asked", asked.joinToString(",")).put("until", System.currentTimeMillis() + if (sure) keep else keepUnsure).put("counts", counts.toJson()).toString()).apply()
        return counts
    }

    /** Spotify's, keeping which artist it is there; that it has none is kept for three days, for those songs. */
    private suspend fun spotify(artistId: String, artist: String, songs: List<Song>, mbid: String?): GlobalCounts? {
        val key = "spotify:$artistId"
        val kept = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val known = kept?.optString("id")?.ifEmpty { null }
        if (kept != null && known == null && kept.optInt("songs") >= songs.size && System.currentTimeMillis() - kept.optLong("at") < keep) return null
        val found = Kworb.find(artist, songs, mbid, known, app.cacheDir.resolve("kworb-artists.txt"))
        prefs.edit().putString(key, JSONObject().put("id", found?.spotifyId.orEmpty()).put("songs", songs.size).put("at", System.currentTimeMillis()).toString()).apply()
        return found?.counts
    }

    /**
     * The artist's MusicBrainz id when the server has none (most artists not tagged with one),
     * found once and kept; a miss is kept for three days before asking again.
     */
    private suspend fun findId(artistId: String, artist: String, songs: List<Song>, token: String): String? {
        val key = "mbid:$artistId"
        prefs.getString(key, null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                val id = o.optString("id")
                if (id.isNotEmpty()) return id
                // A miss counts only if there were songs to match with ("asked"; those kept before
                // ListenBrainz wanted a token may only be it saying no).
                if (o.optInt("asked") > 0 && System.currentTimeMillis() - o.optLong("at") < keep) return null
            }
        }
        val id = PlayCounts.findArtist(artist, songs, token)
        prefs.edit().putString(key, JSONObject().put("id", id.orEmpty()).put("asked", songs.size).put("at", System.currentTimeMillis()).toString()).apply()
        return id
    }

    /** Forgets what's kept, so the next look asks again (after a new key, say). */
    fun forget() = prefs.edit().clear().apply()
}
