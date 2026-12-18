package com.floe.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long each cover shows on a preview card before the next. */
private const val COVER_MS = 2_600L

/**
 * The way into previews, at the start of a play row: a small upright card, 28 by 40dp, with a
 * light edge in its cover's colour and another card leaning out behind it.
 *
 * When it first shows, two strokes run round its edge and grow until they meet, the cover
 * fades in as they do, and then the card behind swings out. After that it moves through
 * [covers], each slowly drifting closer, as Spotify's moves through its clips.
 */
@Composable
fun PreviewCard(covers: List<String?>, modifier: Modifier = Modifier) {
    val list = remember(covers) { covers.filterNotNull().distinct().ifEmpty { listOf<String?>(null) } }
    var shown by remember(list) { mutableIntStateOf(0) }
    val edge = remember { Animatable(0f) }
    val picture = remember { Animatable(0f) }
    val behind = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { edge.animateTo(1f, tween(1_300, easing = FastOutSlowInEasing)) }
        launch { delay(250); picture.animateTo(1f, tween(450)) }
        delay(1_900)
        behind.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
    }
    LaunchedEffect(list) {
        if (list.size < 2) return@LaunchedEffect
        while (true) {
            delay(COVER_MS)
            shown = (shown + 1) % list.size
        }
    }
    val tint = rememberCoverColor(list[shown % list.size]) ?: Color(0xFF8A8FC0)
    val light = lerp(tint, Color.White, 0.72f)
    val drift = rememberInfiniteTransition(label = "preview-drift")
    val zoom by drift.animateFloat(1.04f, 1.16f, infiniteRepeatable(tween(COVER_MS.toInt(), easing = LinearEasing), RepeatMode.Restart), label = "zoom")

    Box(modifier.size(width = 34.dp, height = 40.dp)) {
        // The card behind, swinging out from its foot. Measured against Spotify: smaller (21 by
        // 28.5dp), leaning 5.4° so only a sliver shows past the front card, from 4dp under its top
        // to 8dp above its foot, kept 2dp clear of its edge. Upright, it is all behind the front card.
        Box(
            Modifier
                .matchParentSize()
                .drawWithContent { clipRect(left = 30.2.dp.toPx()) { this@drawWithContent.drawContent() } },
        ) {
            Box(
                Modifier
                    .offset(x = 9.1.dp, y = 1.55.dp)
                    .size(width = 21.dp, height = 28.5.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 1f)
                        rotationZ = 5.4f * behind.value
                        alpha = behind.value.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(4.dp))
                    .background(lerp(light, Color.Black, 0.18f)),
            )
        }
        Box(
            Modifier
                .size(width = 28.dp, height = 40.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF1A1A1A))
                .drawWithContent {
                    drawContent()
                    val w = 2.3.dp.toPx()
                    val r = 5.dp.toPx() - w / 2
                    val path = Path().apply {
                        addRoundRect(RoundRect(w / 2, w / 2, size.width - w / 2, size.height - w / 2, CornerRadius(r, r)))
                    }
                    val p = edge.value
                    if (p >= 0.999f) {
                        drawPath(path, light, style = Stroke(w))
                    } else if (p > 0f) {
                        // Two strokes from opposite corners, turning as they grow, until they meet.
                        val measure = PathMeasure().apply { setPath(path, false) }
                        val total = measure.length
                        val each = total / 2f * p
                        val turn = total * 0.35f * p
                        for (k in 0..1) {
                            val start = (total * (0.125f + k * 0.5f) + turn) % total
                            val seg = Path()
                            val end = start + each
                            if (end <= total) {
                                measure.getSegment(start, end, seg, true)
                            } else {
                                measure.getSegment(start, total, seg, true)
                                measure.getSegment(0f, end - total, seg, true)
                            }
                            drawPath(seg, light, style = Stroke(w, cap = StrokeCap.Round))
                        }
                    }
                },
        ) {
            Crossfade(list[shown % list.size], Modifier.fillMaxSize().graphicsLayer { alpha = picture.value }, animationSpec = tween(500), label = "preview-cover") { art ->
                Cover(
                    art, null,
                    Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom },
                    shape = RoundedCornerShape(0.dp),
                )
            }
        }
    }
}
