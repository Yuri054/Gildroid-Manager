package com.floe.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import com.floe.app.ui.theme.hasGradient
import com.floe.app.ui.theme.accentColors
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.floe.app.api.StarKind
import com.floe.app.player.PlayerConnection
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Where the song is, updated a few times a second while it plays. */
class Progress(val positionMs: Long, val durationMs: Long) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Composable
fun rememberProgress(player: PlayerConnection, everyMs: Long = 250): Progress {
    val state by player.state.collectAsState()
    var position by remember { mutableLongStateOf(player.positionMs()) }
    var duration by remember { mutableLongStateOf(player.durationMs()) }
    // Keeps reading while it plays or loads (after a seek it loads at the new place), then once more.
    LaunchedEffect(state.playing, state.buffering, state.index, state.current?.id) {
        do {
            position = player.positionMs()
            duration = player.durationMs()
            delay(everyMs)
        } while (state.playing || state.buffering)
        position = player.positionMs()
        duration = player.durationMs()
    }
    return Progress(position, duration)
}

/**
 * The song that's on, as a card floating over the tabs in its cover's colour. Tap for the
 * full player; swipe it sideways for the next or previous song.
 */
@Composable
fun MiniPlayer(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val state by app.player.state.collectAsState()
    val song = state.current ?: return
    val kind = LocalFloeStyle.current.layout.miniPlayer
    val plain = kind == "plain"
    // "deep": a dark shade of the cover's colour, always with light text, like a lit panel.
    val deep = kind == "deep"
    val check = LocalFloeStyle.current.layout.player == "scroll"
    val tinted = coverTint(song.coverArt, MaterialTheme.colorScheme.surfaceContainerHighest, strength = 1.4f)
    val shade = if (deep) deepShade(rememberCoverColor(song.coverArt, accent = true) ?: rememberCoverColor(song.coverArt)) else null
    val deepBackground by androidx.compose.animation.animateColorAsState(shade ?: MaterialTheme.colorScheme.surfaceContainerHigh, label = "mini")
    val background = when {
        plain -> MaterialTheme.colorScheme.surfaceContainerHigh
        deep -> deepBackground
        else -> tinted
    }
    val content = if (deep) Color.White else contentOn(background)
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val isStarred = starred(song.id, song.starred)
    // With a cover accent, the heart and progress line take the song's colour.
    val accent = if (LocalFloeStyle.current.layout.coverAccent) coverAccent(song.coverArt) else null

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(
                when {
                    plain -> MaterialTheme.shapes.extraLarge
                    deep -> RoundedCornerShape(6.dp)
                    else -> RoundedCornerShape(10.dp)
                },
            )
            .background(background)
            .then(if (plain) Modifier.edges(MaterialTheme.shapes.extraLarge) else Modifier)
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            drag < -threshold -> app.player.next()
                            drag > threshold -> app.player.previous()
                        }
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onHorizontalDrag = { change, amount -> change.consume(); drag += amount },
                )
            }
            .clickable { nav.nowPlaying() },
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .offset { IntOffset((drag * 0.5f).roundToInt(), 0) }
                        .padding(start = if (deep) 6.dp else 8.dp, end = 2.dp, top = if (deep) 6.dp else 8.dp, bottom = if (deep) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(song.coverArt, if (deep) 40.dp else 42.dp, shape = RoundedCornerShape(if (deep) 4.dp else 6.dp))
                    Spacer(Modifier.width(10.dp))
                    val output = com.floe.app.player.rememberOutputDevice()
                    Column(Modifier.weight(1f)) {
                        if (output.isPhone || state.error != null) {
                            Text(song.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (deep) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                state.error ?: song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.error != null) MaterialTheme.colorScheme.error else content.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            // Playing on headphones, a car or a speaker: the song and artist on one line, and where under it.
                            Text(
                                androidx.compose.ui.text.buildAnnotatedString {
                                    withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = if (deep) FontWeight.Bold else FontWeight.SemiBold)) { append(song.title) }
                                    withStyle(androidx.compose.ui.text.SpanStyle(color = content.copy(alpha = 0.75f))) { append(" • " + song.artist) }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(com.floe.app.ui.screens.outputIcon(output), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(output.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    // Deep (Encore) buttons are 40dp, so the bar is Spotify's height: 53dp to Floe's 59.
                    val buttonSize = if (deep) Modifier.size(40.dp) else Modifier
                    // Where it plays (Floe Connect), as on Spotify's.
                    ConnectButton(buttonSize, size = 24.dp)
                    IconButton(onClick = { app.setStarred(song.id, StarKind.SONG, !isStarred, song) }, modifier = buttonSize) {
                        // With the scrolling player, the plus that becomes a tick, as on its like button.
                        if (check) PlusCheck(
                            isStarred,
                            size = 22.dp,
                            contentDescription = if (isStarred) "Unlike" else "Like",
                            ring = LocalContentColor.current,
                            fill = accent ?: MaterialTheme.colorScheme.primary,
                            mark = if (accent != null) Color.Black else MaterialTheme.colorScheme.onPrimary,
                        ) else Icon(
                            when {
                                // With the scrolling player, a tick in a circle, as on its like button.
                                check && isStarred -> Icons.Rounded.CheckCircle
                                check -> Icons.Outlined.AddCircleOutline
                                isStarred -> Icons.Rounded.Favorite
                                else -> Icons.Outlined.FavoriteBorder
                            },
                            contentDescription = if (isStarred) "Unlike" else "Like",
                            tint = when {
                                isStarred && accent != null -> accent
                                isStarred && deep -> MaterialTheme.colorScheme.primary
                                else -> LocalContentColor.current
                            },
                        )
                    }
                    IconButton(onClick = app.player::toggle, modifier = buttonSize) {
                        Icon(
                            if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.playing) "Pause" else "Play",
                            modifier = if (deep) Modifier.size(30.dp) else Modifier,
                        )
                    }
                }
                // The song's progress, as a thin line along the bottom.
                Box(Modifier.fillMaxWidth().padding(horizontal = if (plain) 20.dp else 8.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(content.copy(alpha = if (deep) 0.25f else 0.2f))) {
                    ProgressFill(
                        app.player,
                        when {
                            accent != null -> Modifier.background(accent)
                            hasGradient -> Modifier.background(Brush.horizontalGradient(accentColors(emptyList())))
                            else -> Modifier.background(content)
                        },
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

/** A cover colour taken down to a deep shade that white text reads well on. */
private fun deepShade(c: Color?): Color? {
    c ?: return null
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtMost(0.8f)
    hsv[2] = 0.22f + hsv[1] * 0.05f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The filled part of the mini player's progress line: it alone redraws as the song goes on, not the whole card. */
@Composable
private fun ProgressFill(player: PlayerConnection, fill: Modifier) {
    val progress = rememberProgress(player, everyMs = 500)
    Box(Modifier.fillMaxWidth(progress.fraction).height(2.dp).then(fill))
}
