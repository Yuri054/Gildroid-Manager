package com.floe.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The badge's pale green (0xFFC6F0CA), measured off Spotify's search, is drawn below. */

/**
 * The badge beside an artist's name: a soft eight-pointed rosette in pale mint with a dark tick
 * in it. Not the green tick of a liked song, which is a filled circle in the accent.
 */
@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 12.dp) {
    // With a blue accent in place of the green, the mint turns icy too.
    val blue = com.floe.app.ui.theme.LocalAccentBlue.current
    val mint = androidx.compose.runtime.remember(blue) { Color(com.floe.app.ui.theme.icedColour(0xFFC6F0CA, blue)) }
    Canvas(modifier.size(size).semantics { contentDescription = "Artist" }) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        // Sixteen points, out and in by turns, joined through their midpoints so every corner rounds.
        val points = List(16) { i ->
            val a = (PI / 8 * i - PI / 2).toFloat()
            val radius = if (i % 2 == 0) r else r * 0.8f
            Offset(c.x + radius * cos(a), c.y + radius * sin(a))
        }
        fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
        val rosette = Path().apply {
            val start = mid(points[0], points[1])
            moveTo(start.x, start.y)
            for (i in 1..16) {
                val p = points[i % 16]
                val next = mid(p, points[(i + 1) % 16])
                quadraticTo(p.x, p.y, next.x, next.y)
            }
            close()
        }
        drawPath(rosette, mint)
        val tick = Path().apply {
            moveTo(c.x - 0.38f * r, c.y + 0.02f * r)
            lineTo(c.x - 0.1f * r, c.y + 0.3f * r)
            lineTo(c.x + 0.4f * r, c.y - 0.26f * r)
        }
        drawPath(tick, Color(0xFF121212), style = Stroke(width = r * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
