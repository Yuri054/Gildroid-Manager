package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Lyrics
import com.floe.app.api.LyricsSources
import com.floe.app.api.Song
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Finds a song's lyrics: the server's first, then LRCLIB if that's allowed. Kept in memory for the session. */
class LyricsRepo(private val app: FloeApp) {
    private val found = object : LinkedHashMap<String, Lyrics?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lyrics?>?) = size > 100
    }
    private val lock = Mutex()

    /** Null when neither has them. */
    suspend fun of(song: Song): Lyrics? {
        val online = app.settings.lyricsOnline.value
        val key = "${song.id}|$online"
        lock.withLock { if (found.containsKey(key)) return found[key] }
        val api = app.api
        val lyrics = (if (api != null) LyricsSources.fromServer(api, song) else null)
            ?: if (online) runCatching { LyricsSources.fromLrclib(song) }.getOrNull() else null
        lock.withLock { found[key] = lyrics }
        // Whatever's found becomes searchable by its words.
        if (lyrics != null) runCatching { app.lyricsIndex.put(song, lyrics) }
        return lyrics
    }

    fun forget() { found.clear() }
}
