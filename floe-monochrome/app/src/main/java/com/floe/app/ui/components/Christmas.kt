package com.floe.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** One snowflake: where it starts, how fast it falls and sways, and how big and bright it is. */
private class Flake(random: Random) {
    val x = random.nextFloat()
    val start = random.nextFloat()
    val fall = 0.025f + random.nextFloat() * 0.05f   // screen heights a second
    val sway = 6f + random.nextFloat() * 14f          // dp either side
    val swaySpeed = 0.4f + random.nextFloat() * 0.8f
    val phase = random.nextFloat() * 6.28f
    val size = 1.2f + random.nextFloat() * 2.3f       // dp
    val alpha = 0.35f + random.nextFloat() * 0.5f
}

private val BULBS = listOf(Color(0xFFFF4D4D), Color(0xFF3DDC84), Color(0xFFFFD54F), Color(0xFF4FC3F7), Color(0xFFFF8AD8))

/**
 * Christmas over all of Floe: snow drifting down the screen and a string of fairy lights hung
 * below the status bar, twinkling. Drawn over everything but never takes a touch; the clock is
 * read only while drawing, so nothing under it recomposes, and with Android's animations off
 * the snow holds still.
 */
@Composable
fun ChristmasOverlay(modifier: Modifier = Modifier) {
    val flakes = remember { Random(25).let { r -> List(80) { Flake(r) } } }
    val clock = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val speed = android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (speed <= 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                clock.floatValue += (now - last) / 1_000_000_000f / speed
                last = now
            }
        }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Canvas(modifier.fillMaxSize()) {
        val t = clock.floatValue
        val w = size.width
        val h = size.height
        val dp = 1.dp.toPx()

        // Snow, wrapping from the bottom back to the top.
        for (f in flakes) {
            val y = ((f.start + t * f.fall) % 1f) * (h + 20 * dp) - 10 * dp
            val x = f.x * w + sin(t * f.swaySpeed + f.phase) * f.sway * dp
            drawCircle(Color.White.copy(alpha = f.alpha * 0.35f), radius = f.size * dp * 2.2f, center = Offset(x, y))
            drawCircle(Color.White.copy(alpha = f.alpha), radius = f.size * dp, center = Offset(x, y))
        }

        // Fairy lights: three swags of wire just under the status bar, bulbs hanging along them.
        val hang = top.toPx() + 2 * dp
        val droop = 14 * dp
        val swags = 3
        val wire = Path()
        val steps = 60
        for (i in 0..steps) {
            val fx = i / steps.toFloat()
            val y = hang + droop * sin(PI * ((fx * swags) % 1f)).toFloat()
            if (i == 0) wire.moveTo(0f, y) else wire.lineTo(fx * w, y)
        }
        drawPath(wire, Color(0xFF1B3D2A), style = Stroke(1.4f * dp))
        val count = (w / (30 * dp)).toInt().coerceAtLeast(6)
        for (i in 0 until count) {
            val fx = (i + 0.5f) / count
            val x = fx * w
            val y = hang + droop * sin(PI * ((fx * swags) % 1f)).toFloat() + 4 * dp
            val colour = BULBS[i % BULBS.size]
            // Each bulb glows and dims in its own time.
            val glow = 0.55f + 0.45f * sin(t * (1.6f + (i % 4) * 0.35f) + i * 1.9f)
            drawCircle(
                Brush.radialGradient(listOf(colour.copy(alpha = 0.45f * glow), Color.Transparent), center = Offset(x, y), radius = 11 * dp),
                radius = 11 * dp, center = Offset(x, y),
            )
            drawCircle(Color(0xFF2A2A2A), radius = 1.6f * dp, center = Offset(x, y - 3.4f * dp))
            drawCircle(colour.copy(alpha = 0.6f + 0.4f * glow), radius = 3.2f * dp, center = Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.5f * glow), radius = 1.1f * dp, center = Offset(x - 1f * dp, y - 1f * dp))
        }
    }
}
