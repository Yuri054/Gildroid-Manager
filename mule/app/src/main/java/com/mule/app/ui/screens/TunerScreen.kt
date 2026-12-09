@file:OptIn(ExperimentalMaterial3Api::class)

package com.mule.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.audio.Mic
import com.mule.app.audio.Notes
import com.mule.app.audio.Pitch
import com.mule.app.audio.Tone
import com.mule.app.audio.Tuning
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import com.mule.app.ui.components.AppTitle
import com.mule.app.ui.components.NeedsMic
import com.mule.app.ui.theme.InTune
import com.mule.app.ui.theme.TitleFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Within this many cents counts as in tune. */
private const val IN_TUNE_CENTS = 5.0

@Composable
fun TunerScreen(mic: Mic, settings: Settings, riffs: Riffs, onOpenSettings: () -> Unit, modifier: Modifier) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        NeedsMic("to hear your strings", Modifier.padding(padding)) {
            Tuner(mic, settings, riffs, Modifier.padding(padding))
        }
    }
}

@Composable
private fun Tuner(mic: Mic, settings: Settings, riffs: Riffs, modifier: Modifier) {
    LifecycleStartEffect(mic) {
        mic.acquire()
        onStopOrDispose { mic.release() }
    }
    DisposableEffect(Unit) { onDispose { Tone.stop() } }
    PracticeTimer(riffs, mic)

    val reading by mic.reading.collectAsStateWithLifecycle()
    val failed by mic.failed.collectAsStateWithLifecycle()
    val tuning by settings.tuning.collectAsStateWithLifecycle()
    val a4 by settings.a4.collectAsStateWithLifecycle()

    // Hold the last pitch for a moment after the string fades, so the reading doesn't flicker away.
    var shown by remember { mutableStateOf<Pitch?>(null) }
    var heardAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reading) {
        val p = reading?.pitch
        val now = System.currentTimeMillis()
        if (p != null && p.clarity > 0.85f) {
            shown = p
            heardAt = now
        } else if (now - heardAt > 1200) {
            shown = null
        }
    }

    val pitch = shown
    val string = if (pitch != null) tuning.nearestString(pitch.exactMidi) else -1
    // Against a string, how far off its note (which can be more than a semitone); chromatic, the nearest note.
    val target = if (string >= 0) tuning.strings[string] else pitch?.midi
    val cents = if (pitch != null && target != null) (pitch.exactMidi - target) * 100 else 0.0
    val inTune = pitch != null && abs(cents) <= IN_TUNE_CENTS
    val needle by animateFloatAsState(
        cents.coerceIn(-50.0, 50.0).toFloat(),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 120f),
        label = "needle",
    )

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TuningPicker(tuning, settings::setTuning)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(2f), contentAlignment = Alignment.BottomCenter) {
            Gauge(needle, pitch != null, inTune)
        }
        Text(
            when {
                target == null -> "–"
                else -> Notes.name(target)
            },
            fontSize = 88.sp,
            fontFamily = TitleFont,
            fontWeight = FontWeight.Bold,
            color = if (inTune) InTune else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            when {
                failed -> "Another app is using the microphone"
                pitch == null -> "Play a string"
                inTune -> "In tune"
                abs(cents) > 50 -> if (cents < 0) "Tune up a lot" else "Tune down a lot"
                cents < 0 -> "${abs(cents).roundToInt()} cents flat: tune up"
                else -> "${cents.roundToInt()} cents sharp: tune down"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (pitch != null) "%.1f Hz · %s".format(pitch.frequency, Notes.label(pitch.midi)) else " ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
        if (tuning.strings.isNotEmpty()) {
            Text(
                "Tap a string to hear it",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                tuning.strings.forEachIndexed { i, midi ->
                    val label = Notes.name(midi)
                    val play = { Tone.play(Notes.frequency(midi, a4.toDouble())) }
                    if (i == string) {
                        FilledTonalButton(onClick = play, modifier = Modifier.weight(1f), contentPadding = StringPadding) {
                            Text(label, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(onClick = play, modifier = Modifier.weight(1f), contentPadding = StringPadding) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
        }
        Text(
            "A4 = $a4 Hz",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }
}

private val StringPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 8.dp)

@Composable
private fun TuningPicker(tuning: Tuning, onPick: (Tuning) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(if (tuning.strings.isEmpty()) tuning.label else "${tuning.label} · ${tuning.notes}") },
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Tuning.entries.forEach { t ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(t.label)
                            if (t.notes.isNotEmpty()) {
                                Text(t.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    onClick = {
                        onPick(t)
                        open = false
                    },
                )
            }
        }
    }
}

/** A half-dial from -50 to +50 cents, with the needle at [cents]. */
@Composable
private fun Gauge(cents: Float, active: Boolean, inTune: Boolean) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    val tick = MaterialTheme.colorScheme.onSurfaceVariant
    val needleColor = when {
        inTune -> InTune
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        val r = minOf(size.width / 2, size.height) * 0.95f
        val center = Offset(size.width / 2, size.height)
        fun at(c: Float, radius: Float): Offset {
            // -50 cents is far left, +50 far right, 0 straight up.
            val angle = PI * (0.5 - c / 100.0)
            return Offset(center.x + (radius * cos(angle)).toFloat(), center.y - (radius * sin(angle)).toFloat())
        }
        drawArc(
            outline,
            startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
            style = Stroke(width = 2.dp.toPx()),
        )
        // The in-tune zone.
        drawArc(
            InTune.copy(alpha = 0.35f),
            startAngle = 270f - IN_TUNE_CENTS.toFloat() * 1.8f, sweepAngle = IN_TUNE_CENTS.toFloat() * 3.6f, useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
            style = Stroke(width = 10.dp.toPx()),
        )
        for (c in -50..50 step 10) {
            val long = c % 50 == 0 || c == 0
            drawLine(tick, at(c.toFloat(), r), at(c.toFloat(), r * if (long) 0.85f else 0.9f), strokeWidth = 2.dp.toPx())
        }
        drawLine(needleColor, center, at(cents, r * 0.92f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(needleColor, radius = 7.dp.toPx(), center = center)
    }
}
