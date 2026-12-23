package com.floe.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.data.KeptBy
import com.floe.app.data.KeptGroup
import com.floe.app.data.SpacePart
import com.floe.app.data.SpaceUse
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What Floe's space goes on: downloads, each part of the cache and Floe's own files, then the
 * music itself, by song, album or artist, the biggest first.
 */
@Composable
fun StorageDetailsScreen() {
    val app = LocalFloe.current
    val scheme = MaterialTheme.colorScheme
    var use by remember { mutableStateOf<SpaceUse?>(null) }
    var downloaded by rememberSaveable { mutableStateOf(false) }
    var groupBy by rememberSaveable { mutableStateOf(KeptBy.SONG) }
    LaunchedEffect(Unit) { use = withContext(Dispatchers.IO) { runCatching { SpaceUse.measure(app) }.getOrNull() } }

    Column(Modifier.fillMaxSize()) {
        BackBar("What's taking up space", centred = true, container = scheme.surfaceContainerHigh)
        val u = use
        if (u == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val groups = remember(u, downloaded, groupBy) { SpaceUse.grouped(if (downloaded) u.downloaded else u.played, groupBy) }
        val most = (u.downloads + u.cache + u.other).maxOfOrNull { it.bytes } ?: 0L
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp + LocalBottomInset.current)) {
            item(key = "downloads") { Parts("Floe downloads", u.downloads, most, scheme.primary) }
            item(key = "cache") { Parts("Floe cache", u.cache, most, scheme.onSurface.copy(alpha = 0.75f)) }
            item(key = "other") { Parts("Floe itself", u.other, most, scheme.onSurfaceVariant) }
            item(key = "music") {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                    Text("Music on this phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !downloaded, onClick = { downloaded = false }, label = { Text("Cached") }, shape = CircleShape)
                        FilterChip(selected = downloaded, onClick = { downloaded = true }, label = { Text("Downloaded") }, shape = CircleShape)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeptBy.entries.forEach { k ->
                            FilterChip(selected = groupBy == k, onClick = { groupBy = k }, label = { Text(k.label) }, shape = CircleShape)
                        }
                    }
                }
            }
            if (groups.isEmpty()) item(key = "none") {
                Text(
                    if (downloaded) "Nothing is downloaded" else "No songs are cached yet",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            items(groups, key = { "$downloaded-$groupBy-${it.key}" }, contentType = { "kept" }) { Kept(it) }
        }
    }
}

/** One of the page's groups: its total, then a line for each part with a bar of its share of the biggest. */
@Composable
private fun Parts(title: String, parts: List<SpacePart>, most: Long, colour: Color) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(bytesLabel(parts.sumOf { it.bytes }), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        parts.forEach { p ->
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(bytesLabel(p.bytes), style = MaterialTheme.typography.bodyMedium, color = grey)
            }
            Text(p.about, style = MaterialTheme.typography.bodyMedium, color = grey)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                if (most > 0 && p.bytes > 0) {
                    Box(Modifier.fillMaxWidth((p.bytes.toFloat() / most).coerceIn(0.01f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(colour))
                }
            }
        }
    }
}

@Composable
private fun Kept(g: KeptGroup) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(g.cover, 48.dp, shape = RoundedCornerShape(4.dp), fallback = g.title)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(g.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Text(bytesLabel(g.bytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
