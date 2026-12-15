package com.floe.app.data

import android.content.Context

/**
 * When the phone first saw each album of a server whose added dates can't be trusted (none, or
 * every album stamped with the moment it was asked): the closest thing to when it was added.
 * The albums Floe finds in its first hour of looking count as old, so they don't jump ahead of the rest.
 */
class AlbumsSeen(context: Context) {
    private val prefs = context.getSharedPreferences("albums_seen", Context.MODE_PRIVATE)

    /** When each of server [key]'s [ids] was first seen, noting the new ones now. */
    @Synchronized
    fun of(key: String, ids: List<String>): Map<String, Long> {
        val now = System.currentTimeMillis()
        val started = prefs.getLong("started:$key", now)
        // For the first hour, albums turning up further down the list are old ones too.
        val fresh = now - started > 60 * 60_000
        val edit = prefs.edit()
        val out = ids.associateWith { id ->
            prefs.getLong("$key|$id", -1L).takeIf { it >= 0 } ?: (if (fresh) now else 0L).also { edit.putLong("$key|$id", it) }
        }
        edit.putLong("started:$key", started).apply()
        return out
    }
}
