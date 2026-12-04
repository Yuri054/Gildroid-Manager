@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.scribidib.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribidib.app.data.EntrySummary
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Photos
import com.scribidib.app.ui.components.PhotoImage
import androidx.compose.ui.draw.clip
import com.scribidib.app.ui.components.AppTitle
import com.scribidib.app.ui.components.icon
import com.scribidib.app.ui.components.title
import com.scribidib.app.ui.components.weekday
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/** Every entry, newest first, grouped by month, with full-text search. */
@Composable
fun JournalScreen(
    journal: Journal,
    onOpen: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summaries by journal.summaries.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var matches by remember { mutableStateOf<Set<LocalDate>?>(null) }
    LaunchedEffect(query, summaries) {
        if (query.isBlank()) {
            matches = null
            return@LaunchedEffect
        }
        delay(200) // wait for a pause in typing
        matches = journal.search(query)
    }
    val all = summaries
    val shown = remember(all, matches) {
        val m = matches
        if (m == null) all.orEmpty() else all.orEmpty().filter { it.day in m }
    }
    val groups = remember(shown) { shown.groupBy { YearMonth.from(it.day) } }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "search", contentType = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search your journal") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            when {
                all == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                all.isEmpty() -> item(key = "empty") {
                    EmptyMessage("Nothing here yet", "Your entries will appear here once you start writing.")
                }
                shown.isEmpty() && matches != null -> item(key = "nomatch") {
                    EmptyMessage("No matches", "Nothing you've written matches “${query.trim()}”.")
                }
                else -> groups.forEach { (month, entries) ->
                    stickyHeader(key = "m$month", contentType = "header") {
                        Text(
                            month.title(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                    items(entries, key = { it.day.toEpochDay() }, contentType = { "entry" }) { summary ->
                        EntryCard(summary, journal.photos, onClick = { onOpen(summary.day) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryCard(summary: EntrySummary, photos: Photos, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Row(Modifier.padding(16.dp)) {
            Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    summary.day.weekday(TextStyle.SHORT),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    summary.day.dayOfMonth.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = WritingFont,
                    color = MaterialTheme.colorScheme.primary,
                )
                summary.mood?.let {
                    Icon(
                        it.icon,
                        contentDescription = it.label,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 4.dp).size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                summary.prompt?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (summary.preview.isNotBlank()) {
                    Text(
                        summary.preview,
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = WritingFont,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (summary.tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.tags.forEach {
                            Text("#$it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
            summary.photos.firstOrNull()?.let { first ->
                Box(Modifier.padding(start = 12.dp)) {
                    PhotoImage(
                        photos,
                        first,
                        maxSize = 240,
                        contentDescription = null,
                        modifier = Modifier.size(width = 64.dp, height = 84.dp).clip(RoundedCornerShape(12.dp)),
                    )
                    if (summary.photos.size > 1) {
                        Text(
                            "+${summary.photos.size - 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyMessage(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontFamily = WritingFont, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
