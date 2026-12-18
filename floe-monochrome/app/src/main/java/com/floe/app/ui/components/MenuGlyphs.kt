package com.floe.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Encore's song-menu icons: thin, even outlines on a 24-unit grid, in the content colour. */
enum class MenuGlyph { MINUS_CIRCLE, ADD_TO_QUEUE, QUEUE, ALBUM, ARTIST, PLAY_NEXT, SEARCH, PLUS, SORT, GRID, RADIO }

@Composable
fun MenuGlyphIcon(glyph: MenuGlyph, size: Dp = 24.dp) {
    val colour = LocalContentColor.current
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        val thin = Stroke(1.5f * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 1.6f, cap: StrokeCap = StrokeCap.Butt) =
            drawLine(colour, p(x1, y1), p(x2, y2), w * u, cap)
        when (glyph) {
            MenuGlyph.MINUS_CIRCLE -> {
                drawCircle(colour, 10.25f * u, p(12f, 12f), style = thin)
                line(7.5f, 12f, 16.5f, 12f, 2f)
            }
            MenuGlyph.ADD_TO_QUEUE -> {
                // A plus, then a line that hooks back on itself: "into the queue", over two lines.
                line(2.5f, 5.5f, 8.5f, 5.5f, 1.7f)
                line(5.5f, 2.5f, 5.5f, 8.5f, 1.7f)
                val hook = Path().apply {
                    moveTo(11f * u, 4.75f * u)
                    lineTo(18.6f * u, 4.75f * u)
                    cubicTo(20.9f * u, 4.75f * u, 20.9f * u, 9.25f * u, 18.6f * u, 9.25f * u)
                    lineTo(10.6f * u, 9.25f * u)
                    lineTo(9.4f * u, 10.4f * u)
                }
                drawPath(hook, colour, style = thin)
                line(4f, 14.5f, 21f, 14.5f)
                line(4f, 19.5f, 21f, 19.5f)
            }
            MenuGlyph.QUEUE -> {
                drawRoundRect(colour, p(3.75f, 3.75f), Size(16.5f * u, 5.5f * u), CornerRadius(2.75f * u), style = thin)
                line(4f, 14.5f, 20f, 14.5f)
                line(4f, 19.5f, 20f, 19.5f)
            }
            MenuGlyph.ALBUM -> {
                drawCircle(colour, 10.25f * u, p(12f, 12f), style = thin)
                drawCircle(colour, 2.6f * u, p(12f, 12f), style = thin)
            }
            MenuGlyph.ARTIST -> {
                drawCircle(colour, 3.9f * u, p(12f, 8f), style = thin)
                drawArc(colour, 180f, 180f, false, p(4.75f, 14.25f), Size(14.5f * u, 12f * u), style = thin)
                line(4.75f, 20.25f, 19.25f, 20.25f, 1.5f)
            }
            MenuGlyph.SEARCH -> {
                drawCircle(colour, 8.4f * u, p(10.2f, 10.2f), style = Stroke(1.6f * u))
                line(16.3f, 16.3f, 22.2f, 22.2f, 1.7f, StrokeCap.Round)
            }
            MenuGlyph.PLUS -> {
                line(1.2f, 12f, 22.8f, 12f, 1.6f)
                line(12f, 1.2f, 12f, 22.8f, 1.6f)
            }
            MenuGlyph.SORT -> {
                // A chevron up, a line, a chevron down.
                fun chevron(y1: Float, y2: Float) = drawPath(
                    Path().apply { moveTo(6.5f * u, y1 * u); lineTo(12f * u, y2 * u); lineTo(17.5f * u, y1 * u) },
                    colour, style = Stroke(2f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                )
                chevron(6.5f, 1.8f)
                line(1.2f, 12f, 22.8f, 12f, 2f, StrokeCap.Round)
                chevron(17.5f, 22.2f)
            }
            MenuGlyph.RADIO -> {
                // A dot sending out two waves each side.
                drawCircle(colour, 2.1f * u, p(12f, 12f))
                for ((r, w) in listOf(5.2f to 1.6f, 9.4f to 1.6f)) for (start in listOf(-45f, 135f)) {
                    drawArc(
                        colour, start, 90f, useCenter = false,
                        topLeft = p(12f - r, 12f - r), size = Size(2 * r * u, 2 * r * u),
                        style = Stroke(w * u, cap = StrokeCap.Round),
                    )
                }
            }
            MenuGlyph.GRID -> {
                val side = 9.2f * u
                val stroke = Stroke(2f * u)
                for (x in listOf(1.4f, 13.4f)) for (y in listOf(1.4f, 13.4f)) {
                    drawRoundRect(colour, p(x, y), Size(side, side), CornerRadius(1.6f * u), style = stroke)
                }
            }
            MenuGlyph.PLAY_NEXT -> {
                line(3f, 5.5f, 17f, 5.5f)
                line(3f, 11f, 17f, 11f)
                line(3f, 16.5f, 11f, 16.5f)
                val play = Path().apply {
                    moveTo(14.5f * u, 13.75f * u)
                    lineTo(21f * u, 17.5f * u)
                    lineTo(14.5f * u, 21.25f * u)
                    close()
                }
                drawPath(play, colour)
            }
        }
    }
}
