package com.floe.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import com.floe.app.ui.theme.LocalFloeStyle

/**
 * Material's icon button, used everywhere in Floe in its place. On Encore it has no ripple circle
 * when pressed, as Spotify's buttons have none: the icon's own animation (shuffle's push, the
 * plus folding into a tick) is all there is, and most have nothing.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            androidx.compose.material3.IconButton(onClick, modifier, enabled, colors, interactionSource, content)
        }
    } else {
        androidx.compose.material3.IconButton(onClick, modifier, enabled, colors, interactionSource, content)
    }
}

/**
 * A round clickable area (a small icon, a text button): clipped to a circle and, on Encore, with
 * no ripple when pressed, as [IconButton].
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun Modifier.roundClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val plain = LocalFloeStyle.current.layout.listHeader == "find"
    clip(CircleShape).clickable(
        interactionSource = null,
        indication = if (plain) null else LocalIndication.current,
        enabled = enabled,
        onClick = onClick,
    )
}
