package com.floe.app.data

import android.content.Context
import com.floe.app.FloeApp
import com.floe.app.api.GlobalCounts
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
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
        val wanted = (if (lastfmKey.isNotBlank()) "lf" else "lb") + ":" + songs.joinToString(",") { it.id }.hashCode()
        prefs.getString(artistId, null)?.let { line ->
            runCatching {
                val o = JSONObject(line)
                if (o.optString("wanted") == wanted && System.currentTimeMillis() - o.optLong("at") < keep) return GlobalCounts.from(o.getJSONObject("counts"))
            }
        }
        val counts = (if (lastfmKey.isNotBlank()) runCatching { PlayCounts.lastfm(lastfmKey, artist, songs) }.getOrNull() else null)
            ?: (musicBrainzId?.takeIf { it.isNotBlank() } ?: findId(artistId, artist, songs))
                ?.let { runCatching { PlayCounts.listenBrainz(it, songs) }.getOrNull() }
            ?: return null
        prefs.edit().putString(artistId, JSONObject().put("wanted", wanted).put("at", System.currentTimeMillis()).put("counts", counts.toJson()).toString()).apply()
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
                if (System.currentTimeMillis() - o.optLong("at") < keep) return null
            }
        }
        val found = runCatching { PlayCounts.findArtist(artist, songs) }
        // Only a real answer is kept, so being offline doesn't count as a miss.
        found.onSuccess { id -> prefs.edit().putString(key, JSONObject().put("id", id.orEmpty()).put("at", System.currentTimeMillis()).toString()).apply() }
        return found.getOrNull()
    }

    /** Forgets what's kept, so the next look asks again (after a new key, say). */
    fun forget() = prefs.edit().clear().apply()
}
