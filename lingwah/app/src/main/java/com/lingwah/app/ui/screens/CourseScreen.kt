@file:OptIn(ExperimentalMaterial3Api::class)

package com.lingwah.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.Speaker
import com.lingwah.app.data.Card as StudyCard
import com.lingwah.app.data.CardState
import com.lingwah.app.data.CourseStats
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Note
import com.lingwah.app.data.Scheduler
import com.lingwah.app.ui.components.Pill
import com.lingwah.app.ui.components.SectionHeader
import com.lingwah.app.ui.components.genderColor
import com.lingwah.app.ui.components.genderedWord
import com.lingwah.app.ui.theme.CardFont
import kotlinx.coroutines.launch
import java.text.Normalizer
import kotlin.math.roundToInt

/** A course's progress, its options, and every word in it. */
@Composable
fun CourseScreen(lingwah: Lingwah, speaker: Speaker, code: String, onBack: () -> Unit, onStudy: () -> Unit) {
    val info = Courses.byCode(code) ?: return
    val settings = lingwah.settings
    val scope = rememberCoroutineScope()
    val allOptions by settings.options.collectAsStateWithLifecycle()
    val options = allOptions[code] ?: settings.options(code)
    val notes = remember(code) { lingwah.notes(code) }
    var cards by remember { mutableStateOf<List<StudyCard>>(emptyList()) }
    var stats by remember { mutableStateOf<CourseStats?>(null) }
    var reloads by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reloads++ }
    LaunchedEffect(reloads, options) {
        cards = lingwah.cards(code)
        stats = lingwah.stats(code)
    }
    val byNote = remember(cards) { cards.groupBy { it.noteKey } }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(query, notes) {
        val q = fold(query.trim())
        if (q.isEmpty()) notes else notes.filter { fold(it.word).contains(q) || fold(it.meaning).contains(q) }
    }
    var openNote by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(info.name, fontFamily = CardFont, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Start over…") }, onClick = { menu = false; confirmReset = true })
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "stats") {
                stats?.let { s ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Stat("${s.learned}", "of ${s.total} words started", Modifier.weight(1f), highlight = true)
                            Stat("${s.mature}", "well known (21+ days)", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Stat("${s.reviewsToday}", "answers today", Modifier.weight(1f))
                            Stat(s.retention?.let { "${(it * 100).roundToInt()}%" } ?: "–", "remembered, last 30 days", Modifier.weight(1f))
                        }
                        Button(onClick = onStudy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Study ${info.name}")
                        }
                    }
                }
            }
            item(key = "options") {
                SectionHeader("Options")
                var newPerDay by remember(options.newPerDay) { mutableFloatStateOf(options.newPerDay.toFloat()) }
                ListItem(
                    headlineContent = { Text("New words a day") },
                    supportingContent = {
                        Column {
                            Text("${newPerDay.roundToInt()} new words, plus the reviews that are due")
                            Slider(
                                value = newPerDay,
                                onValueChange = { newPerDay = it },
                                onValueChangeFinished = { settings.setOptions(code, options.copy(newPerDay = newPerDay.roundToInt())) },
                                valueRange = 0f..50f,
                                steps = 9,
                            )
                        }
                    },
                )
                ListItem(
                    modifier = Modifier.clickable { settings.setOptions(code, options.copy(both = !options.both)) },
                    headlineContent = { Text("Practise both ways") },
                    supportingContent = { Text("Also recall each ${info.name} word from its English meaning, as a separate card") },
                    trailingContent = {
                        Switch(checked = options.both, onCheckedChange = { settings.setOptions(code, options.copy(both = it)) })
                    },
                )
            }
            item(key = "words") {
                SectionHeader("Words")
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ${info.name} or English") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(shown, key = { it.key }, contentType = { "word" }) { note ->
                WordRow(code, note, byNote[note.key].orEmpty(), onClick = { openNote = note.key })
            }
        }
    }

    openNote?.let { key ->
        val note = notes.firstOrNull { it.key == key }
        if (note != null) {
            WordDialog(
                code = code,
                note = note,
                cards = byNote[key].orEmpty(),
                onSpeak = { speaker.speak(note.word, info.locale) },
                onSuspend = { card, suspended -> scope.launch { lingwah.setSuspended(card, suspended); reloads++ } },
                onForget = { card -> scope.launch { lingwah.forget(card); reloads++ } },
                onDismiss = { openNote = null },
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Start ${info.name} over?") },
            text = { Text("Every word becomes new again and your ${info.name} history is cleared. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { lingwah.reset(code); reloads++ }
                }) { Text("Start over") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/** Lower case without accents, so "uber" finds "über" and "ete" finds "été". */
private fun fold(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace("ß", "ss")

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontFamily = CardFont, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** How a word is going, from its cards: new, learning, due in some days, or suspended. */
private fun status(cards: List<StudyCard>, now: Long): String {
    val active = cards.filter { !it.suspended }
    return when {
        cards.isNotEmpty() && active.isEmpty() -> "Suspended"
        active.isEmpty() || active.all { it.state == CardState.NEW } -> "New"
        active.any { it.isLearning } -> "Learning"
        else -> {
            val next = active.filter { it.state == CardState.REVIEW }.minOf { it.due }
            if (next <= now) "Due" else "In " + Scheduler.formatDelay(next - now)
        }
    }
}

@Composable
private fun WordRow(code: String, note: Note, cards: List<StudyCard>, onClick: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val color = genderColor(Courses.gender(code, note))
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Text(genderedWord(note.word, color), fontFamily = CardFont, style = MaterialTheme.typography.titleMedium)
        },
        supportingContent = { Text(note.meaning, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            val s = status(cards, now)
            val colors = MaterialTheme.colorScheme
            when (s) {
                "New" -> Pill(s, colors.secondaryContainer, colors.onSecondaryContainer)
                "Learning", "Due" -> Pill(s, colors.tertiaryContainer, colors.onTertiaryContainer)
                "Suspended" -> Pill(s, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                else -> Pill(s, colors.primaryContainer, colors.onPrimaryContainer)
            }
        },
    )
}

@Composable
private fun WordDialog(
    code: String,
    note: Note,
    cards: List<StudyCard>,
    onSpeak: () -> Unit,
    onSuspend: (StudyCard, Boolean) -> Unit,
    onForget: (StudyCard) -> Unit,
    onDismiss: () -> Unit,
) {
    val color = genderColor(Courses.gender(code, note))
    val now = remember { System.currentTimeMillis() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(genderedWord(note.word, color), fontFamily = CardFont, modifier = Modifier.weight(1f))
                IconButton(onClick = onSpeak) { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Say it") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(note.meaning, style = MaterialTheme.typography.titleMedium)
                val gender = Courses.gender(code, note)
                Text(
                    listOfNotNull(note.partOfSpeechLabel, gender?.label).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (note.notes.isNotBlank()) Text(note.notes, style = MaterialTheme.typography.bodyMedium)
                for (card in cards.sortedBy { it.reverse }) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(
                        if (card.reverse) "English → word" else "Word → English",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        when {
                            card.suspended -> "Suspended"
                            card.state == CardState.NEW -> "Not studied yet"
                            card.isLearning -> "Learning"
                            else -> "Next review " + (if (card.due <= now) "now" else "in " + Scheduler.formatDelay(card.due - now)) +
                                " · every ${card.interval} days"
                        } + if (card.lapses > 0) " · forgotten ${card.lapses}×" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onSuspend(card, !card.suspended) }) { Text(if (card.suspended) "Unsuspend" else "Suspend") }
                        if (card.state != CardState.NEW) TextButton(onClick = { onForget(card) }) { Text("Forget") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
