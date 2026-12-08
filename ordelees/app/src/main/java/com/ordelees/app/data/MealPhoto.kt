package com.ordelees.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Meal photos: taken into the cache, then shrunk and turned upright for Gemini. */
object MealPhoto {
    private const val LONG_EDGE = 1280

    fun dir(context: Context) = File(context.cacheDir, "photos").apply { mkdirs() }

    /** Where the camera app writes a new photo. */
    fun captureFile(context: Context) = File(dir(context), "capture.jpg")

    /**
     * Copies the photo at [uri] into the cache as an upright JPEG no bigger than
     * [LONG_EDGE] pixels on its long edge, and returns the file. Blocking.
     */
    fun prepare(context: Context, uri: Uri): File {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Measuring only fills in [bounds]; decodeStream itself always returns null then.
        val stream = resolver.openInputStream(uri) ?: error("Couldn't open the photo")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("That file isn't a photo")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= LONG_EDGE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Couldn't read the photo")
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val upright = rotate(decoded, orientation)
        val scale = LONG_EDGE.toFloat() / max(upright.width, upright.height)
        val sized = if (scale < 1f) {
            Bitmap.createScaledBitmap(upright, (upright.width * scale).roundToInt(), (upright.height * scale).roundToInt(), true)
        } else upright
        val out = File(dir(context), "meal-${System.currentTimeMillis()}.jpg")
        dir(context).listFiles { f -> f.name.startsWith("meal-") }?.forEach { it.delete() }
        out.outputStream().use { sized.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return out
    }

    private fun rotate(b: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return b
        }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }
}
