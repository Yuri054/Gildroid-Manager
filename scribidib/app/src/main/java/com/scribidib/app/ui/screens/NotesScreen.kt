@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.scribidib.app.ui.screens

import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Note
import com.scribidib.app.ui.components.AppTitle
import com.scribidib.app.ui.components.SectionHeader
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.delay

/** Your notes, pinned first, in two columns like cards on a board, with search. */
@Composable
fun NotesScreen(
    journal: Journal,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notes by journal.notes.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val all = notes
    val shown = remember(all, query) { all.orEmpty().filter { it.matches(query) } }
    val pinned = shown.filter { it.pinned }
    val others = shown.filterNot { it.pinned }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("New note") },
            )
        },
    ) { padding ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalItemSpacing = 8.dp,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "search", span = StaggeredGridItemSpan.FullLine) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search your notes") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            when {
                all == null -> item(key = "loading", span = StaggeredGridItemSpan.FullLine) {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                all.isEmpty() -> item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                    EmptyMessage("No notes yet", "Lists, ideas, anything that isn't a day's entry. Tap New note to start one.")
                }
                shown.isEmpty() -> item(key = "nomatch", span = StaggeredGridItemSpan.FullLine) {
                    EmptyMessage("No matches", "No note matches “${query.trim()}”.")
                }
                else -> {
                    if (pinned.isNotEmpty()) {
                        item(key = "pinned", span = StaggeredGridItemSpan.FullLine) { SectionHeader("Pinned") }
                        items(pinned, key = { it.id }) { NoteCard(it, onClick = { onOpen(it.id) }) }
                        if (others.isNotEmpty()) {
                            item(key = "others", span = StaggeredGridItemSpan.FullLine) { SectionHeader("Others") }
                        }
                    }
                    items(others, key = { it.id }) { NoteCard(it, onClick = { onOpen(it.id) }) }
                }
            }
        }
    }
}

@Composable
private fun NoteCard(note: Note, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (note.title.isNotBlank()) {
                Text(
                    note.title.trim(),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = WritingFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (note.body.isNotBlank()) {
                Text(
                    note.body.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = WritingFont,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                edited(note.updatedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A note, open to read and write. It saves as you type (and when you leave); a note
 * left empty is thrown away. [id] is a new note's id when there's no note with it yet.
 */
@Composable
fun NoteEditor(journal: Journal, id: Long, onBack: () -> Unit) {
    val notes by journal.notes.collectAsStateWithLifecycle()
    val loaded = notes ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val start = remember(id) { loaded.firstOrNull { it.id == id } ?: Note(id) }
    var title by rememberSaveable(id) { mutableStateOf(start.title) }
    var body by rememberSaveable(id) { mutableStateOf(start.body) }
    var pinned by rememberSaveable(id) { mutableStateOf(start.pinned) }
    var updatedAt by rememberSaveable(id) { mutableStateOf(start.updatedAt) }
    var deleting by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    // A new note opens ready to type its title.
    LaunchedEffect(id) { if (start.isEmpty) runCatching { titleFocus.requestFocus() } }

    fun current() = start.copy(title = title, body = body, pinned = pinned, updatedAt = updatedAt)
    // What's in the database, to tell whether there's anything new to save.
    val saved = remember(id) { arrayOf(start) }
    fun sameAsSaved(n: Note) = saved[0].let { it.title == n.title && it.body == n.body && it.pinned == n.pinned }
    fun save() {
        if (sameAsSaved(current())) return
        updatedAt = System.currentTimeMillis()
        val n = current()
        saved[0] = n
        journal.saveNote(n)
    }
    // Saves a moment after typing stops, and once more on the way out.
    LaunchedEffect(title, body, pinned) {
        delay(400)
        save()
    }
    val latest by rememberUpdatedState(current())
    val wasDeleted by rememberUpdatedState(deleted)
    DisposableEffect(id) {
        onDispose {
            val n = latest
            when {
                wasDeleted -> Unit
                n.isEmpty -> journal.deleteNote(n.id)
                !sameAsSaved(n) -> journal.saveNote(n.copy(updatedAt = System.currentTimeMillis()))
            }
        }
    }
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { pinned = !pinned }) {
                        Icon(
                            if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (pinned) "Unpin" else "Pin",
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                enabled = !current().isEmpty,
                                onClick = {
                                    menu = false
                                    val text = listOf(title.trim(), body.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                                                null,
                                            ),
                                        )
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                onClick = { menu = false; deleting = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
        ) {
            val plain = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            )
            TextField(
                value = title,
                onValueChange = { title = it.replace('\n', ' ') },
                placeholder = { Text("Title", fontFamily = WritingFont) },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = WritingFont, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
                colors = plain,
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
            )
            TextField(
                value = body,
                onValueChange = { body = it },
                placeholder = { Text("Note", fontFamily = WritingFont) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = WritingFont),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = plain,
                modifier = Modifier.fillMaxWidth().focusRequester(bodyFocus),
            )
            if (!start.isEmpty || !current().isEmpty) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                    Text(edited(updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete this note?") },
            text = { Text("It can't be brought back, unless it's in a backup.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    deleted = true
                    journal.deleteNote(id)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

/** "Edited 5 minutes ago", "Edited Dec 3" and so on. */
private fun edited(at: Long): String =
    "Edited " + DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
