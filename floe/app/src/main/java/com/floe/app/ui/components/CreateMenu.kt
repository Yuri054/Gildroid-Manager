package com.floe.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One thing the Create menu makes. */
class CreateChoice(val title: String, val detail: String, val icon: ImageVector, val onClick: () -> Unit)

/** What Floe can make from the Create tab: a playlist, and a vibe mix once one is set up. */
fun createChoices(vibe: Boolean, playlist: () -> Unit, vibeMix: () -> Unit): List<CreateChoice> = buildList {
    add(CreateChoice("Playlist", "Make a playlist of songs from your server", Icons.Outlined.MusicNote, playlist))
    if (vibe) add(CreateChoice("Vibe mix", "Describe a mood and get a mix from your library", Icons.Rounded.AutoAwesome, vibeMix))
}

/**
 * The Create menu, over everything: the page darkens, a card of [choices] rises just above the
 * tab bar ([barHeight] tall, over the system bar), and the Create tab (the last of [tabs]) turns
 * into a round close button ([progress], with its plus [iconTop] down the bar). Tapping outside, the close button or Back puts it away.
 */
@Composable
fun CreateMenu(
    visible: MutableTransitionState<Boolean>,
    choices: List<CreateChoice>,
    barHeight: Dp,
    tabs: Int,
    progress: Float,
    iconTop: Dp,
    onDismiss: () -> Unit,
) {
    if (visible.currentState || visible.targetState) BackHandler(onBack = onDismiss)
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            AnimatedVisibility(
                visible,
                enter = fadeIn(tween(200)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 3 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 4 },
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(lerp(scheme.surface, Color.White, 0.13f))
                        .padding(vertical = 8.dp),
                ) {
                    choices.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onDismiss(); c.onClick() }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(c.icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) }
                            Spacer(Modifier.width(14.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(c.title, color = scheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(c.detail, color = scheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(barHeight + 6.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        // The Create tab's plus, over the darkening: as Spotify's, it turns a quarter of the way
        // round into a cross while a circle fades in behind it, grey to white, and the cross goes
        // from light to black on it. [progress] runs 0 (the plus) to 1 (the close button), and
        // [iconTop] is how far down the bar the plus's middle sits.
        if (progress > 0f) {
            val tabWidth = maxWidth / tabs
            val light = scheme.onSurfaceVariant
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .offset(x = tabWidth * (tabs - 1) + (tabWidth - 42.dp) / 2, y = -(barHeight - iconTop - 21.dp))
                    .size(42.dp)
                    .graphicsLayer { alpha = (progress * 4f).coerceAtMost(1f) }
                    .clip(CircleShape)
                    .background(lerp(Color(0xFF7A7A7A), Color.White, progress).copy(alpha = progress))
                    .clickable(role = Role.Button, onClickLabel = "Close", onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    FloeIcons.Create, contentDescription = "Close",
                    tint = lerp(light, Color.Black, progress),
                    modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = 45f * progress },
                )
            }
        }
    }
}
