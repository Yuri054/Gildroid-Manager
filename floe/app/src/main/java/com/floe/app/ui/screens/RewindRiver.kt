package com.floe.app.ui.screens

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A map of heat's colours, from the page's own dark at 0 to the palest light at 1. */
internal class Ramp(vararg stops: Pair<Float, Long>) {
    val colours = IntArray(SIZE) { n ->
        val at = n / (SIZE - 1f)
        val i = stops.indexOfLast { it.first <= at }.coerceIn(0, stops.size - 2)
        val (from, a) = stops[i]
        val (to, b) = stops[i + 1]
        mix(a.toInt(), b.toInt(), ((at - from) / (to - from)).coerceIn(0f, 1f))
    }

    companion object {
        const val SIZE = 512

        fun mix(a: Int, b: Int, f: Float): Int {
            fun ch(shift: Int): Int {
                val from = (a shr shift) and 0xFF
                return (from + (((b shr shift) and 0xFF) - from) * f).roundToInt() shl shift
            }
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }

        /** Evenly heated: the dark, a deep tone, then on up to the light. */
        fun of(base: Long, deep: Long, warm: Long, hot: Long, bright: Long, glow: Long, pale: Long) =
            Ramp(0f to base, 0.13f to deep, 0.29f to warm, 0.45f to hot, 0.61f to bright, 0.79f to glow, 1f to pale)
    }
}

/** How a stretch of the river looks: its [ramp], and how wide, feathered and finely threaded it is. */
internal class Water(val ramp: Ramp, val width: Float, val feather: Float, val thread: Float)

/** Sines ready made: a frame of the Rewind's graphics needs a few hundred thousand. */
private val SINES = FloatArray(4096) { sin(it / 4096f * 2f * PI.toFloat()) }
internal fun wave(v: Float) = SINES[floor(v * 651.8986f).toInt() and 4095]

/** 0 before [from], 1 past [to], and an ease between. */
internal fun smooth(from: Float, to: Float, v: Float): Float {
    val f = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return f * f * (3f - 2f * f)
}

/**
 * The Rewind's background: one river of light winding down through every page, so turning them is
 * one journey and there's no edge between two. A page is a window onto its own stretch of it; the
 * river crosses from page to page and swings out to the side past each page's words, its colours
 * melting from one chapter's into the next's.
 *
 * Places down it are counted in pages. Everything is worked out from the place alone, so two
 * pages' pictures meet exactly. What moves comes to rest at the pages' edges, so they still meet
 * when the two were drawn at different moments.
 *
 * [waters] has each page's, of [WATERS]; the last page is the summary, where the river runs out into the year
 * card's own graphic ([Slick]), placed by [card]. Pages are [width]×[height] pixels.
 */
internal class River(private val waters: IntArray, width: Int, height: Int, private val card: CardPlace?) {
    val rows = (COLS * height.toFloat() / width.coerceAtLeast(1)).roundToInt().coerceIn(COLS, COLS * 4)
    private val tall = height.toFloat() / width.coerceAtLeast(1)
    private val pageHeight = height.toFloat()
    private val last = waters.size - 1

    // The year card's graphic on the last page, and running up into the foot of the one before.
    private val ends = if (card == null) emptyMap() else listOf(last, last - 1).filter { it >= 0 }.associateWith { p ->
        val row = pageHeight / rows
        val top = (p - last) * pageHeight - row
        Slick(COLS, rows + 2, card.cardWidthOver / COLS, card.lengthOnCard(row), card.yOnCard(top))
    }

    /**
     * Page [page]'s stretch at [time] (radians, growing). It has a row over at the top and the foot,
     * to be drawn past the page's edges, so stretching it blends into the next page's.
     */
    fun frame(page: Int, time: Float): Bitmap {
        val high = rows + 2
        val pixels = IntArray(COLS * high)
        val end = ends[page]
        val big = Stream(0f)
        val small = Stream(3.7f)
        for (j in 0 until high) {
            val y = (j - 0.5f) / rows
            val at = page + y
            // Still at the pages' edges, moving between them.
            val near = abs(at - (at + 0.5f).let { floor(it) })
            val rest = smooth(0f, 0.2f, near)
            val sway = rest * wave(time)
            val sway2 = rest * wave(0.73f * time + 1.9f)

            val c = waterAt(at)
            val a = WATERS[c.from]
            val b = WATERS[c.to]
            val m = c.mix
            val wide = a.width + (b.width - a.width) * m
            val feather = a.feather + (b.feather - a.feather) * m
            val thread = a.thread + (b.thread - a.thread) * m
            // How far the summary's graphic has taken over.
            val over = if (end == null) 0f else smooth(-400f, 10f, card!!.yOnCard((at - last) * pageHeight))

            val x1 = main(at)
            val lean1 = 1f / sqrt(1f + ((main(at + 0.01f) - x1) / 0.01f / tall).let { it * it })
            val x2 = second(at)
            val lean2 = 1f / sqrt(1f + ((second(at + 0.01f) - x2) / 0.01f / tall).let { it * it })
            val along = at * tall
            val dimRow = smooth(0f, 0.32f, minOf(y, 1f - y))
            big.at(along, wide, feather, thread, sway, sway2)
            small.at(along + 5.3f, wide * 0.62f, feather, thread, sway2, sway)
            for (i in 0 until COLS) {
                val x = (i + 0.5f) / COLS
                var h = 0f
                if (over < 1f) {
                    val one = big.heat((x - x1) * lean1)
                    val two = 0.62f * small.heat((x2 - x) * lean2)
                    // The river passes in front.
                    h = one + two * (1f - big.hides)
                    // Quieter behind the words.
                    h *= 1f - 0.70f * dimRow * MIDDLE[i]
                }
                if (over > 0f) h += (end!!.heat(j * COLS + i, Slick.STILL + 1.3f * sway) - h) * over
                val n = (h * (Ramp.SIZE - 1)).toInt().coerceIn(0, Ramp.SIZE - 1)
                pixels[j * COLS + i] = if (m <= 0f) a.ramp.colours[n] else if (m >= 1f) b.ramp.colours[n] else Ramp.mix(a.ramp.colours[n], b.ramp.colours[n], m)
            }
        }
        return Bitmap.createBitmap(pixels, COLS, high, Bitmap.Config.ARGB_8888)
    }

    /**
     * A stream of the river: blades of light one inside another, each with a sharp edge on one side
     * and feathering away on the other. Set to a row with [at], then asked for the [heat] across it.
     */
    private class Stream(private val seed: Float) {
        private val edges = FloatArray(EDGES.size)
        private val bright = FloatArray(EDGES.size)
        private var wide = 1f
        private var shift = 0f
        private var feather = 0f
        private var thread = 0f
        private var feather1 = 0f
        private var feather2 = 0f
        private var threads = 0f

        /** [a] along it, where it reaches [wide] to each side. */
        fun at(a: Float, wide: Float, feather: Float, thread: Float, sway: Float, sway2: Float) {
            this.wide = wide
            this.feather = feather
            this.thread = thread
            shift = 0.10f * wave(1.9f * a + seed + 0.5f * sway) + 0.05f * wave(4.3f * a - seed + 0.7f * sway2)
            for (k in EDGES.indices) {
                edges[k] = EDGES[k] + 0.07f * wave(2.6f * a + 1.7f * k + seed + 0.4f * sway)
                // Each blade brightens and dims along its length.
                bright[k] = BRIGHT[k] * (0.90f + 0.20f * wave(1.7f * a + 2.3f * k + seed + 0.8f * sway2))
            }
            feather1 = 5.1f * a + seed + 0.9f * sway2
            feather2 = 9.7f * a + 0.8f * sway
            threads = 2.2f * wave(2.1f * a + seed) + 0.8f * sway
        }

        /** How much of what's behind it the last place asked for hides, up to 1. */
        var hides = 0f
            private set

        /** How hot it is [s] across from its middle. */
        fun heat(s: Float): Float {
            val u = s / wide + shift
            hides = 0f
            if (u > 2.6f || u < -2.6f) return 0f
            hides = smooth(-1.7f, -0.7f, u) * smooth(-0.02f, 0.6f * EDGE / wide, edges.last() - u)
            val glow = GLOW[((u + 2.6f) * GLOW_STEPS).toInt()]
            var k = 0
            while (k < edges.size && u > edges[k]) k++
            if (k == edges.size) return glow
            val outer = edges[k]
            val inner = if (k == 0) -1.9f else edges[k - 1]
            val t = ((u - inner) / (outer - inner)).coerceIn(0f, 1f)
            val start = smooth(0f, 0.35f, t)
            val feathers = feather * (wave(feather1 + 2.1f * k + 2.4f * u) + 0.6f * wave(feather2 - 3f * u + k))
            val rise = (t + feathers * (1f - t) * start).coerceIn(0f, 1f)
            // Fine threads of light, along it.
            val fine = 0.5f * thread * start * wave(26f * u + threads)
            val body = glow + (bright[k] - glow) * rise * (0.62f + 0.38f * rise) + fine * rise
            return glow + (body - glow) * smooth(0f, EDGE / wide, outer - u)
        }
    }

    private class Blend(val from: Int, val to: Int, val mix: Float)

    /** Which water it is at [at]: a page's own through its middle, melting into the next's round the edge between. */
    private fun waterAt(at: Float): Blend {
        val edge = floor(at + 0.5f)
        val before = waters[(edge.toInt() - 1).coerceIn(0, last)]
        val after = waters[edge.toInt().coerceIn(0, last)]
        return Blend(before, after, if (before == after) 0f else smooth(edge - 0.36f, edge + 0.36f, at))
    }

    /** Where the river's middle is across the page at [at]: through points at the pages' edges and middles. */
    private fun main(at: Float) = through(at) { n ->
        if (n % 2 == 0) 0.5f + 0.30f * chance(n) else if (Math.floorMod(n / 2, 2) == 0) 1.0f + 0.10f * chance(n) else 0.10f * chance(n)
    }

    /** And the smaller stream's, that keeps to the other side. */
    private fun second(at: Float) = through(at) { n ->
        if (n % 2 == 0) 0.5f - 0.42f * chance(n + 100) else if (Math.floorMod(n / 2, 2) == 0) -0.06f + 0.10f * chance(n + 100) else 1.06f + 0.10f * chance(n + 100)
    }

    /** A smooth line through [point] at every half page. */
    private inline fun through(at: Float, point: (Int) -> Float): Float {
        val p = at * 2f
        val n = floor(p).toInt()
        val f = p - n
        val a = point(n - 1); val b = point(n); val c = point(n + 1); val d = point(n + 2)
        return b + 0.5f * f * (c - a + f * (2f * a - 5f * b + 4f * c - d + f * (3f * (b - c) + d - a)))
    }

    /** From -1 to 1, always the same for [n]. */
    private fun chance(n: Int): Float = wave(n * 2.39996f + 0.7f * n * n)

    companion object {
        /** How wide it's drawn; it's soft, so stretched to the page it doesn't show. */
        const val COLS = 216

        /** How near each column is to the page's middle, where the words are. */
        private val MIDDLE = FloatArray(COLS) { i -> exp(-(((i + 0.5f) / COLS - 0.5f) / 0.40f).let { it * it }) }

        /** The glow round a stream, across it. */
        private const val GLOW_STEPS = 100f
        private val GLOW = FloatArray(521) { n ->
            val u = n / GLOW_STEPS - 2.6f
            (0.20f * exp(-(u * 0.95f).let { it * it }) + 0.05f * exp(-(u * 0.6f).let { it * it })) * (1f - smooth(1.8f, 2.6f, abs(u)))
        }

        /** How wide a blade's sharp edge is, as a share of the page's width. */
        private const val EDGE = 0.045f

        /** The blades' edges across the river, and how hot each gets. */
        private val EDGES = floatArrayOf(-0.95f, -0.50f, -0.12f, 0.28f, 1f)
        private val BRIGHT = floatArrayOf(0.44f, 0.62f, 0.72f, 0.82f, 1f)

        /**
         * Each chapter's water, in [pagesFor]'s order: minutes, age, genres, status, songs, album, artists,
         * time machine and the end; then the top song's and the top artist's.
         */
        val WATERS = listOf(
            Water(Ramp.of(0xFF101413, 0xFF14322D, 0xFF0F6B58, 0xFF1CC184, 0xFFB4E650, 0xFF74DDEB, 0xFFE2FBFF), 0.34f, 0.22f, 0.02f),
            Water(Ramp.of(0xFF14112A, 0xFF2A2160, 0xFF5A40C2, 0xFF3F7DF0, 0xFF48D2CC, 0xFFB4EE94, 0xFFF2FFE4), 0.32f, 0.12f, 0.10f),
            Water(Ramp.of(0xFF171011, 0xFF43191F, 0xFFA02F3E, 0xFFEE564F, 0xFFFF9F4F, 0xFFFFD68A, 0xFFFFF5E0), 0.36f, 0.30f, 0.02f),
            Water(Ramp.of(0xFF180F2B, 0xFF3B1B68, 0xFF842FCA, 0xFFDD489F, 0xFFFF8C6E, 0xFFFFDC80, 0xFFFFFAE2), 0.36f, 0.20f, 0.04f),
            Water(Ramp.of(0xFF161113, 0xFF43162D, 0xFFA82A56, 0xFFF0555F, 0xFFF58BC0, 0xFF93B8FF, 0xFFE6F4FF), 0.34f, 0.26f, 0.06f),
            Water(Ramp.of(0xFF0E1712, 0xFF14392A, 0xFF1E7A4A, 0xFF52D063, 0xFFC6EE60, 0xFF93EFD8, 0xFFF0FFF5), 0.34f, 0.16f, 0.10f),
            Water(Ramp.of(0xFF15132B, 0xFF2C2470, 0xFF5A41D6, 0xFFA05CF3, 0xFFEE80D0, 0xFFFFC2B2, 0xFFFFF3EB), 0.35f, 0.24f, 0.03f),
            Water(Ramp.of(0xFF101533, 0xFF1B2F78, 0xFF2F62DE, 0xFF40B4F4, 0xFF7DEDC2, 0xFFE2F590, 0xFFFFFFEA), 0.33f, 0.14f, 0.12f),
            Water(Slick.RAMP, 0.36f, 0.24f, 0.02f),
            Water(Ramp.of(0xFF19101A, 0xFF4A1650, 0xFFB02A86, 0xFFF4576F, 0xFFFFA25E, 0xFFFFDF8A, 0xFFFFFBE8), 0.40f, 0.30f, 0.03f),
            Water(Ramp.of(0xFF141430, 0xFF232E7E, 0xFF3F62E6, 0xFF8A6CFA, 0xFFE879D8, 0xFFFFB9A0, 0xFFFFF2E0), 0.40f, 0.26f, 0.05f),
        )
    }
}

/**
 * Where the year card lies on a page [w] wide: scaled to [u] wide with its cover's top at [top].
 * The graphic behind it reaches over the page's whole width.
 */
internal class CardPlace(w: Float, h: Float, above: Float, below: Float) {
    // From the cover's top to the foot of the logo, between the bar at the top and the buttons along
    // the foot; a little smaller where the page is too short for it at full width.
    private val tall = (YearCard.END - YearCard.COVER_TOP) / YearCard.WIDTH
    private val room = (h - above - below).coerceAtLeast(1f)
    val u = minOf(w, room / tall)
    val left = (w - u) / 2f
    val top = above + (room - tall * u) / 2f

    /** The page's whole width, in the graphic's own pixels. */
    val cardWidthOver = YearCard.WIDTH
    fun lengthOnCard(v: Float) = v / u * YearCard.WIDTH
    fun yOnCard(y: Float) = YearCard.COVER_TOP + lengthOnCard(y - top)
}
