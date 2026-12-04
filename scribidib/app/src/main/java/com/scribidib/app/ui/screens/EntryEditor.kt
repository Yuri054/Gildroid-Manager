@file:OptIn(ExperimentalLayoutApi::class)

package com.scribidib.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribidib.app.data.Entry
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Mood
import com.scribidib.app.data.Prompts
import com.scribidib.app.data.Settings
import com.scribidib.app.data.countWords
import com.scribidib.app.data.normalizeTags
import com.scribidib.app.ui.components.icon
import com.scribidib.app.ui.components.longDate
import com.scribidib.app.ui.components.weekday
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.delay
import java.time.LocalDate

private const val TAG_SEPARATOR = "\u001F"

/**
 * Writes the entry for [day]. Everything saves itself a moment after you stop
 * typing, and again when you leave, so there's no save button.
 */
@Composable
fun EntryEditor(
    journal: Journal,
    settings: Settings,
    day: LocalDate,
    isToday: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val showPrompts by settings.showPrompts.collectAsStateWithLifecycle()
    var loaded by rememberSaveable(day) { mutableStateOf(false) }
    var text by rememberSaveable(day) { mutableStateOf("") }
    var mood by rememberSaveable(day) { mutableStateOf<Int?>(null) }
    var tagText by rememberSaveable(day) { mutableStateOf("") }
    // "" means writing freely, without a prompt.
    var prompt by rememberSaveable(day) { mutableStateOf("") }
    var createdAt by rememberSaveable(day) { mutableLongStateOf(0L) }
    var edits by remember(day) { mutableIntStateOf(0) }
    var savedEdits by remember(day) { mutableIntStateOf(0) }
    var addingTag by rememberSaveable(day) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(day) { mutableStateOf(false) }
    val tags = remember(tagText) { tagText.split(TAG_SEPARATOR).filter { it.isNotEmpty() } }

    LaunchedEffect(day) {
        if (loaded) return@LaunchedEffect
        val entry = journal.get(day)
        if (entry != null) {
            text = entry.body
            mood = entry.mood?.value
            tagText = entry.tags.joinToString(TAG_SEPARATOR)
            prompt = entry.prompt.orEmpty()
            createdAt = entry.createdAt
        } else if (showPrompts) {
            prompt = Prompts.forDay(day).text
        }
        loaded = true
    }

    fun save() {
        if (!loaded || savedEdits == edits) return
        savedEdits = edits
        val now = System.currentTimeMillis()
        if (createdAt == 0L) createdAt = now
        journal.save(
            Entry(
                day = day,
                prompt = prompt.ifEmpty { null },
                body = text,
                mood = Mood.of(mood),
                tags = tags,
                createdAt = createdAt,
                updatedAt = now,
            ),
        )
    }
    fun changed() { edits++ }

    // Save shortly after the last change, and when leaving the screen.
    LaunchedEffect(edits) {
        if (edits == 0) return@LaunchedEffect
        delay(500)
        save()
    }
    val latestSave by rememberUpdatedState(::save)
    DisposableEffect(day) { onDispose { latestSave() } }

    if (!loaded) return
    val words = remember(text) { countWords(text) }

    Column(
        modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                if (isToday) "Today · ${day.weekday()}" else day.weekday(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(day.longDate(), style = MaterialTheme.typography.headlineSmall, fontFamily = WritingFont)
        }

        AnimatedVisibility(visible = prompt.isNotEmpty()) {
            PromptCard(
                prompt = prompt,
                theme = Prompts.all.firstOrNull { it.text == prompt }?.theme,
                onShuffle = { prompt = Prompts.shuffle(prompt).text; changed() },
                onWriteFreely = { prompt = ""; changed() },
            )
        }
        if (prompt.isEmpty()) {
            AssistChip(
                onClick = {
                    prompt = Prompts.forDay(day).text
                    changed()
                },
                label = { Text("Show a prompt") },
                leadingIcon = { Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }

        BasicTextField(
            value = text,
            onValueChange = { text = it; changed() },
            textStyle = TextStyle(
                fontFamily = WritingFont,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
            decorationBox = { inner ->
                if (text.isEmpty()) {
                    Text(
                        if (prompt.isEmpty()) "Write whatever's on your mind…" else "Start writing…",
                        style = TextStyle(fontFamily = WritingFont, fontSize = 18.sp, lineHeight = 28.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                inner()
            },
        )

        Text(
            if (words == 1) "1 word" else "$words words",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How was the day?", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mood.entries.forEach { m ->
                    FilledTonalIconToggleButton(
                        checked = mood == m.value,
                        onCheckedChange = { on -> mood = if (on) m.value else null; changed() },
                    ) {
                        Icon(m.icon, contentDescription = m.label)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tags", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = {
                            tagText = (tags - tag).joinToString(TAG_SEPARATOR)
                            changed()
                        },
                        label = { Text("#$tag") },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove $tag", modifier = Modifier.size(16.dp)) },
                    )
                }
                AssistChip(
                    onClick = { addingTag = true },
                    label = { Text("Add tag") },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
        if (text.isNotBlank() || mood != null || tags.isNotEmpty()) {
            TextButton(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete this entry")
            }
        }
        Spacer(Modifier.size(24.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text("What you wrote for ${day.longDate()} will be gone for good.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    text = ""
                    mood = null
                    tagText = ""
                    prompt = if (showPrompts) Prompts.forDay(day).text else ""
                    changed()
                    save() // an empty entry deletes the day
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    if (addingTag) {
        TagDialog(
            onDismiss = { addingTag = false },
            onAdd = { new ->
                tagText = normalizeTags(tags + new.split(',', ' ')).joinToString(TAG_SEPARATOR)
                addingTag = false
                changed()
            },
        )
    }
}

@Composable
private fun PromptCard(prompt: String, theme: String?, onShuffle: () -> Unit, onWriteFreely: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 6.dp)) {
            Text(
                listOfNotNull("Prompt", theme).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(
                prompt,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = WritingFont,
                modifier = Modifier.padding(top = 6.dp, end = 12.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onWriteFreely) { Text("Write freely") }
                TextButton(onClick = onShuffle) {
                    Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Shuffle")
                }
            }
        }
    }
}

@Composable
private fun TagDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a tag") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text("e.g. family, work, travel") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (value.isNotBlank()) onAdd(value) }),
            )
        },
        confirmButton = { TextButton(onClick = { onAdd(value) }, enabled = value.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
