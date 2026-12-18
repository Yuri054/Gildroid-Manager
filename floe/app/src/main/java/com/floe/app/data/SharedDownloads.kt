package com.floe.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import com.floe.app.FloeApp
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands this app's downloaded songs to the other Floe app (see [SharedCache]), so a song
 * downloaded in one needn't come from the server again in the other: the other app asks here
 * before downloading, and copies it into its own downloads.
 *
 * - `content://<package>.shareddownloads/q/<song id>`: one row, "kbps", the quality it's kept
 *   at, or no rows when it isn't downloaded (fully) here.
 * - `content://<package>.shareddownloads/d/<song id>@<kbps>`: the song's bytes.
 *
 * Downloads are kept in Media3's cache, which only this app's own process can read safely, so
 * this runs in the app's main process (and starts it, when the other app asks).
 */
@OptIn(UnstableApi::class)
class SharedDownloadsProvider : ContentProvider() {
    override fun onCreate() = true

    private val app get() = context?.applicationContext as? FloeApp

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val app = app ?: return null
        if (!SharedCache.trusted(app)) throw SecurityException("Not shared with this app")
        val seg = uri.pathSegments
        if (seg.size != 2 || seg[0] != "q") return null
        val id = seg[1]
        val cursor = MatrixCursor(arrayOf("kbps"))
        val kbps = app.downloads.songs.value[id] ?: return cursor
        if (complete(app, "$id@$kbps")) cursor.addRow(arrayOf<Any>(kbps))
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("Read only")
        val app = app ?: return null
        if (!SharedCache.trusted(app)) throw SecurityException("Not shared with this app")
        val seg = uri.pathSegments
        if (seg.size != 2 || seg[0] != "d") throw FileNotFoundException()
        val key = seg[1]
        val id = key.substringBeforeLast('@')
        if (app.downloads.songs.value[id]?.let { "$id@$it" } != key || !complete(app, key)) throw FileNotFoundException(key)

        // Copied out of the cache to a file of its own, which goes once it's open.
        val dir = File(app.cacheDir, "shared-downloads").apply { mkdirs() }
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 10 * 60_000) it.delete() }
        val out = File.createTempFile("song", ".part", dir)
        try {
            val source = CacheDataSource(app.downloads.cache, null)
            source.open(DataSpec.Builder().setUri(Uri.parse("floe://download")).setKey(key).build())
            try {
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = source.read(buf, 0, buf.size)
                        if (n == C.RESULT_END_OF_INPUT) break
                        o.write(buf, 0, n)
                    }
                }
            } finally {
                source.close()
            }
            return ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: Exception) {
            throw FileNotFoundException("$key: ${e.message}")
        } finally {
            out.delete()
        }
    }

    /** Whether every byte of [key] is in the downloads (or, when its length isn't known, any). */
    private fun complete(app: FloeApp, key: String): Boolean = runCatching {
        val cache = app.downloads.cache
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        if (length == C.LENGTH_UNSET.toLong()) cache.getCachedBytes(key, 0, C.LENGTH_UNSET.toLong()) > 0
        else cache.getCachedBytes(key, 0, length) >= length
    }.getOrDefault(false)

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
