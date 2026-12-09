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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.mule.app.ui.components.TuningEditor
import com.mule.app.ui.theme.InTune
import com.mule.app.ui.theme.TitleFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Within this many cents counts as in tune. */
private const val IN_TUNE_CENTS = 5.0

/** The zone lit at the top of the dial: close enough that small turns of the peg are all that's left. */
private const val ZONE_CENTS = 10.0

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
        cents.coerceIn(-DIAL_CENTS.toDouble(), DIAL_CENTS.toDouble()).toFloat(),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 120f),
        label = "needle",
    )

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TuningPicker(settings, tuning, a4.toDouble())
        Spacer(Modifier.height(8.dp))
        Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1.75f), contentAlignment = Alignment.BottomCenter) {
            Gauge(needle, pitch != null, inTune)
        }
        Text(
            when {
                target == null -> "–"
                else -> Notes.name(target)
            },
            fontSize = 80.sp,
            lineHeight = 84.sp,
            fontFamily = TitleFont,
            fontWeight = FontWeight.Bold,
            color = if (inTune) InTune else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            if (pitch != null) "%.1f Hz".format(pitch.frequency) else "– Hz",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            when {
                failed -> "Another app is using the microphone"
                pitch == null -> "Play a string"
                inTune -> "In tune"
                abs(cents) > DIAL_CENTS -> if (cents < 0) "Tune up a lot" else "Tune down a lot"
                cents < 0 -> "${abs(cents).roundToInt()} cents flat: tune up"
                else -> "${cents.roundToInt()} cents sharp: tune down"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun TuningPicker(settings: Settings, tuning: Tuning, a4: Double) {
    val custom by settings.customTunings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    // The tuning being made or changed: (tuning, is it new).
    var editing by remember { mutableStateOf<Pair<Tuning, Boolean>?>(null) }

    @Composable
    fun item(t: Tuning, trailing: (@Composable () -> Unit)? = null) {
        DropdownMenuItem(
            text = {
                Column {
                    Text(t.label)
                    if (t.notes.isNotEmpty()) {
                        Text(t.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            leadingIcon = { RadioButton(selected = t.id == tuning.id, onClick = null) },
            trailingIcon = trailing,
            onClick = {
                settings.setTuning(t)
                open = false
            },
        )
    }

    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(if (tuning.strings.isEmpty()) tuning.label else "${tuning.label} · ${tuning.notes}") },
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Tuning.PRESETS.forEach { item(it) }
            HorizontalDivider()
            if (custom.isNotEmpty()) {
                Text(
                    "Your tunings",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                custom.forEach { t ->
                    item(t) {
                        IconButton(onClick = {
                            open = false
                            editing = t to false
                        }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit ${t.label}") }
                    }
                }
            }
            DropdownMenuItem(
                text = { Text("New tuning…") },
                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                onClick = {
                    open = false
                    // Start from the strings of the tuning in use.
                    editing = tuning to true
                },
            )
        }
    }

    editing?.let { (t, isNew) ->
        TuningEditor(
            initial = t,
            isNew = isNew,
            a4 = a4,
            onSave = {
                settings.saveCustomTuning(it)
                editing = null
            },
            onDelete = if (isNew) null else {
                {
                    settings.deleteCustomTuning(t)
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }
}

/** How far either way the dial reaches, in cents. */
private const val DIAL_CENTS = 100f

/**
 * A big half-dial from -100 to +100 cents: a thick track with the in-tune zone lit at the
 * top, a shaded wedge over that zone, numbers every 20 cents, and a long needle on a
 * round pivot that turns green when the string is in tune.
 */
@Composable
private fun Gauge(cents: Float, active: Boolean, inTune: Boolean) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val tick = MaterialTheme.colorScheme.outline
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val zone = if (inTune) InTune else MaterialTheme.colorScheme.primary
    val needleColor = when {
        inTune -> InTune
        active -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.outline
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = label)
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 10.dp.toPx()
        // Room below the pivot for its stem, and at the sides for the arc's thickness.
        val r = minOf(size.width / 2 - stroke, size.height - 14.dp.toPx())
        val center = Offset(size.width / 2, size.height - 14.dp.toPx())
        fun angle(c: Float) = PI * (0.5 - c / (2 * DIAL_CENTS)) // -100 far left, 0 up, +100 far right
        fun at(c: Float, radius: Float): Offset {
            val a = angle(c)
            return Offset(center.x + (radius * cos(a)).toFloat(), center.y - (radius * sin(a)).toFloat())
        }
        fun sweep(c: Float) = c / DIAL_CENTS * 90f
        val arcTopLeft = Offset(center.x - r, center.y - r)
        val arcSize = Size(2 * r, 2 * r)
        val zoneCents = ZONE_CENTS.toFloat()

        // The wedge over the in-tune zone, from the pivot to the track.
        drawArc(
            zone.copy(alpha = 0.16f),
            startAngle = 270f - sweep(zoneCents), sweepAngle = 2 * sweep(zoneCents), useCenter = true,
            topLeft = arcTopLeft, size = arcSize,
        )
        // The track, then the in-tune zone lit on it.
        drawArc(
            track, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = arcTopLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            zone, startAngle = 270f - sweep(zoneCents), sweepAngle = 2 * sweep(zoneCents), useCenter = false,
            topLeft = arcTopLeft, size = arcSize, style = Stroke(width = stroke),
        )
        // Ticks every 10 cents inside the track, longer and numbered every 20.
        for (c in -100..100 step 10) {
            val major = c % 20 == 0
            val inner = r - stroke / 2 - if (major) 14.dp.toPx() else 9.dp.toPx()
            drawLine(tick, at(c.toFloat(), r - stroke / 2 - 3.dp.toPx()), at(c.toFloat(), inner), strokeWidth = 1.5.dp.toPx())
            if (major && c != 0) {
                val text = measurer.measure(if (c > 0) "+$c" else "$c", labelStyle)
                val p = at(c.toFloat(), inner - 16.dp.toPx())
                drawText(text, topLeft = Offset(p.x - text.size.width / 2f, p.y - text.size.height / 2f))
            }
        }
        // The needle: tapering from the pivot almost to the track.
        val tip = at(cents, r - stroke - 6.dp.toPx())
        val a = angle(cents)
        val half = 3.dp.toPx()
        val side = Offset((half * sin(a)).toFloat(), (half * cos(a)).toFloat())
        val needle = Path().apply {
            moveTo(center.x + side.x, center.y + side.y)
            lineTo(tip.x, tip.y)
            lineTo(center.x - side.x, center.y - side.y)
            close()
        }
        drawPath(needle, needleColor)
        drawRect(needleColor, Offset(center.x - 5.dp.toPx(), center.y), Size(10.dp.toPx(), 12.dp.toPx()))
        drawCircle(needleColor, radius = 11.dp.toPx(), center = center)
    }
}
