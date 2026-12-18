package com.floe.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The shuffle arrows for a shuffle switch. Each time it's turned on or off the new colour flows
 * through the arrows from left to right, the way the lines run, while the arrows give a little push
 * forward and dip, then spring back.
 */
@Composable
fun FlowingShuffleIcon(
    on: Boolean,
    onColor: Color,
    offColor: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    image: ImageVector = FloeIcons.Shuffle,
) {
    val painter = rememberVectorPainter(image)
    // How far the new colour has flowed (1 when still), and the push.
    val flow = remember { Animatable(1f) }
    val push = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(on) }
    LaunchedEffect(on) {
        if (on == shown) return@LaunchedEffect
        shown = on
        flow.snapTo(0f)
        launch { flow.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
        launch {
            push.animateTo(1f, tween(110))
            push.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f))
        }
    }
    val now = if (on) onColor else offColor
    val before = if (on) offColor else onColor
    Canvas(
        modifier
            .graphicsLayer {
                translationX = push.value * 1.6.dp.toPx()
                scaleX = 1f - push.value * 0.1f
                scaleY = 1f - push.value * 0.1f
            }
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        val p = flow.value
        if (p < 1f) with(painter) { draw(size, colorFilter = ColorFilter.tint(before)) }
        // The arrows' ink spans about 2 to 21 of the 24 units: the flow crosses just that.
        val edge = size.width * (2f / 24f + p * 19.5f / 24f)
        clipRect(right = if (p >= 1f) size.width else edge) {
            with(painter) { draw(size, colorFilter = ColorFilter.tint(now)) }
        }
    }
}
