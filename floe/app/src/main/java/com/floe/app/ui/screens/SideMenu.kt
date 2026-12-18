package com.floe.app.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.AlbumList
import com.floe.app.ui.components.Avatar
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav

/**
 * What slides in from the left: you at the top (your picture and name, opening Settings), then
 * your listening stats, Floe Rewind, what you've played lately, and Settings. [close] runs before each goes.
 */
@Composable
fun SideMenu(close: () -> Unit) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val server = app.settings.server.value
    val chosen by app.settings.displayName.collectAsState()
    val rewind = rememberRewindPick()
    fun go(action: () -> Unit) { close(); action() }
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp)) {
        // You, in a lighter rounded panel with a line along its foot, as on Spotify.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable { go(nav::settings) }.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(size = 52.dp, onClick = { go(nav::settings) })
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(chosen.ifEmpty { server?.user.orEmpty() }.ifEmpty { "You" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Profile and settings", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        }
        Spacer(Modifier.height(12.dp))
        val unseen by app.newReleases.unseen.collectAsState()
        MenuItem(Icons.Outlined.Bolt, "What's New", if (unseen > 0) "$unseen new from artists you follow" else "The latest from artists you follow") { go(nav::whatsNew) }
        MenuItem(Icons.Outlined.Insights, "Listening stats", "Top artists, songs and albums") { go(nav::stats) }
        MenuItem(
            Icons.Outlined.AutoAwesome, "Floe Rewind",
            when {
                rewind == null -> "Ready once you've listened a while"
                System.currentTimeMillis() < rewind.end -> "Your ${rewind.label} so far"
                else -> "Your ${rewind.label}"
            },
            enabled = rewind != null,
        ) { rewind?.let { p -> go { nav.rewind(p.key) } } }
        MenuItem(Icons.Outlined.History, "Recently played", null) { go { nav.albums(AlbumList.RECENT.type) } }
        MenuItem(Icons.Outlined.Settings, "Settings", null) { go(nav::settings) }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, title: String, subtitle: String?, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(18.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
