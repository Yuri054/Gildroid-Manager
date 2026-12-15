package com.floe.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import coil.imageLoader
import coil.request.ImageRequest
import com.floe.app.FloeApp
import com.floe.app.R
import com.floe.app.data.Period
import com.floe.app.data.RewindFacts
import com.floe.app.data.Stats
import com.floe.app.data.StatsResult
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The cards a Rewind can be saved as: each a 1080 × 1920 picture showing different things. */
internal enum class CardDesign(val label: String, val about: String) {
    YEAR("Your year", "Top artists, top songs, minutes and genre"),
    ARTISTS("Top artists", "Your five, with plays and hours"),
    SONGS("Top songs", "Your five, with their covers"),
    NUMBERS("By the numbers", "Minutes, plays, days, streak and more"),
    CLOCK("When you listened", "Your hours and months, charted"),
    ALBUM("Top album", "The one you kept coming back to"),
}

/** What the cards show. */
internal class CardData(val period: Period, val s: StatsResult, val f: RewindFacts, val age: Int?)

private const val W = 1080
private const val H = 1920

private fun argb(c: Long) = c.toInt()
private const val INK_DARK = 0xFF181818
private const val CORAL = 0xFFF0897A
private const val LIME = 0xFFD7F25B
private const val LILAC = 0xFFA990FA
private const val CYAN = 0xFF86E6F2
private const val RED = 0xFFEF4F5E
private const val GREEN = 0xFF55D67E
private const val VIOLET = 0xFF8E6CF3
private const val WHITE = 0xFFFFFFFF

/** Picks a card, shows it, and saves or shares it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardPicker(data: CardData, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val designs = CardDesign.entries
    val made = remember { mutableStateMapOf<CardDesign, Bitmap>() }
    val pager = rememberPagerState { designs.size }
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F1F1F),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp)) {
                Text("Save a card", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.align(Alignment.Center))
                Box(
                    Modifier.align(Alignment.CenterEnd).size(40.dp).clip(CircleShape).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }
            Spacer(Modifier.height(10.dp))
            // Swiping between cards mustn't pull the sheet away: a drag that turns out up or down
            // over the cards is kept here, so only one from the title closes it.
            HorizontalPager(
                pager,
                contentPadding = PaddingValues(horizontal = 84.dp),
                pageSpacing = 14.dp,
                modifier = Modifier.pointerInput(Unit) { detectVerticalDragGestures { change, _ -> change.consume() } },
            ) { i ->
                val design = designs[i]
                LaunchedEffect(design) {
                    if (made[design] == null) runCatching { renderCard(context, app, design, data) }.onSuccess { made[design] = it }
                }
                Box(
                    Modifier.fillMaxWidth().aspectRatio(W.toFloat() / H).clip(RoundedCornerShape(10.dp)).background(Color(0xFF121212)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = made[design]
                    if (bitmap == null) CircularProgressIndicator(color = Color(argb(LIME)))
                    else Image(bitmap.asImageBitmap(), contentDescription = design.label, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(12.dp))
            val design = designs[pager.currentPage]
            Text(design.label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(design.about, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                designs.indices.forEach { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.35f)))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                fun act(share: Boolean) {
                    val bitmap = made[design] ?: return
                    if (busy) return
                    busy = true
                    val name = "floe-rewind-${data.period.key}-${design.name.lowercase()}.png"
                    scope.launch {
                        runCatching { if (share) shareImage(context, bitmap, name) else saveImage(context, bitmap, name) }
                            .onSuccess { if (!share) app.say("Saved to Pictures/Floe") }
                            .onFailure { app.say(if (share) "Couldn't share the picture." else "Couldn't save the picture.") }
                        busy = false
                    }
                }
                SheetButton("Save", Icons.Rounded.Download, filled = true) { act(share = false) }
                SheetButton("Share", Icons.Rounded.Share, filled = false) { act(share = true) }
            }
        }
    }
}

@Composable
private fun SheetButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Color.Black else Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (filled) Color.Black else Color.White)
    }
}

// ---- Drawing ----

/** Draws [design] as a picture, with the covers it needs from the server. */
internal suspend fun renderCard(context: Context, app: FloeApp, design: CardDesign, d: CardData): Bitmap {
    val s = d.s
    val covers = when (design) {
        CardDesign.YEAR -> listOf(s.topArtists.firstOrNull()?.coverArt ?: s.topSongs.firstOrNull()?.coverArt)
        CardDesign.ARTISTS -> s.topArtists.take(5).map { it.coverArt }
        CardDesign.SONGS -> s.topSongs.take(5).map { it.coverArt }
        CardDesign.ALBUM -> listOf(s.topAlbums.firstOrNull()?.coverArt)
        else -> emptyList()
    }.map { loadCover(context, app, it) }
    return withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val pen = Pen(context, Canvas(bitmap))
        when (design) {
            CardDesign.YEAR -> pen.year(d, covers[0])
            CardDesign.ARTISTS -> pen.artists(d, covers)
            CardDesign.SONGS -> pen.songs(d, covers)
            CardDesign.NUMBERS -> pen.numbers(d)
            CardDesign.CLOCK -> pen.clock(d)
            CardDesign.ALBUM -> pen.album(d, covers[0])
        }
        bitmap
    }
}

private suspend fun loadCover(context: Context, app: FloeApp, coverArt: String?): Bitmap? {
    coverArt ?: return null
    val server = app.settings.server.value ?: return null
    val urls = listOfNotNull(app.artwork.overrides.value[coverArt], server.coverUrl(coverArt, 600))
    for (url in urls) {
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
        val bitmap = runCatching { (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap }.getOrNull()
        if (bitmap != null) return bitmap
    }
    return null
}

/** Draws on a card: words in Floe's faces, pictures, and the backgrounds. */
private class Pen(context: Context, val c: Canvas) {
    val heavy: Typeface = ResourcesCompat.getFont(context, R.font.figtree_800) ?: Typeface.DEFAULT_BOLD
    val bold: Typeface = ResourcesCompat.getFont(context, R.font.figtree_700) ?: Typeface.DEFAULT_BOLD
    val plain: Typeface = ResourcesCompat.getFont(context, R.font.figtree_400) ?: Typeface.DEFAULT
    val logo = ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome)

    fun fill(color: Long) = c.drawColor(argb(color))

    /**
     * [text] at [x], [y] (its baseline), shrunk down to [min] if it's wider than [width] and then
     * cut short with "…".
     */
    fun text(
        text: String, x: Float, y: Float, size: Float, color: Long, face: Typeface,
        align: Paint.Align = Paint.Align.LEFT, width: Float = W - 2 * 80f, min: Float = size * 0.7f, alpha: Int = 255, spacing: Float = 0f,
    ) {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; this.color = argb(color); this.alpha = alpha; textAlign = align; letterSpacing = spacing }
        while (p.measureText(text) > width && p.textSize > min) p.textSize -= 2f
        val shown = TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString()
        c.drawText(shown, x, y, p)
    }

    /** A picture cropped to fill [r], round if [round]. */
    fun picture(b: Bitmap?, r: RectF, round: Boolean = false, corner: Float = 0f, ring: Long? = null) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (b == null) {
            p.color = argb(0xFF2A2A2A)
        } else {
            val scale = maxOf(r.width() / b.width, r.height() / b.height)
            val m = Matrix().apply {
                setScale(scale, scale)
                postTranslate(r.left + (r.width() - b.width * scale) / 2, r.top + (r.height() - b.height * scale) / 2)
            }
            p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
        }
        if (round) c.drawOval(r, p) else c.drawRoundRect(r, corner, corner, p)
        if (ring != null) {
            val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 8f; color = argb(ring) }
            if (round) c.drawOval(r, s) else c.drawRoundRect(r, corner, corner, s)
        }
    }

    /** A glowing band, layer on layer from wide and faint to thin and bright. */
    fun ribbon(y0: Float, slope: Float, amp: Float, phase: Float, colors: List<Long>, width: Float = W.toFloat()) {
        val path = Path()
        var x = -width * 0.15f
        path.moveTo(x, y0 + slope * (x - width / 2) + amp * sin(x / width * 2f * PI.toFloat() * 0.8f + phase))
        while (x <= width * 1.15f) {
            x += 10f
            path.lineTo(x, y0 + slope * (x - width / 2) + amp * sin(x / width * 2f * PI.toFloat() * 0.8f + phase))
        }
        val widths = listOf(0.42f, 0.29f, 0.19f, 0.1f, 0.035f)
        val alphas = listOf(77, 140, 204, 230, 166)
        widths.forEachIndexed { i, k ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = width * k; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                color = argb(if (i == 4) WHITE else colors[i % colors.size]); alpha = alphas[i]
            }
            c.drawPath(path, p)
        }
    }

    /** A disc of colour sweeping round [cx], [cy], hollowed so only an iridescent rim shows. */
    fun swirl(cx: Float, cy: Float, r: Float, colors: List<Long>, base: Long) {
        val b = argb(base)
        val clear = b and 0x00FFFFFF
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.SweepGradient(cx, cy, colors.map { argb(it) }.toIntArray(), null) })
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, r, intArrayOf(b, b, clear), floatArrayOf(0f, 0.72f, 0.84f), Shader.TileMode.CLAMP) })
        c.drawCircle(cx, cy, r * 1.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, r * 1.04f, intArrayOf(clear, b), floatArrayOf(0.88f, 1f), Shader.TileMode.CLAMP) })
    }

    /** Soft blobs of colour on [base]. */
    fun aurora(base: Long, colors: List<Long>) {
        fill(base)
        listOf(Triple(0.5f, 0.28f, 1.0f), Triple(0.9f, 0.8f, 0.9f), Triple(0.08f, 0.6f, 0.8f)).forEachIndexed { i, (x, y, r) ->
            val col = argb(colors[i % colors.size])
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(W * x, H * y, W * r, intArrayOf(col and 0x00FFFFFF or (0xB0 shl 24), col and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            }
            c.drawCircle(W * x, H * y, W * r, p)
        }
    }

    /** Rings from the top and the bottom, flattened, fading toward the middle. */
    fun ripples(base: Long, colors: List<Long>) {
        fill(base)
        for (centreY in listOf(-H * 0.04f, H * 1.04f)) {
            c.save()
            c.scale(1.5f, 0.72f, W / 2f, centreY)
            val ring = W * 0.17f
            for (k in 0..9) {
                val r = (k + 0.4f) * ring
                val fade = (1f - r / (W * 1.35f)).coerceIn(0f, 1f)
                if (fade <= 0f) continue
                listOf(0.9f to 0.35f, 0.42f to 0.85f, 0.1f to 0.3f).forEachIndexed { j, (w, a) ->
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = ring * w
                        color = argb(if (j == 2) WHITE else colors[k % colors.size]); alpha = (255 * a * fade).roundToInt()
                    }
                    c.drawCircle(W / 2f, centreY, r, p)
                }
            }
            c.restore()
        }
    }

    /** Darkens toward [color] from [from] to [to], downwards. */
    fun fade(from: Float, to: Float, color: Long) {
        val p = Paint().apply { shader = LinearGradient(0f, from, 0f, to, argb(color) and 0x00FFFFFF, argb(color), Shader.TileMode.CLAMP) }
        c.drawRect(0f, from, W.toFloat(), to + 1f, p)
    }

    /** Floe's mark and the card's name along the foot. */
    fun footer(label: String, color: Long, y: Float = H - 85f) {
        logo?.let {
            it.setTint(argb(color))
            it.setBounds(40, (y - 120).toInt(), 230, (y + 70).toInt())
            it.draw(c)
        }
        text("FLOE REWIND ${label.uppercase()}", W - 70f, y + 16f, 46f, color, heavy, Paint.Align.RIGHT, width = 700f)
    }

    fun bar(x: Float, y: Float, w: Float, h: Float, color: Long, alpha: Int = 255) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = argb(color); this.alpha = alpha }
        c.drawRoundRect(RectF(x, y - h, x + w, y), min(w / 2, 8f), min(w / 2, 8f), p)
    }
}

/**
 * The year at a glance, as the story ends, laid out as Spotify's year card and measured from it:
 * every size and place is a share of the card's width [u] (the card is 1.8 widths tall).
 */
private fun Pen.year(d: CardData, cover: Bitmap?) {
    val s = d.s
    val u = H / 1.80f
    val x0 = (W - u) / 2f
    fun x(f: Float) = x0 + f * u
    fun y(f: Float) = f * u
    fill(INK_DARK)
    val coverTop = y(0.087f)
    val side = 0.594f * u
    // The iridescent rim round the picture, fading out just under it.
    swirl(W / 2f, coverTop + side * 0.5f, 0.48f * u, listOf(0xFFD9473F, 0xFF7A2B2B, 0xFF2EC4B6, 0xFF55D67E, 0xFF4F8DF5, 0xFFB8E0F0, 0xFFD9473F), INK_DARK)
    fade(coverTop + side, coverTop + side + 0.12f * u, INK_DARK)
    c.drawRect(0f, coverTop + side + 0.12f * u, W.toFloat(), H.toFloat(), Paint().apply { color = argb(INK_DARK) })
    picture(cover, RectF(x(0.206f), coverTop, x(0.206f) + side, coverTop + side))

    val cols = listOf(x(0.072f), x(0.530f))
    val colW = 0.40f * u
    val label = 0.0236f * u
    val line = 0.0463f * u
    val big = 0.077f * u
    listOf("Top Artists" to s.topArtists.take(5).map { it.title }, "Top Songs" to s.topSongs.take(5).map { it.title }).forEachIndexed { c, (title, items) ->
        text(title, cols[c], y(0.960f), label, CORAL, plain, width = colW, min = label)
        // Every line the same size, as on the card: a long name is cut short, not shrunk.
        items.forEachIndexed { i, name -> text("${i + 1} $name", cols[c], y(1.031f + 0.0551f * i), line, CORAL, bold, width = colW, min = line, spacing = -0.01f) }
    }
    listOf("Minutes Listened" to "%,d".format(s.minutes), "Top Genre" to (s.topGenres.firstOrNull()?.title?.replaceFirstChar { it.titlecase() } ?: "—"))
        .forEachIndexed { c, (title, value) ->
            text(title, cols[c], y(1.3715f), label, CORAL, plain, width = colW, min = label)
            // A long value shrinks to fit whole.
            text(value, cols[c], y(1.472f), big, CORAL, heavy, width = colW, min = big * 0.55f, spacing = -0.01f)
        }
    // Floe's mark where the card has its logo (the drawable has a third of its size as margin),
    // and the card's name along the foot, to the right.
    logo?.let {
        val mark = 0.095f * u
        val box = mark / 0.667f
        val cx = x(0.057f) + mark / 2f
        val cy = y(1.685f) + mark / 2f
        it.setTint(argb(CORAL))
        it.setBounds((cx - box / 2).roundToInt(), (cy - box / 2).roundToInt(), (cx + box / 2).roundToInt(), (cy + box / 2).roundToInt())
        it.draw(c)
    }
    text("FLOE REWIND ${d.period.label.uppercase()}", x(0.948f), y(1.7527f), 0.0524f * u, CORAL, heavy, Paint.Align.RIGHT, width = 0.70f * u)
}

/** The top artist big and round, the next four below it. */
private fun Pen.artists(d: CardData, covers: List<Bitmap?>) {
    val s = d.s
    aurora(0xFF221A44, listOf(0xFF6C4CF0, 0xFFB04CD9, 0xFF2E2368))
    text("My top artists", W / 2f, 210f, 88f, LILAC, heavy, Paint.Align.CENTER)
    text(d.period.label, W / 2f, 280f, 40f, WHITE, bold, Paint.Align.CENTER, alpha = 200)
    val top = s.topArtists.firstOrNull() ?: return footer(d.period.label, LILAC)
    picture(covers.getOrNull(0), RectF(W / 2f - 250f, 340f, W / 2f + 250f, 840f), round = true, ring = WHITE)
    text("1  ${top.title}", W / 2f, 950f, 76f, WHITE, heavy, Paint.Align.CENTER)
    text("${"%,d".format(top.plays)} plays · ${hours(top.minutes)}", W / 2f, 1010f, 36f, LILAC, bold, Paint.Align.CENTER)
    s.topArtists.drop(1).take(4).forEachIndexed { i, r ->
        val y = 1090f + i * 165f
        picture(covers.getOrNull(i + 1), RectF(110f, y, 250f, y + 140f), round = true, ring = WHITE)
        text("${i + 2}  ${r.title}", 290f, y + 66f, 52f, WHITE, heavy, width = 700f, min = 36f)
        text("${"%,d".format(r.plays)} plays · ${hours(r.minutes)}", 290f, y + 118f, 34f, LILAC, plain, width = 700f)
    }
    footer(d.period.label, LILAC)
}

/** Five covers down the page, each with its title and how often. */
private fun Pen.songs(d: CardData, covers: List<Bitmap?>) {
    val s = d.s
    fill(0xFF141212)
    ribbon(H * 0.06f, -0.2f, H * 0.04f, 1.2f, listOf(RED, CYAN, 0xFF3FBF8F, 0xFFF2A65A))
    fade(H * 0.08f, H * 0.17f, 0xFF141212)
    c.drawRect(0f, H * 0.17f, W.toFloat(), H.toFloat(), Paint().apply { color = argb(0xFF141212) })
    ribbon(H * 0.97f, -0.1f, H * 0.03f, 3.1f, listOf(RED, CYAN, 0xFF3FBF8F, 0xFFF2A65A))
    text("My top songs", W / 2f, 300f, 88f, CORAL, heavy, Paint.Align.CENTER)
    text(d.period.label, W / 2f, 365f, 40f, WHITE, bold, Paint.Align.CENTER, alpha = 200)
    s.topSongs.take(5).forEachIndexed { i, r ->
        val y = 430f + i * 250f
        text("${i + 1}", 80f, y + 130f, 64f, WHITE, heavy, width = 80f)
        picture(covers.getOrNull(i), RectF(170f, y, 390f, y + 220f), corner = 6f)
        text(r.title, 430f, y + 92f, 56f, CORAL, heavy, width = 590f, min = 38f)
        text(r.subtitle, 430f, y + 148f, 38f, WHITE, plain, width = 590f, alpha = 210)
        text("${"%,d".format(r.plays)} plays", 430f, y + 198f, 32f, CORAL, bold, width = 590f, alpha = 200)
    }
    footer(d.period.label, CORAL, y = H - 140f)
}

/** The numbers, eight of them in a grid. */
private fun Pen.numbers(d: CardData) {
    val s = d.s
    val f = d.f
    ripples(0xFF1E1840, listOf(0xFF9BE15D, 0xFF5DA9F5, VIOLET))
    text("By the numbers", W / 2f, 420f, 92f, LILAC, heavy, Paint.Align.CENTER)
    text(d.period.label, W / 2f, 490f, 42f, WHITE, bold, Paint.Align.CENTER, alpha = 210)
    val cells = listOf(
        "%,d".format(s.minutes) to "minutes",
        "%,d".format(s.plays) to "plays",
        "%,d".format(s.songCount) to "songs",
        "%,d".format(s.artistCount) to "artists",
        "${f.activeDays}" to "days with music",
        "${s.longestStreak}" to "days in a row, at most",
        (s.topGenres.firstOrNull()?.title?.replaceFirstChar { it.titlecase() } ?: "—") to "top genre",
        (d.age?.toString() ?: "${f.minutesPerActiveDay}") to (if (d.age != null) "listening age" else "minutes a day"),
    )
    cells.forEachIndexed { i, (value, label) ->
        val x = if (i % 2 == 0) 100f else 580f
        val y = 680f + (i / 2) * 250f
        text(value, x, y, 96f, LIME, heavy, width = 420f, min = 50f)
        text(label, x, y + 58f, 36f, WHITE, plain, width = 420f, alpha = 220)
    }
    footer(d.period.label, LILAC)
}

/** When the music was on: through the day, and through the year (or month). */
private fun Pen.clock(d: CardData) {
    val s = d.s
    val year = d.period.kind == Period.Kind.YEAR
    fill(INK_DARK)
    ribbon(H * 0.05f, -0.22f, H * 0.04f, 0.3f, listOf(CYAN, RED, GREEN, VIOLET))
    fade(H * 0.06f, H * 0.15f, INK_DARK)
    c.drawRect(0f, H * 0.15f, W.toFloat(), H.toFloat(), Paint().apply { color = argb(INK_DARK) })
    val (kind, about) = Stats.listenerKind(s.peakHour)
    text("When I listened", W / 2f, 330f, 64f, LIME, heavy, Paint.Align.CENTER)
    text(kind, W / 2f, 450f, 104f, WHITE, heavy, Paint.Align.CENTER)
    text(about, W / 2f, 520f, 38f, WHITE, plain, Paint.Align.CENTER, alpha = 210)

    // Through the day.
    text("Through the day", 80f, 660f, 38f, LIME, bold)
    val byHour = s.byHour
    val most = (byHour.maxOrNull() ?: 0).coerceAtLeast(1)
    val bw = (W - 160f) / 24
    byHour.forEachIndexed { i, v ->
        bar(80f + i * bw + 3f, 1010f, bw - 6f, (300f * v / most).coerceAtLeast(6f), LIME, if (i == s.peakHour) 255 else 130)
    }
    listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p").forEach { (i, l) -> text(l, 80f + i * bw, 1060f, 30f, WHITE, plain, alpha = 180, width = 200f) }

    // Through the year (or the month).
    val parts = s.byPart
    if (parts.isNotEmpty()) {
        text(if (year) "Through the year" else "Through the month", 80f, 1200f, 38f, CYAN, bold)
        val pm = (parts.maxOrNull() ?: 0).coerceAtLeast(1)
        val busiest = parts.indices.maxByOrNull { parts[it] } ?: 0
        val pw = (W - 160f) / parts.size
        parts.forEachIndexed { i, v -> bar(80f + i * pw + 3f, 1550f, pw - 6f, (300f * v / pm).coerceAtLeast(6f), CYAN, if (i == busiest) 255 else 130) }
        if (year) parts.indices.forEach { i ->
            text(Month.of(i + 1).getDisplayName(TextStyle.NARROW, Locale.getDefault()), 80f + i * pw + pw / 2, 1600f, 30f, WHITE, plain, Paint.Align.CENTER, alpha = 180, width = pw)
        }
        val best = if (year) "Busiest: ${Month.of(busiest + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())}, ${hours(parts[busiest])}"
        else "Busiest: the ${busiest + 1}${suffix(busiest + 1)}, ${hours(parts[busiest])}"
        text(best, 80f, 1680f, 38f, WHITE, bold, alpha = 230)
    }
    footer(d.period.label, LIME)
}

private fun suffix(n: Int) = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

/** The top album, big. */
private fun Pen.album(d: CardData, cover: Bitmap?) {
    val s = d.s
    fill(0xFF131A0E)
    ribbon(H * 0.1f, -0.25f, H * 0.05f, 1.8f, listOf(GREEN, LIME, CYAN, VIOLET))
    ribbon(H * 0.92f, -0.12f, H * 0.04f, 0.4f, listOf(VIOLET, CYAN, LIME, GREEN))
    val a = s.topAlbums.firstOrNull()
    text("My top album", W / 2f, 250f, 80f, LIME, heavy, Paint.Align.CENTER)
    picture(cover, RectF(130f, 320f, 950f, 1140f), corner = 8f)
    if (a != null) {
        text(a.title, W / 2f, 1270f, 80f, LIME, heavy, Paint.Align.CENTER, min = 46f)
        text(a.subtitle, W / 2f, 1340f, 44f, WHITE, bold, Paint.Align.CENTER)
        text("${"%,d".format(a.plays)} plays · ${hours(a.minutes)}", W / 2f, 1420f, 40f, WHITE, plain, Paint.Align.CENTER, alpha = 210)
    }
    footer(d.period.label, LIME, y = H - 200f)
}
