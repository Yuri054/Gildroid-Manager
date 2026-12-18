package com.floe.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floe.app.api.Song
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Downloads [songs] as the list [key] ("liked", "playlist:id", "album:id"), or takes it out of
 * downloads after asking. A down arrow in a ring, measured against Spotify's: 23dp across in a
 * line about 1.7dp wide. Pressed, it squashes and springs back as the arrow drops out of the
 * ring and falls back in from the top; while songs come, the arrow bobs and the ring fills in
 * the accent; once they're all here the accent floods the ring with a pop and a ripple.
 * A downloaded list is kept up to date with [songs] as they change.
 */
@Composable
fun DownloadButton(
    key: String,
    songs: List<Song>,
    modifier: Modifier = Modifier,
    size: Dp = 23.dp,
    /** The list's name and cover, for Your Library's Downloaded. */
    title: String? = null,
    cover: String? = null,
) {
    val app = LocalFloe.current
    val lists by app.downloads.lists.collectAsState()
    val have = app.downloads.songs.collectAsState()
    val coming = app.downloads.progress.collectAsState()
    val ids = remember(songs) { songs.map { it.id }.distinct() }
    val on = key in lists
    LaunchedEffect(on, ids) { if (on && ids.isNotEmpty()) app.downloads.download(key, songs, title, cover) }
    val fraction by remember(ids) {
        derivedStateOf {
            if (ids.isEmpty()) 0f else {
                val h = have.value
                val c = coming.value
                ids.sumOf { id -> if (id in h) 1.0 else (c[id] ?: 0f).toDouble() }.toFloat() / ids.size
            }
        }
    }
    val done = on && ids.isNotEmpty() && fraction >= 0.999f
    var asking by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val press = remember { Animatable(1f) }
    val drop = remember { Animatable(0f) }
    val fill = remember { Animatable(if (done) 1f else 0f) }
    val burst = remember { Animatable(1f) }
    val shown by animateFloatAsState(if (on) fraction else 0f, tween(350, easing = FastOutSlowInEasing), label = "download-arc")
    LaunchedEffect(done) {
        if (done && fill.value < 1f) {
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            fill.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
        } else if (!done) fill.animateTo(0f, tween(220))
    }
    val bob = rememberInfiniteTransition(label = "download-bob")
    val wave by bob.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "download-wave")

    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.onPrimary
    IconButton(
        onClick = {
            scope.launch {
                press.animateTo(0.78f, tween(80))
                press.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 520f))
            }
            if (on) asking = true else {
                scope.launch { drop.snapTo(0f); drop.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
                app.downloads.download(key, songs, title, cover)
            }
        },
        enabled = songs.isNotEmpty(),
        modifier = modifier,
    ) {
        Canvas(
            Modifier.size(size).semantics { contentDescription = if (on) "Remove from downloads" else "Download" },
        ) {
            val r = this.size.minDimension / 2f
            val line = r * 0.15f
            val f = fill.value.coerceAtLeast(0f)
            scale(press.value) {
                // The ripple, once everything's here.
                if (burst.value < 1f) {
                    val b = burst.value
                    drawCircle(accent.copy(alpha = (1f - b) * 0.8f), radius = r * (1f + 0.75f * b), style = Stroke(line * (1.4f - b)))
                }
                // The ring, and how much has come, from the top round to the right.
                drawCircle(if (on && !done) ring.copy(alpha = 0.45f) else ring, radius = r - line / 2f, style = Stroke(line))
                if (on && shown > 0f) drawArc(
                    accent, -90f, 360f * shown, false,
                    topLeft = Offset(line / 2f, line / 2f), size = Size(2 * r - line, 2 * r - line),
                    style = Stroke(line, cap = StrokeCap.Round),
                )
                if (f > 0f) drawCircle(accent, radius = r * f.coerceAtMost(1.12f))
                // The arrow: dropping through on a press, bobbing while songs come.
                val d = drop.value
                val travel = r * 1.3f
                val y = when {
                    d in 0.001f..0.999f -> if (d < 0.5f) d * 2f * travel else -travel + (d - 0.5f) * 2f * travel
                    on && !done -> sin(2 * PI * wave).toFloat() * r * 0.1f
                    else -> 0f
                }
                val inside = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r - line)) }
                clipPath(inside) {
                    translate(top = y) { arrow(lerpColor(if (on) accent else ring, mark, f.coerceIn(0f, 1f)), r, line * 1.05f) }
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Remove from downloads?") },
        text = { Text("You won't be able to play these songs without a connection.") },
        confirmButton = {
            TextButton(onClick = { asking = false; app.downloads.remove(key) }) { Text("Remove") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )
}

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

/** A down arrow centred in a circle of radius [r]: a stem and a chevron. */
private fun DrawScope.arrow(colour: Color, r: Float, width: Float) {
    val c = center
    drawLine(colour, Offset(c.x, c.y - r * 0.44f), Offset(c.x, c.y + r * 0.40f), width, StrokeCap.Round)
    val head = Path().apply {
        moveTo(c.x - r * 0.36f, c.y + r * 0.04f)
        lineTo(c.x, c.y + r * 0.42f)
        lineTo(c.x + r * 0.36f, c.y + r * 0.04f)
    }
    drawPath(head, colour, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * A song coming down: a faint ring filling in the accent, in place of the saved tick. Waiting
 * its turn, the ring stays empty.
 */
@Composable
fun SongDownloading(progress: Float, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    val shown by animateFloatAsState(progress, tween(300), label = "song-download")
    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size).semantics { contentDescription = "Downloading, ${(progress * 100).toInt()}%" }) {
            val line = this.size.minDimension * 0.11f
            val inset = line / 2f
            drawCircle(ring.copy(alpha = 0.35f), radius = this.size.minDimension / 2f - inset, style = Stroke(line))
            if (shown > 0f) drawArc(
                accent, -90f, 360f * shown, false,
                topLeft = Offset(inset, inset), size = Size(this.size.width - line, this.size.height - line),
                style = Stroke(line, cap = StrokeCap.Round),
            )
        }
    }
}

/** The small mark on a downloaded song, before its artist: an arrow cut into a filled circle. */
@Composable
fun DownloadedMark(modifier: Modifier = Modifier, size: Dp = 12.dp) {
    val accent = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier.size(size).semantics { contentDescription = "Downloaded" }) {
        val r = this.size.minDimension / 2f
        drawCircle(accent, radius = r)
        arrow(mark, r * 0.92f, r * 0.2f)
    }
}

/** Download, as a still icon for menus: a ring with an arrow, or once downloaded, filled in the accent. */
@Composable
fun DownloadGlyph(on: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val ring = androidx.compose.material3.LocalContentColor.current
    val accent = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val line = r * 0.14f
        if (on) {
            drawCircle(accent, radius = r)
            arrow(mark, r, line * 1.15f)
        } else {
            drawCircle(ring, radius = r - line / 2f, style = Stroke(line))
            arrow(ring, r, line)
        }
    }
}
