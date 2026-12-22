package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.floe.app.api.Station
import com.floe.app.api.Stations
import com.floe.app.api.SubsonicException
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LibraryRow
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.rememberLoader
import kotlinx.coroutines.launch

/** The internet radio stations on your server: tap one to play it, add one, or take one away. */
@Composable
fun StationsScreen() {
    val app = LocalFloe.current
    val state by app.player.state.collectAsState()
    val loader = rememberLoader { Stations.all(app.api ?: error("Not signed in.")) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Station?>(null) }

    /** Runs [change] on the server, says if it's refused, then reads the list again. */
    fun change(what: String, change: suspend () -> Unit) {
        app.scope.launch {
            runCatching { change() }
                .onFailure { e -> app.say(if (e is SubsonicException && e.code == 50) "Your server only lets its admins $what stations" else e.message ?: "Couldn't $what the station") }
            loader.reload()
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Radio stations", centred = true) {
            IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, contentDescription = "Add a station") }
        }
        Loaded(loader) { stations ->
            if (stations.isEmpty()) {
                Empty("No stations yet", "Tap + to add an internet radio station by its stream's address. It's kept on your server, so all your devices have it.")
                return@Loaded
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                items(stations, key = { it.id }) { s ->
                    val on = Stations.isStation(state.current?.id) && state.current?.title == s.name
                    LibraryRow(
                        s.name,
                        if (on && state.current?.artist?.isNotBlank() == true) state.current!!.artist else "Internet radio",
                        onClick = { if (on) app.player.toggle() else app.scope.launch { Stations.play(app, s, stations) } },
                        onLongClick = { removing = s },
                        current = on,
                    ) {
                        Box(
                            Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                item {
                    Text(
                        "Hold a station to remove it.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }

    if (adding) AddStation(onDismiss = { adding = false }) { name, stream ->
        adding = false
        change("add") { Stations.add(app.api ?: error("Not signed in."), name, stream, "") }
    }
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            title = { Text("Remove ${s.name}?") },
            text = { Text("It goes from your server, so from all your devices.") },
            confirmButton = {
                TextButton(onClick = { removing = null; change("remove") { Stations.remove(app.api ?: error("Not signed in."), s.id) } }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddStation(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var stream by remember { mutableStateOf("") }
    val address = stream.trim().let { if (it.isEmpty() || "://" in it) it else "https://$it" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a station") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    stream, { stream = it }, label = { Text("Stream address") }, singleLine = true,
                    supportingText = { Text("The stream itself, or its .m3u, .pls or .m3u8 file") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && address.startsWith("http"), onClick = { onAdd(name.trim(), address) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
