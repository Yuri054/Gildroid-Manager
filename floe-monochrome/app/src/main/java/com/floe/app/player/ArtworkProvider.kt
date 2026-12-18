package com.floe.app.player

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.floe.app.FloeApp
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Covers for the player's songs, as content:// addresses. Android Auto, and other apps showing
 * what's playing, only load pictures from content:// (not the server's web address, which also
 * carries your sign-in), so this fetches a cover from the server once, keeps it on the phone and
 * hands it out from there. It only gives out covers, by their id: nothing else can be asked for.
 */
class ArtworkProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException("No context")
        val coverArt = uri.lastPathSegment?.takeIf { uri.pathSegments.firstOrNull() == "cover" }
            ?: throw FileNotFoundException("Not a cover: $uri")
        val file = cached(context, coverArt) ?: throw FileNotFoundException("No cover for $coverArt")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val MAX_FILES = 400

        /** The content:// address of a cover, for the player and Android Auto. */
        fun uri(context: Context, coverArt: String): Uri =
            Uri.Builder().scheme("content").authority(context.packageName + ".artwork").appendPath("cover").appendPath(coverArt).build()

        /** The cover on the phone, fetching it first if it isn't there yet; null if it can't be had. */
        private fun cached(context: Context, coverArt: String): File? {
            val app = context.applicationContext as? FloeApp ?: return null
            // A picture you've picked stands in for the server's cover.
            val picked = runCatching { Items.artwork(coverArt) }.getOrNull()
            val server = app.settings.server.value
            val address = picked ?: server?.coverUrl(coverArt, 600) ?: return null
            // Keyed by what it is, not the address (which carries a fresh sign-in each time).
            val key = sha1((picked ?: "server:${server?.url}") + "|" + coverArt)
            val dir = File(context.cacheDir, "player-art").apply { mkdirs() }
            val file = File(dir, "$key.jpg")
            if (file.length() > 0) return file
            return synchronized(this) {
                if (file.length() > 0) return@synchronized file
                val part = File(dir, "$key.part")
                val ok = runCatching {
                    val connection = URL(address).openConnection() as HttpURLConnection
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 15_000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "Floe")
                    try {
                        if (connection.responseCode !in 200..299) return@runCatching false
                        if (connection.contentType?.startsWith("image") == false) return@runCatching false
                        connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
                        part.length() > 0 && part.renameTo(file)
                    } finally {
                        connection.disconnect()
                    }
                }.getOrDefault(false)
                part.delete()
                trim(dir)
                file.takeIf { ok && it.length() > 0 }
            }
        }

        /** Keeps the most recently fetched covers, so they don't fill the phone. */
        private fun trim(dir: File) {
            val files = dir.listFiles { f -> f.name.endsWith(".jpg") } ?: return
            if (files.size <= MAX_FILES) return
            files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
        }

        private fun sha1(text: String): String =
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
