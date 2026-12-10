package com.floe.app.ui.components

import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.geometry.Offset
import com.floe.app.ui.theme.accentColors
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val colors = LruCache<String, Int>(300)

/** The main colour of a cover, once it's loaded (null until then, or if there's no cover). */
@Composable
fun rememberCoverColor(coverArt: String?): Color? {
    val app = LocalFloe.current
    val context = LocalContext.current
    var color by remember(coverArt) { mutableStateOf(coverArt?.let { colors.get(it) }?.let { Color(it) }) }
    LaunchedEffect(coverArt) {
        if (coverArt == null || color != null) return@LaunchedEffect
        val server = app.settings.server.value ?: return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(app.artwork.of(coverArt)?.let(com.floe.app.api.ArtworkSources::wikimediaSized) ?: server.coverUrl(coverArt, COVER_SMALL))
            .size(120)
            .allowHardware(false)
            .build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val rgb = withContext(Dispatchers.Default) {
            val p = Palette.from(bitmap).maximumColorCount(16).generate()
            (p.dominantSwatch ?: p.vibrantSwatch ?: p.mutedSwatch)?.rgb
        } ?: return@LaunchedEffect
        colors.put(coverArt, rgb)
        color = Color(rgb)
    }
    return color
}

/**
 * The cover's colour, softened toward the theme's surface so it sits with Material's
 * tones: stronger in the dark theme, a pastel in the light one. Animates as covers change.
 */
@Composable
fun coverTint(coverArt: String?, base: Color = MaterialTheme.colorScheme.surface, strength: Float = 1f): Color {
    val color = rememberCoverColor(coverArt)
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val target = if (color == null) base else lerp(base, color, (if (dark) 0.5f else 0.32f) * strength)
    val animated by animateColorAsState(target, tween(500), label = "cover tint")
    return animated
}

/** Black or white, whichever reads better on [background]. */
fun contentOn(background: Color): Color = if (background.luminance() < 0.42f) Color.White else Color(0xFF15191C)

/** A wash of the cover's colour at the top of a screen, fading into the surface. */
@Composable
fun Modifier.coverGradient(coverArt: String?): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val tint = coverTint(coverArt, surface, strength = 1.2f)
    return this.background(Brush.verticalGradient(listOf(tint, surface)))
}

/**
 * A theme's glow: the background, with a soft light rising from the bottom in the playing
 * song's colours ([kind] "cover", made vivid) or the theme's accent ("accent").
 */
@Composable
fun Modifier.themeGlow(kind: String, coverArt: String?, strength: Int = 55, drift: Boolean = false, playing: Boolean = false): Modifier {
    val scheme = MaterialTheme.colorScheme
    val cover = if (kind == "cover") rememberCoverColor(coverArt) else null
    val target = cover?.let(::vivid) ?: scheme.primary
    val c by animateColorAsState(target, tween(900), label = "glow")
    // A second glow, from the theme's gradient or a shifted hue of the first.
    val accents = accentColors(emptyList())
    val second by animateColorAsState(accents.lastOrNull() ?: shiftHue(target, 40f), tween(900), label = "glow2")
    val peak = 0.2f + strength.coerceIn(0, 100) / 100f * 0.55f
    // Drifts and breathes while something plays; rests otherwise.
    val moving = drift && playing
    // Only runs while moving; read while drawing, so it redraws without recomposing.
    val motion = if (moving) rememberInfiniteTransition(label = "drift") else null
    val phase = motion?.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "phase")
    val breath = motion?.animateFloat(0.85f, 1f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val background = scheme.background
    return this
        .background(background)
        .drawBehind {
            val w = size.width
            val h = size.height
            val r = maxOf(w * 1.1f, h * 0.6f)
            val p = phase?.value ?: 0.5f
            val a = breath?.value ?: 1f
            if (drift) {
                drawRect(
                    Brush.radialGradient(
                        0f to second.copy(alpha = peak * 0.7f * a),
                        1f to Color.Transparent,
                        center = Offset(w * (0.9f - p * 0.5f), h * 1.02f),
                        radius = r * 0.8f,
                    ),
                )
            }
            drawRect(
                Brush.radialGradient(
                    0f to c.copy(alpha = peak * a),
                    0.45f to c.copy(alpha = peak * 0.4f * a),
                    1f to Color.Transparent,
                    center = Offset(if (drift) w * (0.2f + p * 0.5f) else w / 2, h * 1.05f),
                    radius = r,
                ),
            )
        }
}

private fun shiftHue(c: Color, by: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + by) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The same hue, bright and saturated enough to glow. */
private fun vivid(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.55f)
    hsv[2] = hsv[2].coerceIn(0.75f, 0.95f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
