package com.floe.app.ui.components

import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
