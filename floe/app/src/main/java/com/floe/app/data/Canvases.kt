package com.floe.app.data

import android.content.Context
import android.net.Uri
import com.floe.app.api.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Background videos for the player, as Spotify's Canvas: a short clip you pick from the phone
 * for a song, or for a whole album, kept in Floe's own files and looped silently behind the
 * player while it plays. A song's own video wins over its album's.
 */
object Canvases {
    /** The biggest clip Floe keeps, so one long film doesn't fill the phone. */
    const val MAX_BYTES = 200L * 1024 * 1024

    private val _version = MutableStateFlow(0)
    /** Goes up with each change, so the player looks again. */
    val version: StateFlow<Int> = _version

    /** The key of what a video is being picked for ("song-<id>" or "album-<id>"); the picker opens when it's set. */
    val request = MutableStateFlow<String?>(null)

    fun songKey(id: String) = "song-$id"
    fun albumKey(id: String) = "album-$id"

    private fun dir(context: Context) = File(context.filesDir, "canvas")

    private fun fileOf(context: Context, key: String) =
        File(dir(context), key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".mp4")

    fun has(context: Context, key: String) = fileOf(context, key).isFile

    /** The video to show behind [song]: its own, else its album's; null if neither. */
    fun fileFor(context: Context, song: Song): File? =
        fileOf(context, songKey(song.id)).takeIf { it.isFile }
            ?: song.albumId?.let { fileOf(context, albumKey(it)) }?.takeIf { it.isFile }

    /** Copies the picked video in as [key]'s; false when it's too big or can't be read. */
    suspend fun set(context: Context, key: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val target = fileOf(context, key)
        val part = File(target.parentFile, target.name + ".part")
        runCatching {
            target.parentFile?.mkdirs()
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        copied += n
                        if (copied > MAX_BYTES) error("too big")
                        out.write(buffer, 0, n)
                    }
                }
            } ?: error("unreadable")
            if (!part.renameTo(target)) error("couldn't keep it")
            _version.value++
            true
        }.getOrElse {
            part.delete()
            false
        }
    }

    fun remove(context: Context, key: String) {
        fileOf(context, key).delete()
        _version.value++
    }
}
