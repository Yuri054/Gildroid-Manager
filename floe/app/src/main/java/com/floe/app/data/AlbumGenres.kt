package com.floe.app.data

import android.content.Context
import com.floe.app.api.Subsonic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Albums' genres as the server tags them, kept on the phone, for listens logged without one.
 * Before 1.8.2 the player dropped a song's genre on the way in, so its listens were logged with
 * none; stats and Rewind look their album up here instead.
 */
object AlbumGenres {
    // "" marks an album looked up that has no genre.
    private val known = ConcurrentHashMap<String, String>()
    private var prefs: android.content.SharedPreferences? = null
    private val lock = Mutex()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun load(context: Context) {
        val p = context.getSharedPreferences("album-genres", Context.MODE_PRIVATE)
        prefs = p
        p.all.forEach { (k, v) -> (v as? String)?.let { known[k] = it } }
    }

    /** The genre album [albumId] is tagged with, if it's been looked up and has one. */
    fun of(albumId: String?): String? = albumId?.let { known[it] }?.ifEmpty { null }

    /** Looks up the albums of [plays] logged without a genre that aren't known yet. */
    suspend fun fill(api: Subsonic, plays: List<Play>) {
        // Monochrome's albums (in listens brought in from Floe Monochrome) aren't the server's to look up.
        val missing = plays.asSequence().filter { it.genre.isNullOrBlank() }.mapNotNull { it.albumId }
            .filter { !OnlyOnMonochrome.isMonochrome(it) }
            .filter { !known.containsKey(it) }.distinct().take(400).toList()
        if (missing.isEmpty() || lock.isLocked) return
        lock.withLock {
            var added = 0
            for (id in missing) {
                if (known.containsKey(id)) continue
                // A failed lookup (offline, say) is left to try again another time.
                val detail = runCatching { api.album(id) }.getOrNull() ?: continue
                val genre = (listOf(detail.album.tagGenre, detail.album.genre) + detail.songs.flatMap { listOf(it.tagGenre, it.genre) })
                    .firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                known[id] = genre
                prefs?.edit()?.putString(id, genre)?.apply()
                if (++added % 25 == 0) _version.value++
            }
            if (added > 0) _version.value++
        }
    }
}
