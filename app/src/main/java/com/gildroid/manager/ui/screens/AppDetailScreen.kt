@file:OptIn(ExperimentalMaterial3Api::class)

package com.gildroid.manager.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gildroid.manager.data.AppEntry
import com.gildroid.manager.data.Task
import com.gildroid.manager.ui.components.AppIcon
import com.gildroid.manager.ui.components.Launch
import com.gildroid.manager.ui.components.MarkdownText
import com.gildroid.manager.ui.components.PrimaryAction
import com.gildroid.manager.ui.components.SectionHeader
import com.gildroid.manager.ui.components.formatDate
import com.gildroid.manager.ui.components.formatSize
import com.gildroid.manager.ui.components.primaryAction
import com.gildroid.manager.ui.components.statusLine

@Composable
fun AppDetailScreen(entry: AppEntry?, actions: AppActions, onBack: () -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (entry != null) {
                        IconButton(onClick = { Launch.url(context, entry.app.releasesUrl) }) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open on GitHub")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (entry == null) return@Scaffold
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Header(entry)
            Buttons(entry, actions)
            (entry.task as? Task.Failed)?.let { failed ->
                FailureCard(failed.message, onDismiss = { actions.dismissFailure(entry.app.id) })
            }

            if (entry.app.description.isNotEmpty()) {
                SectionHeader("About")
                Text(
                    entry.app.description,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            val release = entry.release
            val newer = entry.newer
            if (newer.size > 1) {
                // Several versions behind: everything the update brings, newest first.
                SectionHeader("What's new since ${entry.installed?.versionName}")
                newer.forEach { r ->
                    Text(
                        listOfNotNull(r.version, formatDate(r.publishedAt)).joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    if (r.notes.isNotBlank()) MarkdownText(r.notes, Modifier.padding(horizontal = 16.dp))
                }
            } else if (release != null && release.notes.isNotBlank()) {
                SectionHeader("What's new in ${release.version}")
                MarkdownText(release.notes, Modifier.padding(horizontal = 16.dp))
            }

            SectionHeader("Details")
            val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
            entry.installed?.let {
                Detail("Installed version", it.versionName.ifEmpty { "Unknown" }, itemColors)
            }
            if (release != null) {
                Detail("Latest version", release.version, itemColors)
                formatDate(release.publishedAt)?.let { Detail("Released", it, itemColors) }
                if (release.apkSize > 0) Detail("Download size", formatSize(context, release.apkSize), itemColors)
            }
            Detail("Package", entry.app.packageName, itemColors)
            Detail("Source", entry.app.repo, itemColors)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            if (entry.history.isNotEmpty()) {
                ListItem(
                    modifier = Modifier.clickable { actions.history(entry.app.id) },
                    colors = itemColors,
                    leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
                    headlineContent = { Text("Version history") },
                    supportingContent = {
                        Text(if (entry.history.size == 1) "1 version" else "${entry.history.size} versions, with what changed in each")
                    },
                )
            }
            ListItem(
                modifier = Modifier.clickable { Launch.url(context, entry.app.releasesUrl) },
                colors = itemColors,
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                headlineContent = { Text("All releases on GitHub") },
            )
            if (entry.installed != null) {
                ListItem(
                    modifier = Modifier.clickable { Launch.appDetails(context, entry.app.packageName) },
                    colors = itemColors,
                    leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                    headlineContent = { Text("App info") },
                    supportingContent = { Text("Storage, notifications and permissions") },
                )
            }
        }
    }
}

@Composable
private fun Header(entry: AppEntry) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(entry, 80.dp)
        Spacer(Modifier.width(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.app.name, style = MaterialTheme.typography.headlineSmall)
            if (entry.app.summary.isNotEmpty()) {
                Text(
                    entry.app.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                entry.statusLine(),
                style = MaterialTheme.typography.labelLarge,
                color = if (entry.task is Task.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Buttons(entry: AppEntry, actions: AppActions) {
    val id = entry.app.id
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
        when (val task = entry.task) {
            is Task.Queued, is Task.Downloading, is Task.Installing -> {
                val progress = (task as? Task.Downloading)?.progress
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { actions.cancel(id) }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
            is Task.AwaitingConfirmation -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { actions.cancel(id) }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(onClick = { actions.confirm(id) }, modifier = Modifier.weight(1f)) { Text("Confirm install") }
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (entry.installed != null && !entry.isSelf) {
                    OutlinedButton(onClick = { actions.uninstall(entry) }, modifier = Modifier.weight(1f)) { Text("Uninstall") }
                }
                when (entry.primaryAction) {
                    PrimaryAction.UPDATE -> Button(onClick = { actions.install(id) }, modifier = Modifier.weight(1f)) {
                        Text("Update")
                    }
                    PrimaryAction.INSTALL -> Button(onClick = { actions.install(id) }, modifier = Modifier.weight(1f)) {
                        Text(if (task is Task.Failed) "Try again" else "Install")
                    }
                    PrimaryAction.OPEN -> FilledTonalButton(onClick = { actions.launch(entry) }, modifier = Modifier.weight(1f)) {
                        Text("Open")
                    }
                    PrimaryAction.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun FailureCard(message: String, onDismiss: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Dismiss") }
        }
    }
}

@Composable
private fun Detail(label: String, value: String, colors: androidx.compose.material3.ListItemColors) {
    ListItem(
        colors = colors,
        headlineContent = { Text(value) },
        overlineContent = { Text(label) },
    )
}
