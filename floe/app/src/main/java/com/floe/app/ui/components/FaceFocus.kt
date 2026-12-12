package com.floe.app.ui.components

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.drawable.BitmapDrawable
import android.media.FaceDetector
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where to keep a photo in view when it's cut off: [y] is how far down the picture its face (or
 * the biggest of its faces) sits, from 0 at the top to 1 at the bottom, or null when no face was
 * found. [aspect] is the picture's height over its width.
 */
data class PhotoFocus(val y: Float?, val aspect: Float)

private val focuses = LruCache<String, PhotoFocus>(200)

/**
 * The [PhotoFocus] of a photo, once it's looked at (null until then). Faces are found on the
 * phone, with Android's own face finder; nothing goes anywhere.
 */
@Composable
fun rememberPhotoFocus(coverArt: String?): PhotoFocus? {
    val app = LocalFloe.current
    val context = LocalContext.current
    val picked = coverArt?.let { app.artwork.of(it) }
    val key = coverArt?.let { "$it|${picked.orEmpty()}" }
    var focus by remember(key) { mutableStateOf(key?.let { focuses.get(it) }) }
    LaunchedEffect(key) {
        if (coverArt == null || key == null || focus != null) return@LaunchedEffect
        val server = app.settings.server.value ?: return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(picked?.let(com.floe.app.api.ArtworkSources::wikimediaSized) ?: server.coverUrl(coverArt, COVER_LARGE))
            .size(480)
            .allowHardware(false)
            .build()
        val bitmap = (runCatching { context.imageLoader.execute(request).drawable }.getOrNull() as? BitmapDrawable)?.bitmap
            ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) { runCatching { findFocus(bitmap) }.getOrNull() } ?: return@LaunchedEffect
        focuses.put(key, found)
        focus = found
    }
    return focus
}

private fun findFocus(source: Bitmap): PhotoFocus {
    val aspect = source.height.toFloat() / source.width.coerceAtLeast(1)
    // The face finder wants an even width and 565 colour.
    val w = (source.width and 1.inv()).coerceAtLeast(2)
    val h = source.height.coerceAtLeast(2)
    val small = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
    android.graphics.Canvas(small).drawBitmap(source, 0f, 0f, null)
    val faces = arrayOfNulls<FaceDetector.Face>(4)
    val count = FaceDetector(w, h, faces.size).findFaces(small, faces)
    small.recycle()
    val face = faces.take(count).filterNotNull().filter { it.confidence() >= 0.3f }.maxByOrNull { it.eyesDistance() }
        ?: return PhotoFocus(null, aspect)
    val mid = PointF().also(face::getMidPoint)
    // The point between the eyes, moved down a little to the middle of the face.
    val y = (mid.y + face.eyesDistance() * 0.45f) / h
    return PhotoFocus(y.coerceIn(0f, 1f), aspect)
}

/**
 * How far to move a photo [photoHeight] tall up (a negative offset), so its face sits [at] the
 * given share down a header [headerHeight] tall, never leaving a gap above or inside the header
 * (and keeping at least [below] of the photo under the page beneath it).
 * Without a face, the top third of the photo, where faces usually are, is kept in view.
 */
fun photoOffset(focusY: Float?, photoHeight: Float, headerHeight: Float, below: Float = 0f, at: Float = 0.42f): Float {
    val y = focusY ?: 0.3f
    return (headerHeight * at - y * photoHeight).coerceIn(minOf(0f, headerHeight + below - photoHeight), 0f)
}

/**
 * Where you've moved an artist's photo to by hand (Move the photo), as a [PhotoFocus.y]: the
 * share of the way down the photo that sits in the header. Kept on the phone, by artist.
 */
object PhotoMoves {
    private var prefs: android.content.SharedPreferences? = null
    private val moves = androidx.compose.runtime.mutableStateMapOf<String, Float>()

    fun load(context: android.content.Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("photo_moves", android.content.Context.MODE_PRIVATE)
        p.all.forEach { (k, v) -> (v as? Float)?.let { moves[k] = it } }
        prefs = p
    }

    fun of(artistId: String): Float? = moves[artistId]

    /** Null puts the photo back where Floe places it. */
    fun set(artistId: String, y: Float?) {
        if (y == null) {
            moves.remove(artistId)
            prefs?.edit()?.remove(artistId)?.apply()
        } else {
            moves[artistId] = y.coerceIn(0f, 1f)
            prefs?.edit()?.putFloat(artistId, y.coerceIn(0f, 1f))?.apply()
        }
    }
}

/** The [PhotoFocus.y] that puts a photo at [offset] (from [photoOffset]); its reverse. */
fun focusFor(offset: Float, photoHeight: Float, headerHeight: Float, at: Float = 0.42f): Float =
    ((headerHeight * at - offset) / photoHeight).coerceIn(0f, 1f)
