package com.floe.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Listening history as a file you keep: JSON, one object per listen, so it can be read back
 * by Floe (on this phone or another) and by anything else.
 */
object PlayBackup {
    const val FORMAT = "floe-listening-history"
    const val VERSION = 1

    fun write(plays: List<Play>, exportedAt: Long = System.currentTimeMillis()): String {
        val list = JSONArray()
        for (p in plays) {
            list.put(
                JSONObject()
                    .put("songId", p.songId).put("title", p.title).put("artist", p.artist).putOpt("artistId", p.artistId)
                    .put("album", p.album).putOpt("albumId", p.albumId).putOpt("coverArt", p.coverArt).putOpt("genre", p.tagGenre)
                    .put("durationSec", p.durationSec).put("startedAt", p.startedAt)
                    .put("listenedMs", p.listenedMs).put("counted", p.counted).putOpt("context", p.context),
            )
        }
        return JSONObject().put("format", FORMAT).put("version", VERSION).put("exportedAt", exportedAt).put("plays", list).toString()
    }

    /** The listens in a backup; throws [IllegalArgumentException], saying what's wrong, for anything else. */
    fun read(text: String): List<Play> {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IllegalArgumentException("That file isn't a Floe listening history backup.")
        }
        if (root.optString("format") != FORMAT) throw IllegalArgumentException("That file isn't a Floe listening history backup.")
        if (root.optInt("version") > VERSION) throw IllegalArgumentException("That backup is from a newer Floe. Update Floe to restore it.")
        val list = root.optJSONArray("plays") ?: JSONArray()
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val songId = o.optString("songId").ifEmpty { return@mapNotNull null }
            val startedAt = o.optLong("startedAt", -1).takeIf { it > 0 } ?: return@mapNotNull null
            Play(
                songId = songId,
                title = o.optString("title"),
                artist = o.optString("artist"),
                artistId = o.str("artistId"),
                album = o.optString("album"),
                albumId = o.str("albumId"),
                coverArt = o.str("coverArt"),
                genre = o.str("genre"),
                durationSec = o.optInt("durationSec"),
                startedAt = startedAt,
                listenedMs = o.optLong("listenedMs"),
                counted = o.optBoolean("counted"),
                context = o.str("context"),
            )
        }
    }

    /** The listens in [backup] that [have] doesn't (the same song started at the same moment). */
    fun newOnes(have: List<Play>, backup: List<Play>): List<Play> {
        val seen = have.mapTo(HashSet()) { it.songId to it.startedAt }
        return backup.filter { seen.add(it.songId to it.startedAt) }
    }

    private fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }
}
