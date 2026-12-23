package com.floe.app.data

import android.content.Context
import com.floe.app.FloeApp
import com.floe.app.api.GlobalCounts
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.currentCoroutineContext
import org.json.JSONObject

/**
 * Last.fm or ListenBrainz play counts for an artist's songs, kept for three days so browsing
 * doesn't keep asking.
 */
class GlobalCountsStore(private val app: FloeApp) {
    private val prefs = app.getSharedPreferences("global_counts", Context.MODE_PRIVATE)
    private val keep = 3L * 24 * 60 * 60 * 1000

    /** Null when it's off, or neither knows the artist. */
    suspend fun of(artistId: String, artist: String, songs: List<Song>, musicBrainzId: String?): GlobalCounts? {
        if (!app.settings.globalCounts.value || artist.isBlank()) return null
        val lastfmKey = app.settings.lastfmKey.value
        val from = if (lastfmKey.isNotBlank()) "lf" else "lb"
        val asked = songs.mapTo(HashSet()) { Integer.toString(it.id.hashCode(), 36) }
        prefs.getString(artistId, null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                // Good for any of the songs it was asked about, whatever their order.
                if (o.optString("from") == from && o.optString("asked").split(',').toHashSet().containsAll(asked) && System.currentTimeMillis() - o.optLong("at") < keep) return GlobalCounts.from(o.getJSONObject("counts"))
            }
        }
        // A page showing what the phone has mustn't wait for the internet.
        if (currentCoroutineContext()[com.floe.app.api.FromPhoneOnly.Key] != null) return null
        val counts = (if (lastfmKey.isNotBlank()) runCatching { PlayCounts.lastfm(lastfmKey, artist, songs) }.getOrNull() else null)
            ?: (musicBrainzId?.takeIf { it.isNotBlank() } ?: findId(artistId, artist, songs))
                ?.let { runCatching { PlayCounts.listenBrainz(it, songs) }.getOrNull() }
            ?: return null
        prefs.edit().putString(artistId, JSONObject().put("from", from).put("asked", asked.joinToString(",")).put("at", System.currentTimeMillis()).put("counts", counts.toJson()).toString()).apply()
        return counts
    }

    /**
     * The artist's MusicBrainz id when the server has none (most artists not tagged with one),
     * found once and kept; a miss is kept for three days before asking again.
     */
    private suspend fun findId(artistId: String, artist: String, songs: List<Song>): String? {
        val key = "mbid:$artistId"
        prefs.getString(key, null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                val id = o.optString("id")
                if (id.isNotEmpty()) return id
                // A miss counts only if there were songs to match with ("songs"; older ones may not have had any).
                if (o.optInt("songs") > 0 && System.currentTimeMillis() - o.optLong("at") < keep) return null
            }
        }
        val found = runCatching { PlayCounts.findArtist(artist, songs) }
        // Only a real answer is kept, so being offline doesn't count as a miss.
        found.onSuccess { id -> prefs.edit().putString(key, JSONObject().put("id", id.orEmpty()).put("songs", songs.size).put("at", System.currentTimeMillis()).toString()).apply() }
        return found.getOrNull()
    }

    /** Forgets what's kept, so the next look asks again (after a new key, say). */
    fun forget() = prefs.edit().clear().apply()
}
