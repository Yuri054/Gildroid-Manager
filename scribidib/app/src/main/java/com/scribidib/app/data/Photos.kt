package com.scribidib.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Pictures attached to entries, such as photos of a page from a paper journal.
 * Each is stored once in the app's private files, upright and scaled to at most
 * [MAX_SIZE] pixels on its long side, which keeps handwriting sharp at a fraction
 * of a camera photo's size. Decoded images are cached by the size they're shown at.
 */
class Photos(context: Context) {
    private val resolver = context.contentResolver
    private val dir = File(context.filesDir, "photos")

    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun file(name: String) = File(dir, name)

    /** Copies the picture at [uri] into the journal and returns its name. */
    suspend fun add(uri: Uri): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("That picture couldn't be read.")
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), MAX_SIZE)
        }
        val decoded = open(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("That picture couldn't be read.")
        val orientation = runCatching {
            open(uri).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val upright = uprightAndScaled(decoded, orientation, MAX_SIZE)

        dir.mkdirs()
        val name = UUID.randomUUID().toString() + ".jpg"
        val tmp = File(dir, "$name.tmp")
        tmp.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        if (!tmp.renameTo(file(name))) throw IOException("The picture couldn't be saved.")
        upright.recycle()
        name
    }

    /** Stores a photo from a backup under its own name, unless it's already here. */
    fun restore(name: String, input: InputStream) {
        if (!isValidName(name)) return
        val target = file(name)
        if (target.exists()) return
        dir.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.outputStream().use { input.copyTo(it) }
        tmp.renameTo(target)
    }

    fun delete(name: String) {
        if (!isValidName(name)) return
        file(name).delete()
        cache.snapshot().keys.filter { it.startsWith(name) }.forEach(cache::remove)
    }

    /**
     * Removes files no entry refers to, left by a removal that was interrupted.
     * Recent files are kept, as they may belong to an entry that's being written.
     */
    fun cleanUp(referenced: Set<String>) {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles()?.forEach { f ->
            if (f.name !in referenced && f.lastModified() < cutoff) f.delete()
        }
    }

    /** The photo decoded to at most about [maxSize] pixels on its long side, or null if it's missing. */
    suspend fun load(name: String, maxSize: Int): Bitmap? {
        val key = "$name@$maxSize"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = file(name)
            if (!f.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), maxSize)
            }
            BitmapFactory.decodeFile(f.path, options)?.also { cache.put(key, it) }
        }
    }

    private fun open(uri: Uri): InputStream =
        resolver.openInputStream(uri) ?: throw IOException("That picture couldn't be opened.")

    companion object {
        const val MAX_SIZE = 2400
        private const val QUALITY = 88
        private val NAME = Regex("""[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.jpg""")

        /** Only names this class makes, so a backup can't write outside the photos folder. */
        fun isValidName(name: String) = NAME.matches(name)

        /** The largest power of two that keeps [size] at or above [target] after sampling. */
        fun sampleSize(size: Int, target: Int): Int {
            var sample = 1
            while (size / (sample * 2) >= target) sample *= 2
            return sample
        }

        private fun uprightAndScaled(source: Bitmap, orientation: Int, maxSize: Int): Bitmap {
            val m = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            }
            val long = maxOf(source.width, source.height)
            if (long > maxSize) {
                val s = maxSize.toFloat() / long
                m.postScale(s, s)
            }
            if (m.isIdentity) return source
            val result = Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
            if (result !== source) source.recycle()
            return result
        }
    }
}
