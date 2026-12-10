package com.floe.app.api

import java.util.concurrent.ConcurrentHashMap

/**
 * Each album's cover id, so a song shows its album's cover. Navidrome gives every song its own
 * cover id even when the picture is the album's, which would fetch and keep the same picture
 * again for each song (and Save all covers only saves albums'). Filled as albums are read, and
 * kept on the phone by the app.
 */
object AlbumCovers {
    private val map = ConcurrentHashMap<String, String>()

    /** Whether there's something new to keep since the last [dump]. */
    @Volatile var changed = false
        private set

    fun note(albumId: String, coverArt: String?) {
        if (coverArt != null && map.put(albumId, coverArt) != coverArt) changed = true
    }

    fun of(albumId: String?): String? = albumId?.let { map[it] }

    /** Lines of "album id<TAB>cover id", as [dump] writes them. */
    fun load(lines: List<String>) {
        for (line in lines) {
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.lastIndex) map.putIfAbsent(line.substring(0, tab), line.substring(tab + 1))
        }
    }

    fun dump(): String {
        changed = false
        return map.entries.joinToString("\n") { "${it.key}\t${it.value}" }
    }

    fun clear() {
        map.clear()
        changed = true
    }
}
