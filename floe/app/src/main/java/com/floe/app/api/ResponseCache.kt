package com.floe.app.api

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * The server's last answers to calls that only read (albums, artists, playlists…), kept on
 * the phone so a screen can show them at once and then refresh. Keyed by the call and its
 * parameters, not the sign-in, so nothing secret is in the names.
 */
class ResponseCache(private val dir: File) {
    private fun file(method: String, params: List<Pair<String, Any?>>): File {
        val key = method + "?" + params.filter { it.second != null }.joinToString("&") { "${it.first}=${it.second}" }
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.json")
    }

    fun read(method: String, params: List<Pair<String, Any?>>): String? = runCatching {
        val f = file(method, params)
        // Not here yet: the other Floe app may have it, if it's signed in to the same server as the same user.
        if (!f.isFile && dir.name == "responses") com.floe.app.data.SharedCache.fill("f/responses/${f.name}", f, sameServer = true)
        f.takeIf { it.isFile }?.readText()
    }.getOrNull()

    fun write(method: String, params: List<Pair<String, Any?>>, body: String) {
        runCatching {
            dir.mkdirs()
            val f = file(method, params)
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(body)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun clear() { runCatching { dir.deleteRecursively() } }

    companion object {
        /** Calls that only read, whose answers are worth keeping. */
        val KEPT = setOf(
            "getAlbumList2", "getAlbum", "getArtists", "getArtist", "getArtistInfo2", "getGenres",
            "getPlaylists", "getPlaylist", "getStarred2", "getSongsByGenre", "getTopSongs",
        )
    }
}

/** In a coroutine with this, [Subsonic.call] answers only from [ResponseCache], or throws [NotKept]. */
object FromPhoneOnly : AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<FromPhoneOnly>
}

class NotKept : IOException("Not kept on the phone yet.")
