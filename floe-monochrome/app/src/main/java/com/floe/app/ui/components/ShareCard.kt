package com.floe.app.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.floe.app.FloeApp
import com.floe.app.api.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A song as a picture to share, sized for stories (1080x1920): its cover on the cover's own
 * colour, the title and artist, and, if you chose some, a few lines of its lyrics in a card,
 * as Spotify's. Opens Android's share sheet with it.
 */
object ShareCard {
    private const val W = 1080
    private const val H = 1920

    fun share(app: FloeApp, context: Context, song: Song, lines: List<String> = emptyList()) {
        app.scope.launch {
            val file = runCatching { withContext(Dispatchers.Default) { draw(app, context, song, lines) } }
                .onFailure { app.say("Couldn't make the picture") }
                .getOrNull() ?: return@launch
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, "${song.title} by ${song.artist}")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(Intent.createChooser(send, "Share ${song.title}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private suspend fun cover(app: FloeApp, context: Context, song: Song): Bitmap? {
        val art = song.coverArt ?: return null
        val server = app.settings.server.value
        val address = app.artwork.of(art)?.let(com.floe.app.api.ArtworkSources::wikimediaSized)
            ?: if (art.startsWith("https://")) art
            else if (com.floe.app.api.Monochrome.isId(art)) return null
            else server?.coverUrl(art, 800) ?: return null
        val request = ImageRequest.Builder(context).data(address).size(800).allowHardware(false).build()
        return (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
    }

    private suspend fun draw(app: FloeApp, context: Context, song: Song, lines: List<String>): File {
        val art = cover(app, context, song)
        val base = art?.let { b ->
            val p = Palette.from(b).maximumColorCount(16).generate()
            (p.darkVibrantSwatch ?: p.dominantSwatch ?: p.darkMutedSwatch)?.rgb
        } ?: 0xFF2A2A2A.toInt()
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        // The cover's colour, darkening downward.
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H.toFloat(), base, darker(base, 0.35f), Shader.TileMode.CLAMP)
        })
        val withLines = lines.isNotEmpty()
        val side = if (withLines) 380f else 760f
        val top = if (withLines) 260f else 380f
        val left = (W - side) / 2f
        val rect = RectF(left, top, left + side, top + side)
        val clip = Path().apply { addRoundRect(rect, 28f, 28f, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        if (art != null) c.drawBitmap(art, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        else c.drawRect(rect, Paint().apply { color = 0xFF3A3A3A.toInt() })
        c.restore()
        var y = rect.bottom + 70f
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 64f; typeface = Typeface.DEFAULT_BOLD }
        val artist = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 44f }
        y = text(c, song.title, title, y, maxLines = 2) + 12f
        y = text(c, song.artist, artist, y, maxLines = 1)
        if (withLines) {
            // The lines in a lighter card under the song.
            val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 60f; typeface = Typeface.DEFAULT_BOLD }
            val inner = W - 2 * 120
            val layout = StaticLayout.Builder.obtain(lines.joinToString("\n"), 0, lines.joinToString("\n").length, words, inner)
                .setLineSpacing(14f, 1f).setMaxLines(10).setEllipsize(TextUtils.TruncateAt.END).build()
            val cardTop = y + 70f
            val card = RectF(80f, cardTop, W - 80f, cardTop + layout.height + 120f)
            c.drawRoundRect(card, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
            c.save()
            c.translate(120f, cardTop + 60f)
            layout.draw(c)
            c.restore()
        }
        // "Floe" at the foot.
        val mark = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); textSize = 40f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        c.drawText("Floe", W / 2f, H - 120f, mark)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "share-card.png")
        file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Draws [s] centred from [y], up to [maxLines]; returns where it ends. */
    private fun text(c: Canvas, s: String, paint: TextPaint, y: Float, maxLines: Int): Float {
        val width = W - 2 * 100
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
        c.save()
        c.translate(100f, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
    }

    private fun darker(rgb: Int, by: Float): Int {
        val f = 1f - by
        val r = ((rgb shr 16 and 0xFF) * f).toInt()
        val g = ((rgb shr 8 and 0xFF) * f).toInt()
        val b = ((rgb and 0xFF) * f).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
