@file:OptIn(ExperimentalMaterial3Api::class)

package com.gildroid.manager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gildroid.manager.data.AppEntry
import com.gildroid.manager.data.AppRepository
import com.gildroid.manager.data.Task
import com.gildroid.manager.ui.components.ActionButton
import com.gildroid.manager.ui.components.AppIcon
import com.gildroid.manager.ui.components.SectionHeader
import com.gildroid.manager.ui.components.statusLine

/** Callbacks shared by the list and the detail screen. */
class AppActions(
    val open: (String) -> Unit,
    val install: (String) -> Unit,
    val updateAll: () -> Unit,
    val launch: (AppEntry) -> Unit,
    val cancel: (String) -> Unit,
    val confirm: (String) -> Unit,
    val dismissFailure: (String) -> Unit,
    val uninstall: (AppEntry) -> Unit,
    /** Opens an app's version history, by app id. */
    val history: (String) -> Unit = {},
)

private class Sections(val updates: List<AppEntry>, val installed: List<AppEntry>, val available: List<AppEntry>)

@Composable
fun AppsScreen(
    repository: AppRepository,
    actions: AppActions,
    onOpenSettings: () -> Unit,
) {
    val entries by repository.entries.collectAsStateWithLifecycle()
    val loaded by repository.loaded.collectAsStateWithLifecycle()
    val refreshing by repository.refreshing.collectAsStateWithLifecycle()
    val problem by repository.problem.collectAsStateWithLifecycle()
    val sections = remember(entries) {
        Sections(
            updates = entries.filter { it.hasUpdate },
            installed = entries.filter { it.installed != null && !it.hasUpdate },
            available = entries.filter { it.installed == null },
        )
    }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            // Same title style as Buchmory and Word Nerd.
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "Gildroid",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { repository.refresh(force = true) },
            modifier = Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(),
        ) {
            if (!loaded) return@PullToRefreshBox
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp),
            ) {
                problem?.let { message ->
                    item(key = "problem", contentType = "problem") {
                        ProblemCard(message, onRetry = { repository.refresh(force = true) }, Modifier.animateItem())
                    }
                }
                if (sections.updates.isNotEmpty()) {
                    item(key = "h-updates", contentType = "header") {
                        Row(
                            Modifier.fillMaxWidth().animateItem(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SectionHeader(
                                if (sections.updates.size == 1) "Update available" else "${sections.updates.size} updates available",
                                Modifier.weight(1f),
                            )
                            if (sections.updates.any { !it.busy }) {
                                TextButton(onClick = actions.updateAll, modifier = Modifier.padding(end = 8.dp, top = 8.dp)) {
                                    Text("Update all")
                                }
                            }
                        }
                    }
                    appItems(sections.updates, actions)
                }
                if (sections.installed.isNotEmpty()) {
                    item(key = "h-installed", contentType = "header") {
                        SectionHeader("Installed", Modifier.animateItem())
                    }
                    appItems(sections.installed, actions)
                }
                if (sections.available.isNotEmpty()) {
                    item(key = "h-available", contentType = "header") {
                        SectionHeader("Available", Modifier.animateItem())
                    }
                    appItems(sections.available, actions)
                }
            }
        }
    }
}

private fun LazyListScope.appItems(list: List<AppEntry>, actions: AppActions) {
    items(list, key = { it.app.id }, contentType = { "app" }) { entry ->
        AppCard(entry, actions, Modifier.animateItem())
    }
}

@Composable
private fun AppCard(entry: AppEntry, actions: AppActions, modifier: Modifier = Modifier) {
    Card(
        onClick = { actions.open(entry.app.id) },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(entry, 52.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.app.summary.isNotEmpty()) {
                    Text(
                        entry.app.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    entry.statusLine(),
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        entry.task is Task.Failed -> MaterialTheme.colorScheme.error
                        entry.hasUpdate || entry.busy -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            ActionButton(
                entry,
                onInstall = { actions.install(entry.app.id) },
                onOpen = { actions.launch(entry) },
                onCancel = { actions.cancel(entry.app.id) },
                onConfirm = { actions.confirm(entry.app.id) },
            )
        }
    }
}

@Composable
private fun ProblemCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 20.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}
