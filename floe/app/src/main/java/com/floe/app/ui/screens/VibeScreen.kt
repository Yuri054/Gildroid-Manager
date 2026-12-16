package com.floe.app.ui.screens

import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.floe.app.ai.VibeMaker
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.PlayFab
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.formatLength
import com.floe.app.ui.components.plural
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val IDEAS = listOf(
    "Rainy Sunday morning",
    "Late-night drive",
    "Focus, no vocals",
    "Summer barbecue",
    "Winding down before bed",
    "Upbeat for a run",
)
private val LENGTHS = listOf(15, 30, 50)

/** Describe a vibe; Gemini picks songs from your library to match. */
@Composable
fun VibeScreen() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val key by app.settings.geminiKey.collectAsState()
    val mix by app.vibes.last.collectAsState()
    var fromListening by rememberSaveable { mutableStateOf(mix?.vibe == VibeMaker.FROM_LISTENING) }
    var vibe by rememberSaveable { mutableStateOf(mix?.vibe?.takeIf { it != VibeMaker.FROM_LISTENING }.orEmpty()) }
    var length by rememberSaveable { mutableIntStateOf(30) }
    var working by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    fun make() {
        if ((vibe.isBlank() && !fromListening) || working != null) return
        keyboard?.hide()
        problem = null
        job = scope.launch {
            try {
                app.vibes.make(vibe, length, fromListening) { working = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = e.message ?: "Couldn't make the mix."
            } finally {
                working = null
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Vibe mix")
        if (key.isBlank()) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(16.dp))
                Text("Mixes made to a vibe", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Describe a mood and Gemini picks songs from your library to match. Add your own Gemini API key in Settings to turn it on; you can get one free from Google AI Studio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = nav::settings) { Text("Open Settings") }
            }
        } else {
            VibeBody(vibe, { vibe = it }, fromListening, { fromListening = it }, length, { length = it }, working, problem, ::make, { job?.cancel() })
        }
    }
}

@Composable
private fun VibeBody(
    vibe: String,
    setVibe: (String) -> Unit,
    fromListening: Boolean,
    setFromListening: (Boolean) -> Unit,
    length: Int,
    setLength: (Int) -> Unit,
    working: String?,
    problem: String?,
    make: () -> Unit,
    stop: () -> Unit,
) {
    val app = LocalFloe.current
    val mix by app.vibes.last.collectAsState()
    val playerState by app.player.state.collectAsState()
    run {
        val m = mix
        val source = m?.let { PlaySource("Vibe mix", it.name) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
            item(key = "ask") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    FilterChip(
                        selected = fromListening,
                        onClick = { setFromListening(!fromListening) },
                        enabled = working == null,
                        label = { Text("From your listening") },
                        leadingIcon = { Icon(Icons.Rounded.Insights, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = CircleShape,
                    )
                    if (fromListening) {
                        Text(
                            "A mix to your taste, from the artists, songs and genres you play most: some favourites, and more you rarely play that fit. Add a vibe too if you like.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        vibe, setVibe,
                        label = { Text(if (fromListening) "Add a vibe (optional)" else "Describe a vibe") },
                        placeholder = { Text("Cosy autumn evening, warm and slow") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = working == null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { make() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (vibe.isBlank() && !fromListening) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IDEAS.forEach { idea -> AssistChip(onClick = { setVibe(idea) }, label = { Text(idea) }) }
                        }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LENGTHS.forEach { n ->
                            FilterChip(selected = length == n, onClick = { setLength(n) }, label = { Text("$n songs") }, shape = CircleShape)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (working != null) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(working, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (working != null) {
                            androidx.compose.material3.TextButton(onClick = stop) { Text("Stop") }
                        } else {
                            Button(onClick = make, enabled = vibe.isNotBlank() || fromListening) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Make a mix")
                            }
                        }
                    }
                    if (problem != null) {
                        Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            if (m != null && source != null) {
                item(key = "mix") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 20.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)))
                            .padding(16.dp),
                    ) {
                        Text(m.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (m.description.isNotEmpty()) {
                            Text(m.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                        }
                        Text(
                            listOf(plural(m.songs.size, "song"), formatLength(m.songs.sumOf { it.duration })).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                item(key = "actions") {
                    val playing = playerState.playing && playerState.source == source
                    val toggle = shuffleToggle()
                    val shuffleOn = playerState.shuffle
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { saveMix(app, m) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Save as a playlist")
                        }
                        IconButton(onClick = make, enabled = working == null) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Make another")
                        }
                        Spacer(Modifier.weight(1f))
                        if (toggle) {
                            // A switch, as on playlists: on, Play starts somewhere random and keeps shuffling.
                            IconButton(onClick = { app.player.setShuffle(!shuffleOn) }) {
                                com.floe.app.ui.components.FlowingShuffleIcon(
                                    on = shuffleOn,
                                    onColor = MaterialTheme.colorScheme.primary,
                                    offColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    contentDescription = if (shuffleOn) "Turn shuffle off" else "Turn shuffle on",
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        } else {
                            IconButton(onClick = { app.player.play(m.songs, shuffle = true, source = source) }) {
                                Icon(com.floe.app.ui.components.FloeIcons.Shuffle, contentDescription = "Shuffle", modifier = Modifier.size(28.dp))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        PlayFab(onClick = { if (playing) app.player.toggle() else app.player.play(m.songs, shuffle = toggle && shuffleOn, source = source) }, playing = playing)
                    }
                }
                itemsIndexed(m.songs, key = { i, s -> "v-$i-${s.id}" }) { i, song ->
                    SongRow(song, onClick = { app.player.play(m.songs, i, source = source) })
                }
            } else if (working == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Your song titles, artists, albums and genres, with what you type, are sent to Google's Gemini to choose the songs. " +
                                "From your listening also sends your most played artists, songs and genres.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** Saves the mix on the server as a playlist, named after it. */
private fun saveMix(app: com.floe.app.FloeApp, mix: com.floe.app.ai.VibeMix) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.createPlaylist(mix.name, mix.songs.map { it.id }) }
            .onSuccess { app.say("Saved the playlist ${mix.name}") }
            .onFailure { app.say(it.message ?: "Couldn't save the playlist") }
    }
}
