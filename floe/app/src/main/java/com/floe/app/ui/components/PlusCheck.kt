package com.floe.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A plus in a ring that becomes a filled circle with a tick cut out of it, and back. Turning on, the accent floods the ring
 * from its centre while the plus turns a quarter into an X and the X folds into a tick, with a
 * small swell; turning off, the fill drains back into the centre, leaving a ring, as the tick
 * unfolds into the plus. Shown already on or off, it just sits there.
 */
@Composable
fun PlusCheck(
    on: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    contentDescription: String? = null,
    ring: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    fill: Color = MaterialTheme.colorScheme.primary,
    // No longer drawn: the tick is cut out of the fill. Kept so callers that pass it still compile.
    @Suppress("UNUSED_PARAMETER") mark: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val progress = remember { Animatable(if (on) 1f else 0f) }
    LaunchedEffect(on) {
        progress.animateTo(if (on) 1f else 0f, tween(if (on) 380 else 420, easing = FastOutSlowInEasing))
    }
    Canvas(
        // Its own layer, so the tick can be cut out of the fill and show what's behind.
        modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.then(
            if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier,
        ),
    ) {
        val p = progress.value
        val r = this.size.minDimension / 2f
        val ringWidth = r * 0.14f
        // A swell on the way in only.
        val swell = if (on) 1f + 0.12f * sin(PI * p).toFloat() else 1f
        scale(swell) {
            drawCircle(lerp(ring, fill, p), radius = r - ringWidth / 2f, style = Stroke(ringWidth))
            if (p > 0f) drawCircle(fill, radius = r * sqrt(p))

            // The plus, turned toward an X, then folded into a tick.
            // The plus's arms, and the tick's size: the tick fills more of the circle.
            val a = r * 0.5f
            val turn = (p / 0.45f).coerceIn(0f, 1f)
            val fold = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
            val angle = (PI / 4 * turn).toFloat()
            val cos = kotlin.math.cos(angle)
            val sin = sin(angle)
            fun turned(x: Float, y: Float) = Offset(x * cos - y * sin, x * sin + y * cos)
            fun blend(from: Offset, to: Offset) = Offset(from.x + (to.x - from.x) * fold, from.y + (to.y - from.y) * fold)
            // Tick: a short leg down to the joint, a long one up to the right. Fitted to Spotify's
            // pixels (2026-12-16): its line is 0.175 of the radius thick, so the short leg's end
            // is a fuller round, and that leg is a little less steep than 45 degrees from upright.
            val start = Offset(-0.41f * r, 0.11f * r)
            val joint = Offset(-0.19f * r, 0.335f * r)
            val end = Offset(0.43f * r, -0.27f * r)
            val c = center
            val stroke = r * 0.175f
            // Spotify's tick isn't drawn on the fill but cut out of it, so whatever is behind the
            // button shows through, and its corner comes to a point. Turning on, the plus (in
            // the ring's colour) gives way to the cut as the fill comes in.
            val one = blend(turned(-a, 0f), start) to blend(turned(a, 0f), joint)
            val two = blend(turned(0f, -a), end) to blend(turned(0f, a), joint)
            val line = Path().apply {
                moveTo(c.x + one.first.x, c.y + one.first.y); lineTo(c.x + one.second.x, c.y + one.second.y)
                // Once folded, one line with a sharp corner; before, two.
                if (fold >= 1f) lineTo(c.x + two.first.x, c.y + two.first.y)
                else { moveTo(c.x + two.first.x, c.y + two.first.y); lineTo(c.x + two.second.x, c.y + two.second.y) }
            }
            val pen = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Miter)
            if (p > 0f) drawPath(line, Color.Black, alpha = p, style = pen, blendMode = BlendMode.DstOut)
            if (p < 1f) drawPath(line, ring, alpha = 1f - p, style = pen)
        }
    }
}
