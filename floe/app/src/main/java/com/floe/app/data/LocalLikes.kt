package com.floe.app.data

import android.content.Context
import com.floe.app.api.Song
import com.floe.app.api.Starred
import org.json.JSONObject

/**
 * Likes kept on the phone, for songs on servers that can't keep them. Bandcamp's Subsonic
 * server is one: it answers getStarred2 with an error, so its liked songs never come back, and it
 * turns down unstar. Each like is kept by the song's id as Floe knows it (with its server's key),
 * on or off, with the song itself so Liked songs can show it.
 */
class LocalLikes(context: Context) {
    private val prefs = context.getSharedPreferences("local_likes", Context.MODE_PRIVATE)
    private val lock = Any()

    private fun read(): JSONObject = runCatching { JSONObject(prefs.getString("likes", null) ?: "{}") }.getOrDefault(JSONObject())

    /** Each song's like as last set here: these win over what a server says. */
    fun overrides(): Map<String, Boolean> = synchronized(lock) {
        val all = read()
        all.keys().asSequence().associateWith { all.optJSONObject(it)?.optBoolean("on") ?: false }
    }

    /** Likes ([on]) or unlikes the song [id]; [song], where known, is kept to list it. */
    fun set(id: String, on: Boolean, song: Song?) = synchronized(lock) {
        val all = read()
        val kept = all.optJSONObject(id)?.optJSONObject("song")
        all.put(id, JSONObject().apply {
            put("on", on)
            put("at", System.currentTimeMillis())
            (song?.toJson() ?: kept)?.let { put("song", it) }
        })
        prefs.edit().putString("likes", all.toString()).apply()
    }

    /** What can be liked here, for [Sync]: each like holds the thing itself under its kind. */
    val kinds = listOf("song")

    /** Every like of [kind] as it's kept, by id, for [Sync]. */
    fun entries(kind: String): Map<String, JSONObject> = synchronized(lock) {
        val all = read()
        all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toMap()
    }

    /** Puts a like from another device, or with null takes it away, for [Sync]. */
    fun put(kind: String, id: String, like: JSONObject?) = synchronized(lock) {
        val all = read()
        if (like == null) all.remove(id) else all.put(id, like)
        prefs.edit().putString("likes", all.toString()).apply()
    }

    /** [s] with the songs liked here added (newest first) and those unliked here taken out. */
    fun applyTo(s: Starred): Starred {
        val all = synchronized(lock) { read() }
        if (all.length() == 0) return s
        val entries = all.keys().asSequence().mapNotNull { id -> all.optJSONObject(id)?.let { id to it } }.toList()
        val off = entries.filter { !it.second.optBoolean("on") }.mapTo(HashSet()) { it.first }
        val shown = s.songs.filter { it.id !in off }
        val have = shown.mapTo(HashSet()) { it.id }
        val liked = entries
            .filter { it.second.optBoolean("on") && it.first !in have }
            .sortedByDescending { it.second.optLong("at") }
            .mapNotNull { (_, e) ->
                e.optJSONObject("song")?.let { o ->
                    runCatching {
                        val at = e.optLong("at")
                        Song.from(o).copy(starred = true, starredAt = if (at > 0) java.time.Instant.ofEpochMilli(at).toString() else "")
                    }.getOrNull()
                }
            }
        // In with the server's likes by when each was liked, newest first; a like with no date
        // stays where its server put it.
        return Starred(s.artists, s.albums, (liked + shown).sortedByDescending { it.starredAt })
    }
}
