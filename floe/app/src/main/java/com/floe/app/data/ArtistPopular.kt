package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.Artist
import com.floe.app.api.FromPhoneOnly
import com.floe.app.data.PopularSongs.quietly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * An artist page's Popular, Fans also like and About. Popular shows at once as it was last time,
 * then is looked up again; nothing waits for anything it doesn't need ([PopularSongs.find]).
 */
class ArtistPopular(app: FloeApp) {
    private val app = app
    // Named as the server's answers are, so it's cleared, measured and left out of backups with them.
    private val store = PopularStore(app.filesDir.resolve("responses-popular"))
    /** When each was last looked up in full, so going back and forth doesn't keep asking. */
    private val lookedUp = HashMap<String, Long>()

    private fun key(id: String): String {
        val s = app.settings
        return listOf(s.server.value?.url, s.server.value?.user, s.globalCounts.value, id).joinToString("|")
    }

    /** What's in memory for the artist [id], for the page's first frame. */
    fun now(id: String): ArtistExtras? = store.now(key(id))

    /** What was shown last time, from the phone. */
    suspend fun saved(id: String): ArtistExtras? {
        val k = key(id)
        store.now(k)?.let { return it }
        val hidden = app.library.hidden.value.keys
        val (popular, _) = withContext(Dispatchers.IO) { store.read(k) } ?: return null
        return ArtistExtras(popular.songs.filter { it.albumId !in hidden }, counts = popular.counts).also { store.keep(k, it) }
    }

    fun forget() { lookedUp.clear(); store.forget() }

    /** Looks it all up, telling [show] each time there's more. Call it on the main thread. */
    suspend fun load(artist: Artist, show: (ArtistExtras) -> Unit) {
        val api = app.api ?: return
        val id = artist.id
        val k = key(id)
        if (System.currentTimeMillis() - (lookedUp[k] ?: 0L) < AGAIN_MS && store.now(k) != null) return
        var at = store.now(k) ?: ArtistExtras()
        var liked: Set<String>? = null
        fun change(next: ArtistExtras) {
            // The server's top songs may come without your likes on them.
            val likes = liked
            at = if (likes == null) next else next.copy(popular = next.popular.map { s -> if (s.starred == (s.id in likes)) s else s.copy(starred = s.id in likes) })
            store.keep(k, at)
            show(at)
        }
        var settled = false
        coroutineScope {
            // Nothing from last time: the server's own list, if the phone kept it.
            if (at.popular.isEmpty()) launch {
                val kept = quietly { withContext(FromPhoneOnly) { api.topSongs(artist.name, PopularSongs.SHOWN) } }
                if (!kept.isNullOrEmpty() && at.popular.isEmpty()) change(at.copy(popular = kept))
            }
            launch {
                if (at.info == null) quietly { withContext(FromPhoneOnly) { api.artistInfo(id, 12) } }?.let { change(at.copy(info = it, similar = it.similar)) }
                quietly { api.artistInfo(id, 12) }?.let { change(at.copy(info = it, similar = it.similar)) }
            }
            launch {
                liked = quietly { api.starred().songs.mapTo(HashSet()) { it.id } }
                if (liked != null && at.popular.isNotEmpty()) change(at)
            }
            PopularSongs.find(
                weigh = app.settings.globalCounts.value,
                top = { quietly { api.topSongs(artist.name, PopularSongs.SHOWN) } },
                all = {
                    quietly { api.searchSongs(artist.name, 500) }
                        ?.filter { it.artistId == id || it.artist.equals(artist.name, ignoreCase = true) }
                },
                counts = { songs -> quietly { app.globalCounts.of(id, artist.name, songs, artist.musicBrainzId) } },
            ) { found, final ->
                if (!final) {
                    if (at.popular.isEmpty()) change(at.copy(popular = found.songs))
                    return@find
                }
                settled = true
                // The play counts or the server couldn't be asked: last time's list is the better one.
                val worse = at.popular.isNotEmpty() && (found.songs.isEmpty() || (found.counts?.songs.isNullOrEmpty() && !at.counts?.songs.isNullOrEmpty()))
                if (worse) return@find
                change(at.copy(popular = found.songs, counts = found.counts))
                if (found.songs.isNotEmpty()) withContext(Dispatchers.IO) { store.write(k, found) }
            }
        }
        if (settled) lookedUp[k] = System.currentTimeMillis()
    }

    private companion object {
        const val AGAIN_MS = 10 * 60 * 1000L
    }
}
