@file:OptIn(ExperimentalMaterial3Api::class)

package com.gildroid.manager.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gildroid.manager.data.AppEntry
import com.gildroid.manager.data.Release
import com.gildroid.manager.data.Releases
import com.gildroid.manager.ui.components.Launch
import com.gildroid.manager.ui.components.MarkdownText
import com.gildroid.manager.ui.components.formatDate
import com.gildroid.manager.ui.components.formatSize

/**
 * An app's version history: every release, newest first, each with what changed in it. The
 * versions an update would bring are marked New and open by default; the one on the phone is
 * marked Installed.
 */
@Composable
fun VersionHistoryScreen(entry: AppEntry?, onBack: () -> Unit) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Version history")
                        if (entry != null) {
                            Text(entry.app.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (entry == null) return@Scaffold
        val installed = entry.installed?.versionName
        if (entry.history.isEmpty()) {
            Text(
                "No releases found yet.",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(padding).padding(24.dp),
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entry.history, key = { it.version }) { release ->
                val isInstalled = installed != null && sameVersion(release.version, installed)
                val isNew = installed != null && Releases.isNewer(release.version, installed)
                VersionCard(
                    release,
                    latest = release == entry.history.first(),
                    installed = isInstalled,
                    new = isNew,
                    // Open: what an update brings, or the newest when there's nothing to update.
                    openAtFirst = isNew || (entry.newer.isEmpty() && release == entry.history.first()),
                )
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun VersionCard(release: Release, latest: Boolean, installed: Boolean, new: Boolean, openAtFirst: Boolean) {
    val context = LocalContext.current
    var open by rememberSaveable(release.version) { mutableStateOf(openAtFirst) }
    val hasNotes = release.notes.isNotBlank()
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (installed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = hasNotes) { open = !open }
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = if (open) 4.dp else 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Version ${release.version}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (latest) Badge("Latest", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                        if (installed) Badge("Installed", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)
                        else if (new && !latest) Badge("New", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    val details = listOfNotNull(
                        formatDate(release.publishedAt),
                        release.apkSize.takeIf { it > 0 }?.let { formatSize(context, it) },
                    )
                    if (details.isNotEmpty()) {
                        Text(
                            details.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (hasNotes) {
                    Icon(
                        if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (open) "Hide changes" else "Show changes",
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            if (open && hasNotes) {
                MarkdownText(release.notes, Modifier.padding(top = 10.dp, end = 8.dp))
            }
            if (open && release.pageUrl.isNotBlank()) {
                TextButton(onClick = { Launch.url(context, release.pageUrl) }, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("On GitHub")
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, container: Color, content: Color) {
    Spacer(Modifier.width(8.dp))
    Surface(shape = RoundedCornerShape(50), color = container, contentColor = content) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** 1.4 and 1.4.0 are the same version. */
private fun sameVersion(a: String, b: String): Boolean = !Releases.isNewer(a, b) && !Releases.isNewer(b, a)
