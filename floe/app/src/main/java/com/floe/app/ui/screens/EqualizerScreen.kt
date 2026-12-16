package com.floe.app.ui.screens

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.floe.app.player.Eq
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.FloeSwitch
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.Pill

/**
 * The equalizer: on or off, the phone's presets, and a slider for each of its bands. Changes
 * are heard straight away and kept.
 */
@Composable
fun EqualizerScreen() {
    val app = LocalFloe.current
    val settings = app.settings
    val context = LocalContext.current
    val on by settings.eqOn.collectAsState()
    val levels by settings.eqLevels.collectAsState()
    val preset by settings.eqPreset.collectAsState()
    val info by Eq.info.collectAsState()
    val failed by Eq.failed.collectAsState()
    // The phone's own equalizer, where it has one, as a way round phones that ignore Floe's.
    val system = remember {
        Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, Eq.sessionId)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            .takeIf { it.resolveActivity(context.packageManager) != null }
    }
    Column(Modifier.fillMaxSize()) {
        BackBar("Equalizer")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp + LocalBottomInset.current)) {
            ListItem(
                headlineContent = { Text("Equalizer", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(if (on) "On" else "Off") },
                trailingContent = { FloeSwitch(checked = on, onCheckedChange = { settings.setEqOn(it); Eq.apply(settings) }) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { settings.setEqOn(!on); Eq.apply(settings) },
            )
            val i = info
            if (i == null) {
                Empty(
                    if (failed) "This phone won't let Floe change the sound" else "Starting the player",
                    if (failed) "Some phones keep their equalizer to themselves." + if (system != null) " Try the phone's own, below." else ""
                    else "The equalizer appears once the player is ready. Play something if it doesn't.",
                )
            } else {
                Column(Modifier.alpha(if (on) 1f else 0.5f)) {
                    if (i.presets.isNotEmpty()) Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("Your own", selected = preset < 0) { }
                        i.presets.forEachIndexed { n, name ->
                            Pill(name, selected = preset == n) {
                                if (!on) settings.setEqOn(true)
                                Eq.usePreset(n, settings)
                            }
                        }
                    }
                    i.bands.forEachIndexed { b, hz ->
                        val level = (levels.getOrNull(b) ?: 0).coerceIn(i.min, i.max)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(hertz(hz), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { v ->
                                    if (!on) settings.setEqOn(true)
                                    // To the nearest half decibel.
                                    Eq.setBand(b, (v / 50f).toInt() * 50, settings)
                                },
                                valueRange = i.min.toFloat()..i.max.toFloat(),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                decibels(level),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(56.dp).padding(start = 8.dp),
                            )
                        }
                    }
                    TextButton(
                        onClick = { Eq.setFlat(settings) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text("Reset to flat") }
                }
            }
            if (system != null) TextButton(
                onClick = { runCatching { context.startActivity(system) } },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text("Open the phone's own equalizer") }
            Text(
                "Bands and presets are the phone's own, so they differ between phones. Some Bluetooth headphones and speakers apply their own sound after Floe's.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

private fun hertz(hz: Int): String = if (hz >= 1000) "${"%.1f".format(hz / 1000f).removeSuffix(".0")} kHz" else "$hz Hz"

private fun decibels(millibels: Int): String {
    val db = millibels / 100f
    return (if (db > 0) "+" else "") + "%.1f".format(db).removeSuffix(".0") + " dB"
}
