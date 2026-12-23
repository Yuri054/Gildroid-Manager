package com.floe.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import com.floe.app.data.Period
import com.floe.app.data.RewindFacts
import com.floe.app.data.Stats
import com.floe.app.data.StatsResult
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// How the Rewind's saved cards are drawn, and what they share with the story's last page
// (RewindScreen's Summary): the layout ([YearCard]) and the graphic behind the cover ([Slick]).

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

internal const val CARD_W = 1080
internal const val CARD_H = 1920
private const val W = CARD_W
private const val H = CARD_H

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

/**
 * Where everything goes on the year card, in pixels of a 1080-wide card, measured off Spotify's
 * (1080 × 1920). Places down the card are baselines for words. Figtree's capitals are as tall for
 * its size as Spotify's, so the sizes are what gives theirs: capitals of 22, 28, 45 and 34 px.
 */
internal object YearCard {
    const val WIDTH = 1080f
    const val INK = 0xFFF7958D
    const val BASE = 0xFF1E1E1E

    const val COVER_LEFT = 162f
    const val COVER_TOP = 106f
    const val COVER = 756f

    val COLUMNS = listOf(80f, 564f)
    const val COLUMN_WIDTH = 420f
    /** Names line up after their numbers. */
    const val NAME_INDENT = 40f

    const val LABEL = 32f
    const val LINE = 40f
    const val BIG = 64f
    const val FOOT_SIZE = 48f

    const val LISTS_LABEL = 1114f
    const val FIRST_LINE = 1182f
    const val LINE_GAP = 56f
    const val TOTALS_LABEL = 1534f
    const val TOTALS = 1622f

    /** Floe's mark fills 96% of its box, so the box is a little larger than Spotify's 104 px logo. */
    const val LOGO = 108f
    const val LOGO_LEFT = 66f
    const val LOGO_TOP = 1782f
    const val FOOT = 1852f
    const val FOOT_RIGHT = 1014f
    const val FOOT_WIDTH = 800f
    /** Where the logo ends: the foot of all there is. */
    const val END = 1888f
}

/**
 * The graphic behind the cover, after the one on Spotify's card: glowing blades of colour over the
 * top left, each with a sharp outer edge and a soft inner side, the last ending in a long curve
 * from below the cover at the left edge up to beside it at the right.
 *
 * It's a map of heat, coloured by [RAMP] from the card's own dark through maroon, red and green to
 * blue and a pale sky. The blades lie between nested ellipses ([EDGES]) fitted to the curves on
 * Spotify's card. Drawn [w]×[h] pixels, small, and stretched over the card: [sx] and [sy] are the
 * card's pixels (see [YearCard]) to each of its own, and [top] the card's y of its first row.
 */
internal class Slick(private val w: Int, private val h: Int, sx: Float, sy: Float, top: Float) {
    private val ring = FloatArray(w * h)
    private val across = FloatArray(w * h)
    private val cardX = FloatArray(w) { (it + 0.5f) * sx }
    private val cardY = FloatArray(h) { top + (it + 0.5f) * sy }
    private val pixels = IntArray(w * h)

    init {
        for (j in 0 until h) for (i in 0 until w) {
            val dx = (cardX[i] - 160f) / 1262f
            val dy = (cardY[j] + 900f) / 1871f
            val r = sqrt(dx * dx + dy * dy)
            ring[j * w + i] = r
            // How far round it is: 0 straight down from the ellipses' middle, growing to the right.
            across[j * w + i] = dx / r.coerceAtLeast(0.01f)
        }
    }

    /** It as it looks at [flow]: the blades sway and their colours shimmer as that grows. */
    fun frame(flow: Float): Bitmap {
        for (j in 0 until h) for (i in 0 until w) {
            val n = j * w + i
            pixels[n] = RAMP[(heat(cardX[i], cardY[j], ring[n], across[n], flow) * (RAMP.size - 1)).toInt().coerceIn(0, RAMP.size - 1)]
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun heat(x: Float, y: Float, ring: Float, a: Float, flow: Float): Float {
        // The curves aren't quite true, and sway.
        val r = ring + 0.006f * wave(7f * a + flow) + 0.004f * wave(13f * a - 1.3f * flow + 9f * ring)
        // The last blade's glow past its edge, to the right.
        val glow = 0.40f * smooth(480f, 900f, x) * (1f - smooth(560f, 930f, y)) * (1f - smooth(1f, 1.32f, r))
        var k = 0
        while (k < EDGES.size && r > EDGES[k]) k++
        if (k == EDGES.size) return glow
        val inner = if (k == 0) EDGES[0] - 0.06f else EDGES[k - 1]
        val outer = EDGES[k]
        val last = k == EDGES.size - 1
        val t = ((r - inner) / (outer - inner)).coerceIn(0f, 1f)
        // Feathers along the blade's inner side, as light catches on foil.
        val feather = 0.20f * wave(17f * a + 2.1f * k + 0.8f * flow) + 0.14f * wave(31f * a - 5f * r - 0.6f * flow + k)
        // Each is dim at its left tip and brightens along its length.
        val tip = smooth(-0.24f, if (last) 0.12f else 0.04f, a + 0.03f * wave(flow + 2f * k))
        val bright = (if (last) 0.68f + 0.38f * tip else 0.44f + 0.56f * tip) + 0.05f * wave(9f * a + 1.7f * k - flow)
        // Every blade starts from the same dark, so there's no seam under the one before.
        val start = smooth(0f, 0.35f, t)
        val rise = (t + feather * (1f - t) * start).coerceIn(0f, 1f)
        val body = 0.16f + 0.07f * start * wave(11f * a + 3f * k + 0.5f * flow) + (bright - 0.16f) * rise.pow(if (last) 1.9f - 0.7f * tip else 1.5f)
        // The sharp outer edge, down to what's next: the glow, or the start of the next blade.
        val edge = smooth(0f, if (last) 0.028f else 0.020f, outer - r)
        val beyond = if (last) glow else 0.16f
        return beyond + (body - beyond) * edge
    }

    companion object {
        /** A moment of it that looks good standing still. */
        const val STILL = 4.7f

        /** The card's y it's gone by. */
        const val END = 980f

        /** The blades' outer edges, as shares of the last's. */
        private val EDGES = floatArrayOf(0.30f, 0.35f, 0.405f, 0.46f, 0.52f, 0.588f, 0.675f, 0.798f, 1f)

        private val STOPS = floatArrayOf(0f, 0.16f, 0.30f, 0.42f, 0.50f, 0.60f, 0.68f, 0.78f, 0.88f, 1f)
        private val COLOURS = longArrayOf(YearCard.BASE, 0xFF3A2828, 0xFF783D3F, 0xFFB24E50, 0xFFA57C56, 0xFF0FD565, 0xFF23C29C, 0xFF4990FA, 0xFF6EB4FA, 0xFFA5EEFC)
        private val RAMP = IntArray(512) { n ->
            val at = n / 511f
            val i = (STOPS.indexOfLast { it <= at }).coerceIn(0, STOPS.size - 2)
            val f = (at - STOPS[i]) / (STOPS[i + 1] - STOPS[i])
            fun mix(shift: Int): Int {
                val a = (COLOURS[i] shr shift).toInt() and 0xFF
                val b = (COLOURS[i + 1] shr shift).toInt() and 0xFF
                return (a + (b - a) * f).roundToInt()
            }
            (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }

        /** Sines ready made: a frame needs a few hundred thousand. */
        private val SINES = FloatArray(4096) { sin(it / 4096f * 2f * PI.toFloat()) }
        private fun wave(v: Float) = SINES[(v * 651.8986f).toInt() and 4095]

        private fun smooth(from: Float, to: Float, v: Float): Float {
            val f = ((v - from) / (to - from)).coerceIn(0f, 1f)
            return f * f * (3f - 2f * f)
        }

        /** Fine grain, light and dark specks up to [strength] strong, as a tile that repeats. */
        fun specks(strength: Int): Shader {
            val n = 128
            val random = Random(7)
            val pixels = IntArray(n * n) {
                val alpha = random.nextInt(0, strength)
                if (random.nextBoolean()) (alpha shl 24) or 0xFFFFFF else alpha shl 24
            }
            return BitmapShader(Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }

        /** The grain to paint over it, from [top] to [bottom], thinning out toward its foot. */
        fun grain(top: Float, bottom: Float) = Paint().apply {
            val fade = LinearGradient(0f, top + (bottom - top) * 0.75f, 0f, bottom, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP)
            shader = ComposeShader(specks(26), fade, PorterDuff.Mode.DST_IN)
        }
    }
}

/** Draws on a card: words in Floe's faces, pictures, and the backgrounds. */
internal class Pen(val c: Canvas, val heavy: Typeface, val bold: Typeface, val plain: Typeface, val logo: Drawable?) {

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

    /** The glowing blades behind the top of the year card (see [Slick]), with their grain. */
    fun slick(flow: Float = Slick.STILL) {
        val small = 3f
        val frame = Slick((W / small).roundToInt(), (Slick.END / small).roundToInt(), small, small, 0f).frame(flow)
        c.drawBitmap(frame, null, RectF(0f, 0f, W.toFloat(), Slick.END), Paint(Paint.FILTER_BITMAP_FLAG))
        frame.recycle()
        c.drawRect(0f, 0f, W.toFloat(), Slick.END, Slick.grain(0f, Slick.END))
        // A trace of it over the whole card, as on Spotify's.
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply { shader = Slick.specks(4) })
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
            it.setBounds(70, (y - 90).toInt(), 190, (y + 30).toInt())
            it.draw(c)
        }
        text("FLOE REWIND ${label.uppercase()}", W - 70f, y + 16f, 46f, color, heavy, Paint.Align.RIGHT, width = 700f)
    }

    fun bar(x: Float, y: Float, w: Float, h: Float, color: Long, alpha: Int = 255) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = argb(color); this.alpha = alpha }
        c.drawRoundRect(RectF(x, y - h, x + w, y), min(w / 2, 8f), min(w / 2, 8f), p)
    }
}

/** The year at a glance, as the story ends, laid out as Spotify's year card (see [YearCard]). */
internal fun Pen.year(d: CardData, cover: Bitmap?) {
    val s = d.s
    val y = YearCard
    fill(y.BASE)
    slick()
    picture(cover, RectF(y.COVER_LEFT, y.COVER_TOP, y.COVER_LEFT + y.COVER, y.COVER_TOP + y.COVER))
    listOf("Top Artists" to s.topArtists.take(5).map { it.title }, "Top Songs" to s.topSongs.take(5).map { it.title }).forEachIndexed { c, (title, items) ->
        val x = y.COLUMNS[c]
        text(title, x, y.LISTS_LABEL, y.LABEL, y.INK, plain, width = y.COLUMN_WIDTH, min = y.LABEL)
        // Every line the same size, as on the card: a long name is cut short, not shrunk.
        items.forEachIndexed { i, name ->
            text("${i + 1}", x, y.FIRST_LINE + i * y.LINE_GAP, y.LINE, y.INK, bold)
            text(name, x + y.NAME_INDENT, y.FIRST_LINE + i * y.LINE_GAP, y.LINE, y.INK, bold, width = y.COLUMN_WIDTH - y.NAME_INDENT, min = y.LINE)
        }
    }
    listOf("Minutes Listened" to "%,d".format(s.minutes), "Top Genre" to (s.topGenres.firstOrNull()?.title?.replaceFirstChar { it.titlecase() } ?: "—"))
        .forEachIndexed { c, (title, value) ->
            text(title, y.COLUMNS[c], y.TOTALS_LABEL, y.LABEL, y.INK, plain, width = y.COLUMN_WIDTH, min = y.LABEL)
            // A long value shrinks to fit whole.
            text(value, y.COLUMNS[c], y.TOTALS, y.BIG, y.INK, heavy, width = y.COLUMN_WIDTH, min = y.BIG * 0.55f)
        }
    // Floe's mark where the card has its logo, and the card's name along the foot, to the right.
    logo?.let {
        it.setTint(argb(y.INK))
        it.setBounds(y.LOGO_LEFT.roundToInt(), y.LOGO_TOP.roundToInt(), (y.LOGO_LEFT + y.LOGO).roundToInt(), (y.LOGO_TOP + y.LOGO).roundToInt())
        it.draw(c)
    }
    text("FLOE REWIND ${d.period.label.uppercase()}", y.FOOT_RIGHT, y.FOOT, y.FOOT_SIZE, y.INK, heavy, Paint.Align.RIGHT, width = y.FOOT_WIDTH)
}

/** The top artist big and round, the next four below it. */
internal fun Pen.artists(d: CardData, covers: List<Bitmap?>) {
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
internal fun Pen.songs(d: CardData, covers: List<Bitmap?>) {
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
internal fun Pen.numbers(d: CardData) {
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
internal fun Pen.clock(d: CardData) {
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
internal fun Pen.album(d: CardData, cover: Bitmap?) {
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
