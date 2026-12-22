package com.floe.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.EpisodeChapter
import com.floe.app.api.Chapters
import com.floe.app.api.Podcasts

/** The chapters of the podcast episode [songId] in the player; empty for one without, and for anything else. */
@Composable
fun rememberChapters(songId: String?): List<EpisodeChapter> {
    val app = LocalFloe.current
    val list by produceState<List<EpisodeChapter>>(emptyList(), songId) {
        value = emptyList()
        if (songId == null || !Podcasts.isEpisode(songId)) return@produceState
        val feed = app.podcasts.cached(Podcasts.showOf(songId)) ?: return@produceState
        val audio = Podcasts.streamUrl(songId)
        value = feed.episodes.firstOrNull { it.audio == audio }?.let { Chapters.of(it) }.orEmpty()
    }
    return list
}

/** The player's Chapters button and its sheet; nothing for an episode without any. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersButton(songId: String?, modifier: Modifier = Modifier) {
    val chapters = rememberChapters(songId)
    if (chapters.isEmpty()) return
    val app = LocalFloe.current
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) { Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = "Chapters") }
    if (open) ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        SheetUnderNavBar()
        val at = rememberProgress(app.player).positionMs
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text("Chapters", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            ChapterList(chapters, now = chapters.indexOfLast { it.startMs <= at }) { app.player.seekTo(it.startMs); open = false }
        }
    }
}

/** [chapters], each with when it starts; the one at [now] in the accent colour. */
@Composable
fun ChapterList(chapters: List<EpisodeChapter>, now: Int = -1, onPick: (EpisodeChapter) -> Unit) {
    Column {
        chapters.forEachIndexed { i, c ->
            val colour = if (i == now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            Row(
                Modifier.fillMaxWidth().clickable { onPick(c) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    clock(c.startMs), style = MaterialTheme.typography.bodyMedium,
                    color = if (i == now) colour else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(68.dp),
                )
                Text(c.title, style = MaterialTheme.typography.bodyLarge, color = colour, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
