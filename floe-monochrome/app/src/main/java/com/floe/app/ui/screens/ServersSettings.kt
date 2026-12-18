package com.floe.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.floe.app.api.Server
import com.floe.app.api.Subsonic
import com.floe.app.api.SubsonicException
import com.floe.app.data.HOME
import com.floe.app.data.MONOCHROME_RANK
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.launch

/**
 * Your servers, in priority order: the one you signed in to and any you've added. Music on more
 * than one is shown once, from the highest; arrows move a server up or down.
 */
@Composable
fun ColumnScope.ServersSettings() {
    val app = LocalFloe.current
    val settings = app.settings
    val home by settings.server.collectAsState()
    val others by settings.otherServers.collectAsState()
    val homeName by settings.homeName.collectAsState()
    val allRanks by settings.serverRanks.collectAsState()
    val monochrome by settings.monochrome.collectAsState()
    // Monochrome has a place here while it's on.
    val ranks = allRanks.filter { it != MONOCHROME_RANK || monochrome }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }

    fun move(key: String, by: Int) {
        val list = ranks.toMutableList()
        val i = list.indexOf(key)
        val j = i + by
        if (i < 0 || j !in list.indices) return
        list[i] = list[j].also { list[j] = list[i] }
        settings.setServerRanks(list)
        app.loadInPlaylists(force = true)
    }

    Text(
        when {
            monochrome -> "Music that's on more than one server, or on Monochrome too, shows and plays once, from the highest one here. Use the arrows to choose which comes first, and tap a server to rename it."
            others.isEmpty() -> "Add another server to play its music here too, alongside your own."
            else -> "Music that's on more than one server shows once, from the highest one here. Use the arrows to choose which comes first, and tap a server to rename it."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
    ranks.forEachIndexed { i, key ->
        if (key == MONOCHROME_RANK) {
            ListItem(
                leadingContent = { RankBadge(i) },
                headlineContent = { Text("Monochrome") },
                supportingContent = {
                    Text(
                        if (i == 0) "First: its copies show and play in place of your servers'"
                        else "Its music shows and plays where the servers above don't have it",
                    )
                },
                trailingContent = {
                    Row {
                        IconButton(onClick = { move(key, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Monochrome up") }
                        IconButton(onClick = { move(key, 1) }, enabled = i < ranks.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Monochrome down") }
                    }
                },
            )
            return@forEachIndexed
        }
        val other = others.firstOrNull { it.key == key }
        val server = if (key == HOME) home else other?.server
        if (server == null) return@forEachIndexed
        val name = (if (key == HOME) homeName else other?.name)?.ifBlank { null } ?: hostOf(server.url)
        ListItem(
            // Tap to rename, the signed-in server too; the name shows on artists' pages and here.
            modifier = Modifier.clickable { renaming = key },
            leadingContent = { RankBadge(i) },
            headlineContent = { Text(name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            supportingContent = {
                Text(
                    (if (key == HOME) "Signed in · " else "") + server.user + " · " + server.url.removePrefix("https://").removePrefix("http://"),
                    maxLines = 1,
                )
            },
            trailingContent = {
                if (ranks.size > 1) Row {
                    IconButton(onClick = { move(key, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move $name up") }
                    IconButton(onClick = { move(key, 1) }, enabled = i < ranks.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move $name down") }
                    if (key != HOME) {
                        IconButton(onClick = { removing = key }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove $name") }
                    }
                }
            },
        )
        if (other != null) {
            ListItem(
                headlineContent = { Text("Show its playlists") },
                supportingContent = { Text("Off: only the playlists on your signed-in server show in Floe") },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(checked = other.playlists, onCheckedChange = { on ->
                        settings.setServerPlaylists(key, on)
                        app.loadInPlaylists(force = true)
                    })
                },
                modifier = Modifier.padding(start = 48.dp).clickable {
                    settings.setServerPlaylists(key, !other.playlists)
                    app.loadInPlaylists(force = true)
                },
            )
        }
    }
    ListItem(
        leadingContent = { Icon(Icons.Outlined.Add, contentDescription = null) },
        headlineContent = { Text("Add a server") },
        supportingContent = { Text("Navidrome or another Subsonic server") },
        modifier = Modifier.clickable { adding = true },
    )

    if (adding) AddServerDialog(onDismiss = { adding = false }) { name, server ->
        settings.addServer(name, server)
        app.loadInPlaylists(force = true)
        app.say("Added ${name.ifBlank { hostOf(server.url) }}")
        adding = false
    }
    renaming?.let { key ->
        var name by remember(key) { mutableStateOf(if (key == HOME) homeName else others.firstOrNull { it.key == key }?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Name this server") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, placeholder = { Text("Leave empty for its address") }) },
            confirmButton = { TextButton(onClick = { settings.renameServer(key, name.trim()); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    removing?.let { key ->
        val name = others.firstOrNull { it.key == key }?.let { it.name.ifBlank { hostOf(it.server.url) } }.orEmpty()
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove $name?") },
            text = { Text("Its music won't show in Floe any more. Nothing changes on the server.") },
            confirmButton = {
                TextButton(onClick = {
                    settings.removeServer(key)
                    app.loadInPlaylists(force = true)
                    removing = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

/** A source's place in the order, from 1. */
@Composable
private fun RankBadge(i: Int) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(32.dp)) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Text("${i + 1}", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A server's address, password and an optional name; checks it signs in before adding it. */
@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onAdd: (String, Server) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun add() {
        if (busy || url.isBlank() || user.isBlank()) return
        busy = true
        problem = null
        scope.launch {
            // Without a scheme, https first, then plain http, as signing in does.
            val tries = if (url.contains("://")) listOf(url) else listOf("https://${url.trim()}", "http://${url.trim()}")
            var last: Throwable? = null
            for (address in tries) {
                val result = runCatching { connect(address, user, password) }
                result.getOrNull()?.let { onAdd(name.trim(), it); busy = false; return@launch }
                last = result.exceptionOrNull()
                if (last is SubsonicException) break // it answered: a wrong password won't be right over http
            }
            problem = last?.message ?: "Couldn't sign in."
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Add a server") },
        text = {
            Column {
                OutlinedTextField(url, { url = it }, singleLine = true, label = { Text("Address") }, placeholder = { Text("music.example.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it }, singleLine = true, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, singleLine = true, label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name (optional)") }, modifier = Modifier.fillMaxWidth())
                problem?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = ::add, enabled = !busy && url.isNotBlank() && user.isNotBlank()) { Text(if (busy) "Checking…" else "Add") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

/** Signs in at [address], with a token, or the password if the server can't check tokens. */
private suspend fun connect(address: String, user: String, password: String): Server {
    var server = Server.withPassword(address, user, password)
    try {
        Subsonic(server).ping()
    } catch (e: SubsonicException) {
        if (e.code != 41) throw e
        server = Server.withHexPassword(address, user, password)
        Subsonic(server).ping()
    }
    return server
}

private fun hostOf(url: String): String = runCatching { java.net.URI(url).host }.getOrNull()?.ifBlank { null } ?: url

/** What a server is called in Settings, by its key ([HOME] for the one signed in to). */
internal fun serverName(settings: com.floe.app.data.Settings, key: String): String? {
    if (key == HOME) return settings.homeName.value.ifBlank { null } ?: settings.server.value?.let { hostOf(it.url) }
    val other = settings.otherServers.value.firstOrNull { it.key == key } ?: return null
    return other.name.ifBlank { null } ?: hostOf(other.server.url)
}

