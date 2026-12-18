package com.floe.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Icons Material doesn't have. Drawn on the usual 24 grid; tinted like any icon. */
object FloeIcons {
    /** A wide, thin chevron pointing down, to close the player. */
    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder("ChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 8f); lineTo(12f, 16f); lineTo(20f, 8f)
            }
        }.build()
    }

    /** Skip ahead: a tall, softly cornered triangle and a bar, 21 by 24. */
    val SkipAhead: ImageVector by lazy { skip("SkipAhead", ahead = true) }

    /** Skip back: [SkipAhead] the other way round. */
    val SkipBack: ImageVector by lazy { skip("SkipBack", ahead = false) }

    private fun skip(name: String, ahead: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        fun x(v: Float) = if (ahead) v else 21f - v
        return ImageVector.Builder(name, 21.dp, 24.dp, 21f, 24f).apply {
            // Filled and stroked with round joins, which softens the corners.
            // Measured against Spotify's: a broad triangle whose point runs into the bar.
            path(fill = ink, stroke = ink, strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round) {
                moveTo(x(1f), 1.2f); lineTo(x(19.6f), 12f); lineTo(x(1f), 22.8f); close()
            }
            path(fill = ink) {
                moveTo(x(17.7f), 0.6f); lineTo(x(20.4f), 0.6f)
                quadTo(x(21f), 0.6f, x(21f), 1.2f); lineTo(x(21f), 22.8f)
                quadTo(x(21f), 23.4f, x(20.4f), 23.4f); lineTo(x(17.7f), 23.4f)
                quadTo(x(17.1f), 23.4f, x(17.1f), 22.8f); lineTo(x(17.1f), 1.2f)
                quadTo(x(17.1f), 0.6f, x(17.7f), 0.6f); close()
            }
        }.build()
    }

    /**
     * Headphones in outline, as Spotify draws them (measured from its mini player, 2026-12-16):
     * a band that's a full half circle, its ends dropping a little further straight into the
     * cups, and two hollow cups with flat tops whose sides lean in about 21° to a round foot.
     * About 22.7x21.7 of the 24 units, the stroke about 2.
     */
    val Headphones: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("Headphones", 24.dp, 24.dp, 24f, 24f).apply {
            // Drawn below at 21.2x20.2 units, centred at (12, 11.07); scaled to Spotify's 22.7x21.7
            // and moved to sit at 11.8, as measured at 24dp in its mini player (3 px a unit).
            group(scaleX = 1.07f, scaleY = 1.07f, pivotX = 12f, pivotY = 11.07f, translationY = 0.73f) {
            val line = 1.85f
            val r = 9.66f
            val mid = 11.55f // the band's centre
            val top = 12.8f // the cups' tops
            val w = 4.3f // a cup's width across, centre line to centre line
            val h = 5.3f // its sides, before the round foot
            val lean = h * 0.384f // tan 21°
            val bend = 0.9f // how far each corner rounds off
            // Along a cup's sides, [bend] down from the top.
            val dx = bend * 0.358f // sin 21°
            val dy = bend * 0.934f // cos 21°
            // The band and the cups' outer sides in one line, so the joins are smooth curves:
            // up the left cup's side, round into the band, over, and down the right cup's side.
            path(stroke = ink, strokeLineWidth = line, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                val left = 12f - r
                val right = 12f + r
                moveTo(left + lean, top + h)
                lineTo(left + dx, top + dy)
                quadTo(left, top, left, top - bend)
                lineTo(left, mid)
                arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, right, mid)
                lineTo(right, top - bend)
                quadTo(right, top, right - dx, top + dy)
                lineTo(right - lean, top + h)
            }
            // Each cup's flat top, rounding into its inner side, and the round foot.
            listOf(1f, -1f).forEach { side ->
                val outer = 12f - side * r
                val inner = outer + side * w
                path(stroke = ink, strokeLineWidth = line, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                    moveTo(outer, top)
                    lineTo(inner - side * bend, top)
                    quadTo(inner, top, inner + side * dx, top + dy)
                    lineTo(inner + side * lean, top + h)
                    arcTo(w / 2f, w / 2f, 0f, isMoreThanHalf = false, isPositiveArc = side > 0, outer + side * lean, top + h)
                }
            }
            }
        }.build()
    }

    /** Share, as Spotify's: three rings joined by two lines, one ring on the left, two on the right. */
    val Share: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("Share", 24.dp, 24.dp, 24f, 24f).apply {
            val left = 5.4f to 12f
            val top = 18.2f to 5.6f
            val bottom = 18.2f to 18.3f
            val r = 2.9f
            listOf(left, top, bottom).forEach { (x, y) ->
                path(stroke = ink, strokeLineWidth = 1.4f) {
                    moveTo(x - r, y)
                    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x + r, y)
                    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x - r, y)
                    close()
                }
            }
            // The lines run between the rings' edges.
            path(stroke = ink, strokeLineWidth = 1.5f) {
                listOf(top, bottom).forEach { (x, y) ->
                    val dx = x - left.first; val dy = y - left.second
                    val d = kotlin.math.sqrt(dx * dx + dy * dy)
                    moveTo(left.first + dx / d * r, left.second + dy / d * r)
                    lineTo(x - dx / d * r, y - dy / d * r)
                }
            }
        }.build()
    }

    /** The queue: a card on top of the pile, outlined, and two lines under it. */
    val QueueStack: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("QueueStack", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 2f) {
                moveTo(6.5f, 3.5f); lineTo(17.5f, 3.5f)
                arcTo(2.75f, 2.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.5f, 9f)
                lineTo(6.5f, 9f)
                arcTo(2.75f, 2.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.5f, 3.5f)
                close()
            }
            path(stroke = ink, strokeLineWidth = 2.2f) {
                moveTo(3.5f, 14.5f); lineTo(20.5f, 14.5f)
                moveTo(3.5f, 20f); lineTo(20.5f, 20f)
            }
        }.build()
    }
    /** A speech bubble with lines of words and a note beside it. */
    val Lyrics: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("Lyrics", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineJoin = StrokeJoin.Round, strokeLineCap = StrokeCap.Round) {
                moveTo(5f, 3.5f); lineTo(12.5f, 3.5f)
                quadTo(14.5f, 3.5f, 14.5f, 5.5f); lineTo(14.5f, 11f)
                quadTo(14.5f, 13f, 12.5f, 13f); lineTo(8.5f, 13f)
                lineTo(5.5f, 16f); lineTo(5.5f, 13f)
                quadTo(3f, 13f, 3f, 11f); lineTo(3f, 5.5f)
                quadTo(3f, 3.5f, 5f, 3.5f); close()
            }
            path(stroke = ink, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 7f); lineTo(11.5f, 7f)
                moveTo(6f, 9.8f); lineTo(10f, 9.8f)
            }
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.5f, 16.5f); lineTo(19.5f, 6.5f); lineTo(22f, 5.5f)
            }
            path(fill = ink) {
                moveTo(19.5f, 17f)
                arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.7f, 17f)
                arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 19.5f, 17f)
                close()
            }
        }.build()
    }

    // Spotify's tab icons, measured from a recording of its tab bar (2026-12-17) in the 26dp box
    // Floe draws them in: every line 1.85 units, the chosen ones filled.

    /** A house with a door, its roof at 31°; [filled] for the chosen tab. */
    private fun house(name: String, filled: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = if (filled) ink else null,
                stroke = ink, strokeLineWidth = 1.85f, strokeLineJoin = StrokeJoin.Miter,
            ) {
                moveTo(3.54f, 8.3f); lineTo(12f, 3.23f); lineTo(20.15f, 8.3f)
                lineTo(20.15f, 20.46f); lineTo(14.15f, 20.46f); lineTo(14.15f, 14.08f)
                lineTo(9.54f, 14.08f); lineTo(9.54f, 20.46f); lineTo(3.54f, 20.46f); close()
            }
        }.build()
    }

    /**
     * A magnifier: a ring 7.66 across its line and a handle at 45° cut square; [bold] for the
     * chosen tab, a slightly heavier line with a dot in the lens.
     */
    private fun lens(name: String, bold: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        val w = if (bold) 1.85f else 1.6f
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = w) {
                moveTo(18.16f, 10.9f)
                arcTo(7.66f, 7.66f, 0f, isMoreThanHalf = true, isPositiveArc = true, 2.84f, 10.9f)
                arcTo(7.66f, 7.66f, 0f, isMoreThanHalf = true, isPositiveArc = true, 18.16f, 10.9f)
                close()
            }
            path(stroke = ink, strokeLineWidth = if (bold) 1.85f else 1.75f, strokeLineCap = StrokeCap.Butt) {
                moveTo(15.9f, 16.3f); lineTo(20.6f, 21f)
            }
            if (bold) path(fill = ink) {
                moveTo(14.96f, 10.9f)
                arcTo(4.46f, 4.46f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.04f, 10.9f)
                arcTo(4.46f, 4.46f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.96f, 10.9f)
                close()
            }
        }.build()
    }

    /** Two upright spines and a book whose top slants down to the right; [filled] fills the book. */
    private fun books(name: String, filled: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round) {
                moveTo(3.54f, 4f); lineTo(3.54f, 20.46f)
                moveTo(9.08f, 4f); lineTo(9.08f, 20.46f)
            }
            path(
                fill = if (filled) ink else null,
                stroke = ink, strokeLineWidth = 1.85f, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.6f, 20.46f); lineTo(14.6f, 4.1f); lineTo(20.15f, 7.2f)
                lineTo(20.15f, 20.46f); close()
            }
        }.build()
    }

    /**
     * Shuffle as Spotify draws it (measured from its player, 2026-12-16): two lines that leave
     * the left flat and sweep across in an S, the one running down broken where it passes under,
     * each ending in an open arrowhead. 1.78 units thick, 27 dp in the player.
     */
    val Shuffle: ImageVector by lazy {
        ImageVector.Builder("Shuffle", 24.dp, 24.dp, 24f, 24f).apply { shuffleLines(SolidColor(Color.Black)) }.build()
    }

    private fun ImageVector.Builder.shuffleLines(ink: SolidColor) {
        // Spotify cuts the lines' ends square; its arrowheads' ends are round.
        path(stroke = ink, strokeLineWidth = 1.78f, strokeLineCap = StrokeCap.Butt, strokeLineJoin = StrokeJoin.Round) {
            // Bottom left to top right, whole.
            moveTo(1.78f, 18.222f); lineTo(2.667f, 18.222f)
            curveTo(8.741f, 18.222f, 12.296f, 6.667f, 17.037f, 6.667f); lineTo(21.037f, 6.667f)
            // Top left to bottom right, broken where it passes under.
            moveTo(1.78f, 5.778f); lineTo(2.667f, 5.778f)
            curveTo(4.991f, 5.778f, 6.946f, 7.47f, 8.741f, 9.559f); lineTo(9.32f, 10.23f)
            moveTo(12.3f, 14.06f); lineTo(12.889f, 14.724f)
            curveTo(14.231f, 16.239f, 15.578f, 17.333f, 17.037f, 17.333f); lineTo(21.037f, 17.333f)
        }
        // Arrowheads, their ends round.
        path(stroke = ink, strokeLineWidth = 1.78f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(18.37f, 3.852f); lineTo(21.037f, 6.667f); lineTo(18.37f, 9.481f)
            moveTo(18.37f, 14.519f); lineTo(21.037f, 17.333f); lineTo(18.37f, 20.148f)
        }
    }

    /** Smart Shuffle: [Shuffle], a little flatter, with a sparkle above its top left end. */
    val SmartShuffle: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("SmartShuffle", 24.dp, 24.dp, 24f, 24f).apply {
            group(scaleY = 0.85f, pivotY = 20f) { shuffleLines(ink) }
            sparkle(ink, 5.5f, 3.6f, 3f)
        }.build()
    }

    /**
     * The sleep timer as Spotify draws it (measured from its player, 2026-12-16): a ring 1.78
     * units thick, a round-ended hand from 12 o'clock to the centre, and above it a round-ended
     * crown with a round nub under it. No side button. 27 dp in the player.
     */
    val Timer: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("Timer", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.78f, strokeLineCap = StrokeCap.Round) {
                // The ring.
                moveTo(11.85f, 5.44f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.85f, 21.44f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.85f, 5.44f)
                close()
                // The hand.
                moveTo(11.85f, 9f); lineTo(11.85f, 13.44f)
                // The crown.
                moveTo(9.18f, 1.89f); lineTo(14.52f, 1.89f)
            }
            // The crown's round nub, towards the ring.
            path(fill = ink) {
                moveTo(11.85f, 1.89f)
                arcTo(0.89f, 0.89f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.85f, 3.67f)
                arcTo(0.89f, 0.89f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.85f, 1.89f)
                close()
            }
        }.build()
    }

    /** A four-pointed sparkle, for songs Smart Shuffle added. */
    val Sparkle: ImageVector by lazy {
        ImageVector.Builder("Sparkle", 24.dp, 24.dp, 24f, 24f).apply { sparkle(SolidColor(Color.Black), 12f, 12f, 9f) }.build()
    }

    private fun ImageVector.Builder.sparkle(ink: SolidColor, cx: Float, cy: Float, r: Float) {
        path(fill = ink) {
            moveTo(cx, cy - r)
            quadTo(cx + r * 0.12f, cy - r * 0.12f, cx + r, cy)
            quadTo(cx + r * 0.12f, cy + r * 0.12f, cx, cy + r)
            quadTo(cx - r * 0.12f, cy + r * 0.12f, cx - r, cy)
            quadTo(cx - r * 0.12f, cy - r * 0.12f, cx, cy - r)
            close()
        }
    }

    /**
     * Floe Connect: a phone, and a speaker beside it with its cone and tweeter. Drawn from
     * Spotify's player (2026-12-16 screenshot, 3 px a unit): 20 x 16.7 units across, centred,
     * strokes 1.67; the phone's right side is hidden behind the speaker, its button a square
     * below it, level with the speaker's foot.
     */
    val Devices: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        val line = 1.67f
        ImageVector.Builder("Devices", 24.dp, 24.dp, 24f, 24f).apply {
            // The phone: its top, left side and bottom, the ends cut square.
            path(stroke = ink, strokeLineWidth = line, strokeLineJoin = StrokeJoin.Round, strokeLineCap = StrokeCap.Butt) {
                moveTo(7.83f, 4.5f); lineTo(3.43f, 4.5f)
                quadTo(2.83f, 4.5f, 2.83f, 5.1f); lineTo(2.83f, 14.73f)
                quadTo(2.83f, 15.33f, 3.43f, 15.33f); lineTo(7.83f, 15.33f)
            }
            // Its button, below it.
            path(fill = ink) {
                moveTo(5.33f, 18.67f); lineTo(7.83f, 18.67f); lineTo(7.83f, 20.33f); lineTo(5.33f, 20.33f); close()
            }
            // The speaker.
            path(stroke = ink, strokeLineWidth = line, strokeLineJoin = StrokeJoin.Round) {
                moveTo(11.9f, 4.5f); lineTo(20.44f, 4.5f)
                quadTo(21.17f, 4.5f, 21.17f, 5.23f); lineTo(21.17f, 18.77f)
                quadTo(21.17f, 19.5f, 20.44f, 19.5f); lineTo(11.9f, 19.5f)
                quadTo(11.17f, 19.5f, 11.17f, 18.77f); lineTo(11.17f, 5.23f)
                quadTo(11.17f, 4.5f, 11.9f, 4.5f); close()
                // The cone.
                moveTo(16.17f, 12f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.17f, 16f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.17f, 12f)
                close()
            }
            // The tweeter.
            path(fill = ink) {
                moveTo(16.17f, 7.07f)
                arcTo(0.93f, 0.93f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.17f, 8.93f)
                arcTo(0.93f, 0.93f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.17f, 7.07f)
                close()
            }
        }.build()
    }

    /** A plain, thin plus: the Create tab. */
    val Create: ImageVector by lazy {
        ImageVector.Builder("Create", 24.dp, 24.dp, 24f, 24f).apply {
            // Spotify's, measured with the tab icons: 1.85 units, 18 across, a touch low.
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round) {
                moveTo(11.85f, 3.1f); lineTo(11.85f, 21.2f)
                moveTo(2.8f, 12.15f); lineTo(20.9f, 12.15f)
            }
        }.build()
    }
    /** Two beamed quavers in outline, hollow heads, as on Spotify's "in Music" tile. */
    val TwoNotes: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("TwoNotes", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(8.6f, 17.6f); lineTo(8.6f, 5.6f); lineTo(20.4f, 3.4f); lineTo(20.4f, 15.6f)
            }
            listOf(5.9f to 17.8f, 17.7f to 15.8f).forEach { (cx, cy) ->
                path(stroke = ink, strokeLineWidth = 1.8f) {
                    moveTo(cx - 2.7f, cy)
                    arcTo(2.7f, 2.7f, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + 2.7f, cy)
                    arcTo(2.7f, 2.7f, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - 2.7f, cy)
                    close()
                }
            }
        }.build()
    }

    val Home: ImageVector by lazy { house("Home", false) }
    val HomeFilled: ImageVector by lazy { house("HomeFilled", true) }
    val Search: ImageVector by lazy { lens("Search", false) }
    val SearchBold: ImageVector by lazy { lens("SearchBold", true) }
    val Library: ImageVector by lazy { books("Library", false) }
    val LibraryFilled: ImageVector by lazy { books("LibraryFilled", true) }
}
