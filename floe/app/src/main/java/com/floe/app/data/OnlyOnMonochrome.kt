package com.floe.app.data

import android.content.Intent
import com.floe.app.FloeApp
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Music from Monochrome in Floe, which can't play it: listens brought in from Floe Monochrome
 * ([SharedPlays]) name Monochrome's songs, albums and artists ("mc:" ids). Opening one finds the
 * same on your server by name and opens or plays that; if your server hasn't got it, it opens in
 * Floe Monochrome (when it's installed) or says it's only on Monochrome. A queue leaves out the
 * songs that can't be found on your server.
 */
object OnlyOnMonochrome {
    /** The extra Floe Monochrome's main screen opens: "album:<id>", "artist:<id>" or "song:<song JSON>". */
    const val EXTRA = "com.floe.app.OPEN_ITEM"

    fun isMonochrome(id: String?): Boolean = id?.startsWith("mc:") == true

    // Found once a run: a Monochrome id to the server's (or "" when it hasn't got it).
    private val found = ConcurrentHashMap<String, String>()
    private val songsFound = ConcurrentHashMap<String, Song>()
    private val missing = ConcurrentHashMap.newKeySet<String>()
    private val searches = Semaphore(4)

    private fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().removePrefix("the ").trim()

    private fun people(artist: String) = artist.split(", ", " & ", " feat. ", " ft. ").map(::plain).filter { it.isNotEmpty() }.toSet()

    private fun sameArtist(a: String, b: String): Boolean {
        val x = people(a); val y = people(b)
        return x.any { it in y } || (x.isNotEmpty() && y.isNotEmpty() && plain(a) == plain(b))
    }

    /** The server's album that is the Monochrome album [id], by its name and artist in your listens. */
    suspend fun serverAlbum(app: FloeApp, id: String): String? {
        found[id]?.let { return it.ifEmpty { null } }
        val play = app.allPlays.value.orEmpty().lastOrNull { it.albumId == id } ?: withContext(Dispatchers.IO) { app.plays.all() }.lastOrNull { it.albumId == id }
            ?: return null
        val api = app.api ?: return null
        val want = PlayCounts.key(play.album)
        val hit = runCatching { searches.withPermit { api.search("${play.artist.split(", ").first()} ${play.album}", artists = 0, albums = 10, songs = 0) } }
            .getOrNull()?.albums?.firstOrNull { PlayCounts.key(it.name) == want && sameArtist(it.artist, play.artist) }
        found[id] = hit?.id.orEmpty()
        return hit?.id
    }

    /** The server's artist that is the Monochrome artist [id], by their name in your listens. */
    suspend fun serverArtist(app: FloeApp, id: String): String? {
        found[id]?.let { return it.ifEmpty { null } }
        val name = (app.allPlays.value.orEmpty().lastOrNull { it.artistId == id } ?: withContext(Dispatchers.IO) { app.plays.all() }.lastOrNull { it.artistId == id })
            ?.artist?.split(", ")?.first() ?: return null
        val api = app.api ?: return null
        val hit = runCatching { searches.withPermit { api.search(name, artists = 10, albums = 0, songs = 0) } }
            .getOrNull()?.artists?.firstOrNull { plain(it.name) == plain(name) }
        found[id] = hit?.id.orEmpty()
        return hit?.id
    }

    /** The server's copy of the Monochrome song [song]: the same title by a shared artist, much the same length. */
    suspend fun serverSong(app: FloeApp, song: Song): Song? {
        songsFound[song.id]?.let { return it }
        if (song.id in missing) return null
        val api = app.api ?: return null
        val want = PlayCounts.key(song.title)
        val hit = runCatching { searches.withPermit { api.search("${song.artist.split(", ").first()} ${song.title}", artists = 0, albums = 0, songs = 10) } }
            .getOrNull()?.songs?.firstOrNull {
                PlayCounts.key(it.title) == want && sameArtist(it.artist, song.artist) &&
                    (song.duration <= 0 || it.duration <= 0 || kotlin.math.abs(song.duration - it.duration) <= 15)
            }
        if (hit != null) songsFound[song.id] = hit else missing += song.id
        return hit
    }

    /**
     * [songs] with each Monochrome song swapped for the server's copy, and the ones it hasn't got
     * left out (at most a hundred are looked for); with the place of [start] in what's left, or
     * -1 if that one was left out.
     */
    suspend fun playable(app: FloeApp, songs: List<Song>, start: Int): Pair<List<Song>, Int> = coroutineScope {
        val looked = songs.mapIndexed { i, s ->
            if (!isMonochrome(s.id)) async { s }
            else if (i < 100 || i == start) async { serverSong(app, s) }
            else async { null }
        }.awaitAll()
        val out = ArrayList<Song>()
        var at = -1
        looked.forEachIndexed { i, s -> if (s != null) { if (i == start) at = out.size; out += s } }
        out to at
    }

    /** Opens [item] ("album:<id>", "artist:<id>", "song:<JSON>") in Floe Monochrome; false if it isn't installed. */
    fun openThere(app: FloeApp, item: String): Boolean {
        val intent = app.packageManager.getLaunchIntentForPackage(SharedCache.MONOCHROME) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA, item)
        return runCatching { app.startActivity(intent) }.isSuccess
    }

    private fun notHere(app: FloeApp, what: String, item: String) {
        if (openThere(app, item)) app.say("$what is only on Monochrome: opening it in Floe Monochrome")
        else app.say("$what is only on Monochrome. Floe Monochrome can play it")
    }

    /** Opens the Monochrome album [id]: the server's copy with [open], else in Floe Monochrome. */
    fun openAlbum(app: FloeApp, id: String, open: (String) -> Unit) {
        app.scope.launch {
            val mine = serverAlbum(app, id)
            if (mine != null) open(mine) else notHere(app, "That album", "album:$id")
        }
    }

    /** Opens the Monochrome artist [id]: the server's with [open], else in Floe Monochrome. */
    fun openArtist(app: FloeApp, id: String, open: (String) -> Unit) {
        app.scope.launch {
            val mine = serverArtist(app, id)
            if (mine != null) open(mine) else notHere(app, "That artist", "artist:$id")
        }
    }

    /** For a song that was tapped and isn't on the server: plays it in Floe Monochrome. */
    fun playThere(app: FloeApp, song: Song) = notHere(app, "That song", "song:" + song.toJson().toString())

    /** A song brought in a Floe Monochrome intent ([EXTRA]). */
    fun songOf(json: String): Song? = runCatching { Song.from(JSONObject(json)) }.getOrNull()
}
