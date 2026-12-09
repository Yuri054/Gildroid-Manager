@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.mule.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.mule.app.audio.Mic
import com.mule.app.audio.NoteTracker
import com.mule.app.audio.Notes
import com.mule.app.audio.Tuning
import com.mule.app.data.KeyFinder
import com.mule.app.data.Riff
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import com.mule.app.ui.components.AppTitle
import com.mule.app.ui.components.NeedsMic
import com.mule.app.ui.components.formatTime
import com.mule.app.ui.theme.TitleFont
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** How many seconds of pitch the lane shows. */
private const val LANE_SECONDS = 6.0

/**
 * The pitch finder: sing or play and see which notes they are, as they scroll by. Record
 * keeps the sound as a riff, with the notes it heard and a guess at the key.
 * As [capture], it's the "record a riff" screen opened from Riffs, which starts recording
 * straight away.
 */
@Composable
fun ListenScreen(
    mic: Mic,
    settings: Settings,
    riffs: Riffs,
    appScope: CoroutineScope,
    capture: Boolean,
    onSaved: (Long) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = if (capture) ScaffoldDefaults.contentWindowInsets else WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (capture) {
                TopAppBar(
                    title = { Text("New riff") },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    },
                )
            } else {
                CenterAlignedTopAppBar(
                    title = { AppTitle() },
                    actions = {
                        IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                    },
                )
            }
        },
    ) { padding ->
        NeedsMic(if (capture) "to record your riff" else "to hear what you play or sing", Modifier.padding(padding)) {
            Listener(mic, settings, riffs, appScope, capture, snackbar, onSaved, Modifier.padding(padding))
        }
    }
}

/** A recording in progress: its file and the notes heard so far (touched only on the mic's thread until it stops). */
private class Take(val file: File, val started: Long) {
    val tracker = NoteTracker()
    var zero = -1.0
}

@Composable
private fun Listener(
    mic: Mic,
    settings: Settings,
    riffs: Riffs,
    appScope: CoroutineScope,
    autoRecord: Boolean,
    snackbar: SnackbarHostState,
    onSaved: (Long) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    var take by remember { mutableStateOf<Take?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    val history = remember { ArrayDeque<Pair<Double, Double?>>() }
    val live = remember { NoteTracker() }
    var version by remember { mutableIntStateOf(0) }

    fun startRecording() {
        if (take != null) return
        val t = Take(riffs.newFile("wav"), System.currentTimeMillis())
        mic.startRecording(t.file) { r ->
            if (t.zero < 0) t.zero = r.time - Mic.HOP.toDouble() / Mic.SAMPLE_RATE
            t.tracker.add(r.time - t.zero, r.pitch?.takeIf { it.clarity > 0.8f }?.exactMidi)
        }
        take = t
        elapsed = 0
    }

    /** Stops recording and keeps it as a riff; [show] opens it afterwards. */
    fun stopRecording(show: Boolean) {
        val t = take ?: return
        take = null
        val ms = mic.stopRecording()
        appScope.launch {
            if (ms < 700) {
                t.file.delete()
                if (show) scope.launch { snackbar.showSnackbar("Too short to keep") }
                return@launch
            }
            val notes = t.tracker.finish(ms / 1000.0)
            val tuning = settings.tuning.value
            val id = riffs.add(
                Riff(
                    id = 0,
                    title = riffs.nextTitle(video = false),
                    file = t.file.name,
                    durationMs = ms,
                    created = t.started,
                    key = KeyFinder.of(notes)?.label.orEmpty(),
                    tuning = if (tuning == Tuning.CHROMATIC) "" else tuning.label,
                    notes = notes,
                ),
            )
            riffs.practised(ms / 1000)
            if (show) onSaved(id)
        }
    }

    LifecycleStartEffect(mic) {
        mic.acquire()
        onStopOrDispose {
            // Leaving mid-take keeps what was recorded.
            stopRecording(show = false)
            mic.release()
        }
    }
    PracticeTimer(riffs, mic)
    LaunchedEffect(Unit) { if (autoRecord) startRecording() }
    LaunchedEffect(take) {
        val t = take ?: return@LaunchedEffect
        while (true) {
            elapsed = System.currentTimeMillis() - t.started
            delay(200)
        }
    }

    // Follow the mic: keep a few seconds of pitch for the lane, and the notes heard.
    LaunchedEffect(mic) {
        mic.reading.collect { r ->
            if (r == null) return@collect
            val midi = r.pitch?.takeIf { it.clarity > 0.8f }?.exactMidi
            history.addLast(r.time to midi)
            while (history.isNotEmpty() && r.time - history.first().first > LANE_SECONDS) history.removeFirst()
            live.add(r.time, midi)
            version++
        }
    }

    @Suppress("UNUSED_VARIABLE") val redraw = version // read, so the screen redraws with each reading
    val current = history.lastOrNull()?.second
    val notes = live.notes.takeLast(24)
    val key = remember(notes.size) { KeyFinder.of(live.notes) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (current == null) "–" else Notes.name(current.roundToInt()),
                fontSize = 72.sp,
                fontFamily = TitleFont,
                fontWeight = FontWeight.Bold,
            )
            if (current != null) {
                Text(
                    Notes.octave(current.roundToInt()).toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 2.dp, bottom = 16.dp),
                )
            }
        }
        Text(
            if (current == null) "Sing or play a note" else {
                val cents = ((current - current.roundToInt()) * 100).roundToInt()
                "%.1f Hz · %+d cents".format(Notes.frequency(current, settings.a4.value.toDouble()), cents)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Lane(history.toList(), Modifier.fillMaxWidth().height(220.dp))
        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val recording = take != null
            Button(
                onClick = { if (recording) stopRecording(show = true) else startRecording() },
                colors = if (recording) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
            ) {
                Icon(if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (recording) "Stop  ${formatTime(elapsed)}" else "Record")
            }
            OutlinedButton(onClick = { live.clear(); version++ }) {
                Icon(Icons.Outlined.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clear")
            }
        }
        if (take != null) {
            Text(
                "Recording. Stop to keep it in your riffs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            if (key != null) "Sounds like ${key.label}" else "Notes heard",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (notes.isEmpty()) {
            Text(
                "The notes you play show up here, so you can work out a melody by ear.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            NoteChips(notes, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The notes in a row of small chips, like "E2 G2 A2". */
@Composable
fun NoteChips(notes: List<NoteTracker.Note>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEach { n ->
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    Notes.label(n.midi),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** The pitch over the last few seconds, on a lane of note lines, newest on the right. */
@Composable
private fun Lane(points: List<Pair<Double, Double?>>, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val lines = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.primary
    val heard = points.mapNotNull { it.second }
    // Keep the notes being played in view: centre on the recent ones, about an octave and a bit tall.
    val middle = if (heard.isEmpty()) 52.0 else heard.takeLast(40).sorted()[heard.takeLast(40).size / 2]
    val low = middle.roundToInt() - 7
    val high = middle.roundToInt() + 7
    val now = points.lastOrNull()?.first ?: 0.0
    Canvas(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        val labelWidth = 36.dp.toPx()
        fun y(midi: Double) = size.height * (1 - (midi - low + 0.5) / (high - low + 1)).toFloat()
        fun x(time: Double) = labelWidth + (size.width - labelWidth) * (1 - ((now - time) / LANE_SECONDS)).toFloat()
        for (m in low..high) {
            val natural = Notes.name(m).length == 1
            drawLine(lines.copy(alpha = if (natural) 0.8f else 0.3f), Offset(labelWidth, y(m.toDouble())), Offset(size.width, y(m.toDouble())), 1.dp.toPx())
            if (natural) {
                val text = measurer.measure(Notes.label(m), TextStyle(fontSize = 10.sp, color = labelColor))
                drawText(text, topLeft = Offset(6.dp.toPx(), y(m.toDouble()) - text.size.height / 2f))
            }
        }
        var previous: Pair<Double, Double>? = null
        for ((t, m) in points) {
            if (m == null || m < low - 0.5 || m > high + 0.5) {
                previous = null
                continue
            }
            val p = previous
            if (p != null && t - p.first < 0.1) {
                drawLine(ink, Offset(x(p.first), y(p.second)), Offset(x(t), y(m)), 4.dp.toPx(), cap = StrokeCap.Round)
            } else {
                drawCircle(ink, 2.dp.toPx(), Offset(x(t), y(m)))
            }
            previous = t to m
        }
    }
}
