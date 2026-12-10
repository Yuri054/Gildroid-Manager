package com.floe.app.ui.components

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
import androidx.compose.material.icons.outlined.FavoriteBorder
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
    val progress = rememberProgress(app.player, everyMs = 500)
    val plain = LocalFloeStyle.current.layout.miniPlayer == "plain"
    val tinted = coverTint(song.coverArt, MaterialTheme.colorScheme.surfaceContainerHighest, strength = 1.4f)
    val background = if (plain) MaterialTheme.colorScheme.surfaceContainerHigh else tinted
    val content = contentOn(background)
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val isStarred = starred(song.id, song.starred)
    // With a cover accent, the heart and progress line take the song's colour.
    val accent = if (LocalFloeStyle.current.layout.coverAccent) coverAccent(song.coverArt) else null

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(if (plain) MaterialTheme.shapes.extraLarge else RoundedCornerShape(10.dp))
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
                        .padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(song.coverArt, 42.dp, shape = RoundedCornerShape(6.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            state.error ?: song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.error != null) MaterialTheme.colorScheme.error else content.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { app.setStarred(song.id, StarKind.SONG, !isStarred) }) {
                        Icon(
                            if (isStarred) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isStarred) "Unlike" else "Like",
                            tint = if (isStarred && accent != null) accent else LocalContentColor.current,
                        )
                    }
                    IconButton(onClick = app.player::toggle) {
                        Icon(
                            if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.playing) "Pause" else "Play",
                        )
                    }
                }
                // The song's progress, as a thin line along the bottom.
                Box(Modifier.fillMaxWidth().padding(horizontal = if (plain) 20.dp else 8.dp).height(2.dp).background(content.copy(alpha = 0.2f))) {
                    Box(
                        Modifier.fillMaxWidth(progress.fraction).height(2.dp).then(
                            when {
                                accent != null -> Modifier.background(accent)
                                hasGradient -> Modifier.background(Brush.horizontalGradient(accentColors(emptyList())))
                                else -> Modifier.background(content)
                            },
                        ),
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
