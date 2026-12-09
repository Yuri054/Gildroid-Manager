@file:OptIn(ExperimentalMaterial3Api::class)

package com.mule.app.ui.screens

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.audio.Analyzer
import com.mule.app.audio.Tuning
import com.mule.app.audio.WavWriter
import com.mule.app.data.KeyFinder
import com.mule.app.data.Riff
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import com.mule.app.data.parseTags
import com.mule.app.ui.components.SectionHeader
import com.mule.app.ui.components.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val SPEEDS = listOf(0.5f, 0.75f, 0.9f, 1f)

@Composable
fun RiffScreen(riffs: Riffs, settings: Settings, appScope: CoroutineScope, id: Long, onBack: () -> Unit) {
    val all by riffs.all.collectAsStateWithLifecycle()
    val riff = all?.firstOrNull { it.id == id }
    if (riff == null) {
        // Deleted, or gone after a restore.
        LaunchedEffect(all) { if (all != null) onBack() }
        return
    }
    RiffDetail(riff, riffs, settings, appScope, onBack)
}

/** Plays a riff, whether a MediaPlayer of our own (sound) or the one inside a VideoView. */
private class Transport {
    var player: MediaPlayer? = null
    var video: VideoView? = null

    val playing: Boolean get() = runCatching { video?.isPlaying ?: player?.isPlaying ?: false }.getOrDefault(false)
    val position: Int get() = runCatching { video?.currentPosition ?: player?.currentPosition ?: 0 }.getOrDefault(0)

    fun play(speed: Float) {
        runCatching { video?.start() ?: player?.start() }
        speed(speed)
    }

    fun pause() {
        runCatching { video?.pause() ?: player?.pause() }
    }

    fun seek(ms: Int) {
        runCatching { video?.seekTo(ms) ?: player?.seekTo(ms) }
    }

    /** Slows or speeds playback, keeping the pitch. Only while playing: on a paused player it would start it. */
    fun speed(speed: Float) {
        val p = player ?: return
        runCatching { if (p.isPlaying) p.playbackParams = p.playbackParams.setSpeed(speed) }
    }
}

@Composable
private fun RiffDetail(riff: Riff, riffs: Riffs, settings: Settings, appScope: CoroutineScope, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(riff.file) { riffs.file(riff) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    // What you're editing, saved a moment after you stop typing.
    var title by rememberSaveable(riff.id) { mutableStateOf(riff.title) }
    var key by rememberSaveable(riff.id) { mutableStateOf(riff.key) }
    var bpm by rememberSaveable(riff.id) { mutableStateOf(riff.bpm?.toString().orEmpty()) }
    var tuning by rememberSaveable(riff.id) { mutableStateOf(riff.tuning) }
    var tags by rememberSaveable(riff.id) { mutableStateOf(riff.tags.joinToString(", ")) }
    var memo by rememberSaveable(riff.id) { mutableStateOf(riff.memo) }
    fun edited(r: Riff) = r.copy(
        title = title.trim().ifEmpty { r.title },
        key = key.trim(),
        bpm = bpm.toIntOrNull()?.takeIf { it in 20..400 },
        tuning = tuning,
        tags = parseTags(tags),
        memo = memo,
    )
    val latest = rememberUpdatedRiff(riff)
    LaunchedEffect(title, key, bpm, tuning, tags, memo) {
        delay(500)
        val r = edited(latest.value)
        if (r != latest.value) riffs.update(r)
    }
    DisposableEffect(Unit) {
        onDispose {
            val r = edited(latest.value)
            if (r != latest.value) appScope.launch { riffs.update(r) }
        }
    }

    // Playback.
    val transport = remember { Transport() }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(riff.durationMs.toInt()) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var loop by rememberSaveable { mutableStateOf(false) }
    var markA by rememberSaveable { mutableStateOf<Int?>(null) }
    var markB by rememberSaveable { mutableStateOf<Int?>(null) }
    var peaks by remember { mutableStateOf<FloatArray?>(null) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    // Milliseconds played, counted as practice; not state, as nothing on screen shows it.
    val played = remember { longArrayOf(0L) }

    fun onEnd() {
        if (loop || markB != null) {
            transport.seek(markA ?: 0)
            transport.play(speed)
        } else {
            playing = false
            transport.seek(markA ?: 0)
        }
    }

    if (!riff.isVideo) {
        DisposableEffect(file) {
            val p = runCatching { MediaPlayer().apply { setDataSource(file.path); prepare() } }.getOrNull()
            transport.player = p
            p?.setOnCompletionListener { onEnd() }
            if (p != null && p.duration > 0) duration = p.duration
            onDispose {
                transport.player = null
                p?.release()
            }
        }
        LaunchedEffect(file) {
            peaks = withContext(Dispatchers.IO) { WavWriter.read(file)?.second?.let { Analyzer.peaks(it, 120) } }
        }
    } else {
        LaunchedEffect(file) {
            aspect = withContext(Dispatchers.IO) { videoAspect(file) } ?: aspect
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        transport.pause()
        playing = false
    }
    LaunchedEffect(playing) {
        var last = System.currentTimeMillis()
        while (true) {
            position = transport.position
            val b = markB
            if (playing && b != null && position >= b) transport.seek(markA ?: 0)
            if (playing) {
                val now = System.currentTimeMillis()
                played[0] += now - last
                last = now
            }
            delay(if (playing) 30 else 250)
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (played[0] >= 1000) appScope.launch { riffs.practised(played[0] / 1000) } }
    }

    fun toggle() {
        if (playing) {
            transport.pause()
            playing = false
        } else {
            val a = markA
            if (a != null && (position < a || markB?.let { position >= it } == true)) transport.seek(a)
            transport.play(speed)
            playing = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title.ifBlank { riff.title }, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { scope.launch { riffs.update(edited(riff).copy(starred = !riff.starred)) } }) {
                        Icon(
                            if (riff.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (riff.starred) "Unstar" else "Star",
                        )
                    }
                    IconButton(onClick = { share(context, file, riff) }) { Icon(Icons.Outlined.Share, contentDescription = "Share") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            if (riff.isVideo) {
                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(androidx.compose.ui.graphics.Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = { c ->
                            VideoView(c).apply {
                                setOnPreparedListener { mp ->
                                    transport.player = mp
                                    if (mp.duration > 0) duration = mp.duration
                                    seekTo(1) // shows the first frame
                                }
                                setOnCompletionListener { onEnd() }
                                setOnErrorListener { _, _, _ -> playing = false; true }
                                setVideoPath(file.path)
                                transport.video = this
                            }
                        },
                        onRelease = { v ->
                            transport.video = null
                            transport.player = null
                            v.stopPlayback()
                        },
                        modifier = Modifier.aspectRatio(aspect),
                    )
                }
            }
            Timeline(
                peaks = peaks,
                position = position,
                duration = duration,
                markA = markA,
                markB = markB,
                onSeek = {
                    transport.seek(it)
                    position = it
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(if (riff.isVideo) 36.dp else 88.dp),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(formatTime(position.toLong()), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(formatTime(duration.toLong()), style = MaterialTheme.typography.labelMedium)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MarkButton("A", markA) { markA = if (markA == null) position.also { if (markB?.let { b -> b <= it } == true) markB = null } else null }
                IconButton(onClick = {
                    val back = (position - 5000).coerceAtLeast(markA ?: 0)
                    transport.seek(back)
                    position = back
                }) { Icon(Icons.Outlined.Replay5, contentDescription = "Back 5 seconds") }
                FilledIconButton(onClick = ::toggle, modifier = Modifier.size(64.dp)) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconToggleButton(checked = loop, onCheckedChange = { loop = it }) {
                    Icon(
                        Icons.Outlined.Repeat,
                        contentDescription = "Loop",
                        tint = if (loop) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MarkButton("B", markB) {
                    markB = if (markB == null && position > (markA ?: -1)) position else null
                }
            }
            Text(
                when {
                    markA != null && markB != null -> "Looping ${formatTime(markA!!.toLong())} to ${formatTime(markB!!.toLong())}"
                    markA != null -> "Set B to loop from A"
                    else -> "Set A and B to loop a part"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                SPEEDS.forEach { s ->
                    FilterChip(
                        selected = speed == s,
                        onClick = {
                            speed = s
                            transport.speed(s)
                        },
                        label = { Text("${(s * 100).toInt()}%") },
                    )
                }
            }

            SectionHeader("Notes")
            if (riff.notes.isNotEmpty()) {
                NoteChips(riff.notes, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
            } else if (!riff.isVideo) {
                var finding by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = {
                        finding = true
                        appScope.launch {
                            val notes = withContext(Dispatchers.Default) { Analyzer.notes(file, settings.a4.value.toDouble()) }.orEmpty()
                            val r = edited(latest.value)
                            val found = KeyFinder.of(notes)?.label
                            riffs.update(r.copy(notes = notes, key = r.key.ifEmpty { found.orEmpty() }))
                            if (r.key.isEmpty() && found != null) key = found
                            finding = false
                        }
                    },
                    enabled = !finding,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (finding) "Listening…" else "Find the notes")
                }
            } else {
                Text(
                    "Notes are found in sound recordings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            SectionHeader("Details")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(key, { key = it }, label = { Text("Key") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        bpm,
                        { bpm = it.filter(Char::isDigit).take(3) },
                        label = { Text("Tempo (bpm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                TuningField(tuning, settings) { tuning = it }
                OutlinedTextField(
                    tags,
                    { tags = it },
                    label = { Text("Tags") },
                    placeholder = { Text("e.g. metal, intro, song idea") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    memo,
                    { memo = it },
                    label = { Text("Notes to yourself") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Recorded ${riff.date()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this riff?") },
            text = { Text("\"${riff.title}\" and its recording will be gone for good.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    transport.pause()
                    appScope.launch { riffs.delete(riff) }
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Always the newest copy of the riff, for saves that happen after a recomposition. */
@Composable
private fun rememberUpdatedRiff(riff: Riff) = androidx.compose.runtime.rememberUpdatedState(riff)

@Composable
private fun MarkButton(label: String, at: Int?, onClick: () -> Unit) {
    FilterChip(
        selected = at != null,
        onClick = onClick,
        label = { Text(if (at == null) label else "$label ${formatTime(at.toLong())}") },
    )
}

@Composable
private fun TuningField(value: String, settings: Settings, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val custom by settings.customTunings.collectAsStateWithLifecycle()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = value.ifEmpty { "Not set" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Tuning") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Not set") }, onClick = { onChange(""); open = false })
            (Tuning.PRESETS + custom).filter { it.strings.isNotEmpty() }.forEach { t ->
                DropdownMenuItem(
                    text = { Text("${t.label}  ·  ${t.notes}") },
                    onClick = { onChange(t.label); open = false },
                )
            }
        }
    }
}

/** The riff as a waveform (or a plain bar for a video) with where it's at, the A–B loop, and tap or drag to seek. */
@Composable
private fun Timeline(
    peaks: FloatArray?,
    position: Int,
    duration: Int,
    markA: Int?,
    markB: Int?,
    onSeek: (Int) -> Unit,
    modifier: Modifier,
) {
    val played = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.outlineVariant
    val loopColor = MaterialTheme.colorScheme.tertiaryContainer
    val seekTo = { x: Float, width: Int -> onSeek(((x / width).coerceIn(0f, 1f) * duration).toInt()) }
    Canvas(
        modifier
            .pointerInput(duration) { detectTapGestures { seekTo(it.x, size.width) } }
            .pointerInput(duration) { detectHorizontalDragGestures { change, _ -> seekTo(change.position.x, size.width) } },
    ) {
        if (duration <= 0) return@Canvas
        fun x(ms: Int) = size.width * ms / duration.toFloat()
        val a = markA
        if (a != null) {
            val end = markB?.let(::x) ?: size.width
            drawRect(loopColor, Offset(x(a), 0f), Size(end - x(a), size.height))
        }
        val at = x(position)
        if (peaks == null) {
            val y = size.height / 2
            drawLine(rest, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
            drawLine(played, Offset(0f, y), Offset(at, y), 4.dp.toPx(), StrokeCap.Round)
        } else {
            val step = size.width / peaks.size
            peaks.forEachIndexed { i, p ->
                val cx = step * (i + 0.5f)
                val h = (size.height * (0.08f + 0.92f * p)) / 2
                drawLine(
                    if (cx <= at) played else rest,
                    Offset(cx, size.height / 2 - h),
                    Offset(cx, size.height / 2 + h),
                    strokeWidth = step * 0.6f,
                    cap = StrokeCap.Round,
                )
            }
        }
        drawLine(played, Offset(at, 0f), Offset(at, size.height), 2.dp.toPx())
    }
}

/** Width over height of a video, turned the way it plays, or null if it can't be read. */
private fun videoAspect(file: File): Float? = runCatching {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.path)
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: return null
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: return null
        val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        if (w <= 0 || h <= 0) null else if (rotation % 180 != 0) h / w else w / h
    } finally {
        r.release()
    }
}.getOrNull()

private fun share(context: android.content.Context, file: File, riff: Riff) {
    val uri = runCatching { FileProvider.getUriForFile(context, context.packageName + ".files", file) }.getOrNull() ?: return
    val send = Intent(Intent.ACTION_SEND)
        .setType(if (riff.isVideo) "video/mp4" else "audio/wav")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TITLE, riff.title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, riff.title)) }
}
