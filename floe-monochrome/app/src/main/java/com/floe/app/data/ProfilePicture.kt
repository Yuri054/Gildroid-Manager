package com.floe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.media.ExifInterface
import java.io.File

/** Your profile picture: a square photo kept in the app's own files, shown in the avatar circle. */
object ProfilePicture {
    private const val SIDE = 512

    fun file(context: Context) = File(context.filesDir, "profile.jpg")

    /**
     * Copies the photo at [uri] in as the profile picture: turned upright, cropped to its centre
     * square and scaled to [SIDE] pixels. Slow; call it off the main thread.
     */
    fun save(context: Context, uri: Uri) = saveSquare(context, uri, file(context))

    /** Copies the photo at [uri] to [into] as an upright, centre-cropped square of [SIDE] pixels. Slow. */
    fun saveSquare(context: Context, uri: Uri, into: File) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Measuring only: decodeStream returns null here by design, and fills in [bounds].
        val stream = resolver.openInputStream(uri) ?: error("Couldn't open that picture.")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("That doesn't look like a picture Floe can read.")
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIDE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: error("Couldn't read that picture.")
        val turn = runCatching {
            resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        val side = minOf(decoded.width, decoded.height)
        val scale = SIDE.toFloat() / side
        val matrix = Matrix().apply { postScale(scale, scale); postRotate(turn) }
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side, matrix, true)
        into.parentFile?.mkdirs()
        into.outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    fun remove(context: Context) { file(context).delete() }
}
