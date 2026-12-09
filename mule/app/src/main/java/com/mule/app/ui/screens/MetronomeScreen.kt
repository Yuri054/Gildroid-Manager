@file:OptIn(ExperimentalMaterial3Api::class)

package com.mule.app.ui.screens

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.audio.Metronome
import com.mule.app.audio.TapTempo
import com.mule.app.data.Settings
import com.mule.app.ui.components.AppTitle
import com.mule.app.ui.theme.TitleFont
import kotlin.math.roundToInt

@Composable
fun MetronomeScreen(metronome: Metronome, settings: Settings, onOpenSettings: () -> Unit, modifier: Modifier) {
    val bpm by settings.bpm.collectAsStateWithLifecycle()
    val beats by settings.beatsPerBar.collectAsStateWithLifecycle()
    val playing by metronome.playing.collectAsStateWithLifecycle()
    var beat by remember { mutableIntStateOf(-1) }
    val taps = remember { TapTempo() }

    fun setBpm(v: Int) {
        settings.setBpm(v)
        metronome.bpm = settings.bpm.value
    }
    fun setBeats(v: Int) {
        settings.setBeatsPerBar(v)
        metronome.beatsPerBar = settings.beatsPerBar.value
    }

    // Light the beat that's sounding, by where the speaker has got to in the click stream.
    LaunchedEffect(playing) {
        beat = -1
        while (playing) {
            withFrameNanos { }
            beat = metronome.beatNow()
        }
    }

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
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(beats) { i ->
                    val lit = playing && beat == i
                    val color by animateColorAsState(
                        when {
                            lit && i == 0 -> MaterialTheme.colorScheme.tertiary
                            lit -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        animationSpec = tween(if (lit) 0 else 180),
                        label = "beat",
                    )
                    Box(
                        Modifier
                            .size(if (beats > 8) 18.dp else if (i == 0) 28.dp else 22.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("$bpm", fontSize = 96.sp, fontFamily = TitleFont, fontWeight = FontWeight.Bold)
            Text(
                "bpm · ${Metronome.tempoName(bpm)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = { setBpm(bpm - 1) }) { Icon(Icons.Outlined.Remove, contentDescription = "Slower") }
                Slider(
                    value = bpm.toFloat(),
                    onValueChange = { setBpm(it.roundToInt()) },
                    valueRange = Metronome.MIN_BPM.toFloat()..Metronome.MAX_BPM.toFloat(),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                FilledTonalIconButton(onClick = { setBpm(bpm + 1) }) { Icon(Icons.Outlined.Add, contentDescription = "Faster") }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Beats per bar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(end = 12.dp))
                IconButton(onClick = { setBeats(beats - 1) }, enabled = beats > 1) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Fewer beats")
                }
                Text("$beats", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { setBeats(beats + 1) }, enabled = beats < 12) {
                    Icon(Icons.Outlined.Add, contentDescription = "More beats")
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { taps.tap(SystemClock.elapsedRealtime())?.let(::setBpm) }, modifier = Modifier.height(56.dp)) {
                    Icon(Icons.Outlined.TouchApp, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Tap")
                }
                Button(onClick = metronome::toggle, modifier = Modifier.height(56.dp)) {
                    Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (playing) "Stop" else "Start")
                }
            }
            Text(
                "Tap along to set the tempo from a song.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}
