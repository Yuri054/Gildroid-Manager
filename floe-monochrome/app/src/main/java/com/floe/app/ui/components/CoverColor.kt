package com.floe.app.ui.components

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import com.floe.app.ui.theme.accentColors
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import kotlin.math.cos
import kotlin.math.sin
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

private val colors = LruCache<String, Int>(600)

/**
 * The main colour of a cover, once it's loaded (null until then, or if there's no cover). With
 * [accent], its liveliest real colour instead, for buttons and glows: null too for a cover with
 * no colour to speak of (black, white and grey ones). With [shared], the colour an album shows
 * everywhere (the player, the mini player and the album's header, each in its own shade, as on
 * Spotify): its main colour, the one the player has always taken.
 */
@Composable
fun rememberCoverColor(coverArt: String?, accent: Boolean = false, shared: Boolean = false): Color? {
    val app = LocalFloe.current
    val context = LocalContext.current
    val key = coverArt?.let { if (accent && !shared) "accent:$it" else it }
    // NO_COLOUR marks a cover already looked at that has none.
    var color by remember(key) { mutableStateOf(key?.let { colors.get(it) }) }
    LaunchedEffect(key) {
        if (coverArt == null || key == null || color != null) return@LaunchedEffect
        val server = app.settings.server.value
        val picked = app.artwork.of(coverArt)
        // Monochrome's covers (and other direct addresses) are read as they are; only server
        // cover ids need signing and the server's address. A chosen picture wins either way.
        val data = picked?.let(com.floe.app.api.ArtworkSources::wikimediaSized)
            ?: when {
                coverArt.startsWith("https://") -> coverArt
                com.floe.app.api.Monochrome.isId(coverArt) -> return@LaunchedEffect
                else -> server?.coverUrl(coverArt, COVER_SMALL) ?: return@LaunchedEffect
            }
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(120)
            .allowHardware(false)
            .build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val rgb = withContext(Dispatchers.Default) {
            val p = Palette.from(bitmap).maximumColorCount(16).generate()
            if (accent && !shared) {
                listOfNotNull(p.vibrantSwatch, p.lightVibrantSwatch, p.darkVibrantSwatch, p.dominantSwatch, p.mutedSwatch)
                    .firstOrNull { colourful(it.rgb) }?.rgb ?: NO_COLOUR
            } else {
                (p.dominantSwatch ?: p.vibrantSwatch ?: p.mutedSwatch)?.rgb
            }
        } ?: return@LaunchedEffect
        colors.put(key, rgb)
        color = rgb
    }
    return color?.takeIf { it != NO_COLOUR }?.let { Color(it) }
}

private const val NO_COLOUR = 0

/**
 * A header's colour, from the album's shared colour ([rememberCoverColor] with shared): its hue at
 * a moderate saturation (0.35 to 0.6, never the near-full one that looks garish) and as light as
 * it takes to reach the same brightness whatever the hue. Measured against Spotify: Master of
 * Puppets gave (145, 40, 55), Sorrow and Extinction (39, 72, 103), Hail to the King grey 83, all
 * around a luminance of 0.075. Covers with hardly any colour stay grey.
 */
private fun headerTone(c: Color): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), hsl)
    val chroma = hsl[1] * (1f - kotlin.math.abs(2f * hsl[2] - 1f))
    val saturation = if (chroma < 0.06f) hsl[1].coerceAtMost(0.1f) else (hsl[1] * 1.2f).coerceIn(0.35f, 0.6f)
    return Color(atBrightness(hsl[0], saturation))
}

/** The colour of [hue] and [saturation] whose luminance is Spotify's header's, about 0.075. */
private fun atBrightness(hue: Float, saturation: Float): Int {
    var low = 0f
    var high = 1f
    repeat(20) {
        val mid = (low + high) / 2
        val c = androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hue, saturation, mid))
        if (androidx.core.graphics.ColorUtils.calculateLuminance(c) < 0.075) low = mid else high = mid
    }
    return androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hue, saturation, (low + high) / 2))
}

/** Whether a colour has a hue worth showing: not near grey, black or white. */
private fun colourful(rgb: Int): Boolean {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(rgb, hsv)
    return hsv[1] >= 0.3f && hsv[2] >= 0.25f
}

/**
 * The colour a theme with a cover accent ([ThemeSpec.Layout.accent] "cover") gives the player's
 * buttons: the cover's liveliest colour made bright, or the theme's own when the cover has none.
 */
@Composable
fun coverAccent(coverArt: String?): Color {
    val scheme = MaterialTheme.colorScheme
    val cover = rememberCoverColor(coverArt, accent = true)
    val c by animateColorAsState(cover?.let(::vivid) ?: scheme.primary, tween(700), label = "accent")
    return c
}

/** [content] with the theme's primary colours swapped for the cover's, when the theme asks for it. */
@Composable
fun CoverAccent(coverArt: String?, content: @Composable () -> Unit) {
    if (!LocalFloeStyle.current.layout.coverAccent) {
        content()
        return
    }
    val scheme = MaterialTheme.colorScheme
    val a = coverAccent(coverArt)
    val on = if (a.luminance() > 0.45f) Color.Black else Color.White
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = a,
            onPrimary = on,
            primaryContainer = lerp(scheme.surface, a, 0.35f),
            onPrimaryContainer = Color.White,
            secondaryContainer = lerp(scheme.surfaceContainerHigh, a, 0.3f),
        ),
        content = content,
    )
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

/**
 * A wash of the cover's colour at the top of a screen, fading into the surface. On Encore it
 * reaches [below] further than the header itself, over what follows it.
 */
@Composable
fun Modifier.coverGradient(coverArt: String?, below: androidx.compose.ui.unit.Dp = 0.dp): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val top = coverHeaderTop(coverArt)
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        // Encore, measured against Spotify: an even fade, from the top of the screen to the foot
        // of the buttons' row under the header (drawn past the header into it).
        return this.drawBehind {
            val end = size.height + below.toPx()
            drawRect(Brush.verticalGradient(listOf(top, surface), startY = 0f, endY = end), size = androidx.compose.ui.geometry.Size(size.width, end))
        }
    }
    return this.background(Brush.verticalGradient(listOf(top, surface)))
}

/**
 * The colour at the top of a cover's header. Encore takes the cover's main hue made deep and
 * rich, as Spotify does ([headerTone]); the other layouts its main colour softened into the page.
 */
@Composable
fun coverHeaderTop(coverArt: String?): Color {
    val surface = MaterialTheme.colorScheme.surface
    if (LocalFloeStyle.current.layout.listHeader != "find") return coverTint(coverArt, surface, strength = 1.2f)
    val colour = rememberCoverColor(coverArt, shared = true)?.let(::headerTone)
    val top by animateColorAsState(colour ?: surface, tween(500), label = "header colour")
    return top
}

/**
 * A theme's glow: the background, with a soft light rising from the bottom in the playing
 * song's colours ([kind] "cover", made vivid) or the theme's accent ("accent").
 */
@Composable
fun Modifier.themeGlow(kind: String, coverArt: String?, strength: Int = 55, drift: Boolean = false, playing: Boolean = false): Modifier {
    if (kind == "wave") return waves(strength, drift, playing)
    val scheme = MaterialTheme.colorScheme
    // Grey covers have no hue to glow in, so they take the theme's accent.
    val cover = if (kind == "cover") rememberCoverColor(coverArt, accent = true) else null
    val target = cover?.let(::vivid) ?: accentColors(emptyList()).firstOrNull() ?: scheme.primary
    val c by animateColorAsState(target, tween(900), label = "glow")
    val peak = 0.2f + strength.coerceIn(0, 100) / 100f * 0.55f
    val background = scheme.background
    if (!drift) {
        return this
            .background(background)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    Brush.radialGradient(
                        0f to c.copy(alpha = peak),
                        0.45f to c.copy(alpha = peak * 0.4f),
                        1f to Color.Transparent,
                        center = Offset(w / 2, h * 1.05f),
                        radius = maxOf(w * 1.1f, h * 0.6f),
                    ),
                )
            }
    }
    // Drifting: light washes in from the top and rises from the bottom, wandering and slowly
    // sweeping through the hues around the cover's while music plays, and resting where it
    // stopped when it doesn't. The clock is only read while drawing, so it never recomposes.
    var clock by remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        // Follows Android's animation speed, so it holds still when animations are turned off.
        val speed = android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (speed <= 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                clock += (now - last) / 1_000_000_000f / speed
                last = now
            }
        }
    }
    return this
        .background(background)
        .drawBehind {
            val w = size.width
            val h = size.height
            val t = clock
            val hue = hueOf(c)
            // Each wash sweeps up to 55° either side of the cover's hue, out of step with the others.
            fun wash(offset: Float, speed: Float, phase: Float, alpha: Float) =
                Color.hsv(((hue + offset + 55f * sin(t * speed + phase)) % 360f + 360f) % 360f, 0.72f, 0.92f, alpha.coerceIn(0f, 1f))
            val breath = 0.88f + 0.12f * sin(t * 1.3f)
            val r = maxOf(w, h * 0.55f)
            // From the bottom, wandering side to side.
            drawRect(
                Brush.radialGradient(
                    0f to wash(0f, 0.21f, 0f, peak * breath),
                    0.5f to wash(0f, 0.21f, 0f, peak * 0.35f * breath),
                    1f to Color.Transparent,
                    center = Offset(w * (0.5f + 0.35f * sin(t * 0.17f)), h * 1.04f),
                    radius = r,
                ),
            )
            // A second, shifted colour from the lower corner opposite it.
            drawRect(
                Brush.radialGradient(
                    0f to wash(55f, 0.15f, 2f, peak * 0.7f),
                    1f to Color.Transparent,
                    center = Offset(w * (0.5f - 0.45f * sin(t * 0.17f + 0.8f)), h * (0.92f + 0.06f * cos(t * 0.23f))),
                    radius = r * 0.75f,
                ),
            )
            // A quieter wash from the top, as behind a title.
            drawRect(
                Brush.radialGradient(
                    0f to wash(-45f, 0.12f, 4f, peak * 0.45f * breath),
                    1f to Color.Transparent,
                    center = Offset(w * (0.5f + 0.4f * cos(t * 0.11f)), -h * 0.06f),
                    radius = r * 0.8f,
                ),
            )
        }
}

private fun hueOf(c: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return hsv[0]
}

/** The same hue, bright and saturated enough to glow. */
private fun vivid(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.55f)
    hsv[2] = hsv[2].coerceIn(0.75f, 0.95f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * The "wave" background: the theme's background deepening down into its primary container, with
 * glassy ribbons of light flowing across the middle. With [drift] they roll slowly while music
 * plays.
 */
@Composable
private fun Modifier.waves(strength: Int, drift: Boolean, playing: Boolean): Modifier {
    val scheme = MaterialTheme.colorScheme
    val top = scheme.background
    val bottom = scheme.primaryContainer
    val clock = rememberClock(drift && playing)
    val a = 0.4f + strength.coerceIn(0, 100) / 100f * 0.9f
    return drawBehind {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to top, 0.55f to lerp(top, bottom, 0.55f), 1f to bottom))
        val t = clock.floatValue
        val steps = 48
        val line = 1.2.dp.toPx()
        // Each ribbon: where it sits, how tall it swings, its thickness, speed and phase.
        val ribbons = listOf(
            floatArrayOf(0.50f, 0.07f, 0.10f, 0.35f, 0f, 1.00f),
            floatArrayOf(0.56f, 0.05f, 0.06f, -0.25f, 1.7f, 0.75f),
            floatArrayOf(0.62f, 0.09f, 0.14f, 0.18f, 3.1f, 0.55f),
        )
        for (r in ribbons) {
            val base = r[0] * h
            val swing = r[1] * h
            val thick = r[2] * h
            val k = (2 * Math.PI / (w * 1.35f)).toFloat()
            val upper = Path()
            val lower = ArrayList<Offset>(steps + 1)
            for (i in 0..steps) {
                val x = w * i / steps
                val y = base + swing * sin(k * x + t * r[3] + r[4])
                val y2 = y + thick * (0.55f + 0.45f * sin(k * 0.7f * x - t * r[3] * 0.8f + r[4] * 2f))
                if (i == 0) upper.moveTo(x, y) else upper.lineTo(x, y)
                lower += Offset(x, y2)
            }
            val crest = Path().apply { addPath(upper) }
            for (p in lower.asReversed()) upper.lineTo(p.x, p.y)
            upper.close()
            val alpha = r[5] * a
            drawPath(
                upper,
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = (0.16f * alpha).coerceAtMost(1f)),
                    1f to Color.White.copy(alpha = 0f),
                    startY = base - swing,
                    endY = base + swing + thick,
                ),
            )
            drawPath(crest, Color.White.copy(alpha = (0.45f * alpha).coerceAtMost(1f)), style = Stroke(line))
        }
    }
}

/**
 * Seconds of motion so far, ticking only while [running] and at Android's animation speed (so
 * it holds still when animations are turned off). Read it while drawing, so it never recomposes.
 */
@Composable
private fun rememberClock(running: Boolean): androidx.compose.runtime.MutableFloatState {
    val clock = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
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
    return clock
}
