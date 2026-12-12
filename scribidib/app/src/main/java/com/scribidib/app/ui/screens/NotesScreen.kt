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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.scribidib.app.data.NoteGroups
import java.time.LocalDate

/**
 * Your notes: a big "All notes" heading with how many there are, then the notes as cards in
 * two columns, grouped by when they were last edited (pinned ones first). The heading
 * gives way to a slim bar as you scroll.
 */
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
    var searching by rememberSaveable { mutableStateOf(false) }
    val all = notes
    val shown = remember(all, query) { all.orEmpty().filter { it.matches(query) } }
    val today = remember { LocalDate.now() }
    // Pinned first, then each heading in the order its newest note comes.
    val groups = remember(shown, today) {
        val pinned = shown.filter { it.pinned }
        val rest = shown.filterNot { it.pinned }.groupBy { NoteGroups.label(it.updatedAt, today) }
        (if (pinned.isEmpty()) emptyList() else listOf("Pinned" to pinned)) + rest.toList()
    }
    val grid = rememberLazyGridState()
    val density = LocalDensity.current
    val headerPx = with(density) { NotesHeaderHeight.toPx() }
    // The slim bar shows once the big heading has scrolled away.
    val collapsed by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > headerPx * 0.7f } }

    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(130.dp),
            state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(NotesHeaderHeight)
                        .graphicsLayer {
                            val moved = if (grid.firstVisibleItemIndex == 0) grid.firstVisibleItemScrollOffset.toFloat() else headerPx
                            alpha = (1f - moved / (headerPx * 0.6f)).coerceIn(0f, 1f)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "All notes",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (all != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (all.size == 1) "1 note" else "${all.size} notes",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "tools", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                }
            }
            if (searching || query.isNotEmpty()) item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search your notes") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { query = ""; searching = false }) { Icon(Icons.Filled.Close, contentDescription = "Close search") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).focusRequester(focus),
                )
            }
            when {
                all == null -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                all.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyMessage("No notes yet", "Lists, ideas, anything that isn't a day's entry. Tap the pen to start one.")
                }
                shown.isEmpty() -> item(key = "nomatch", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyMessage("No matches", "No note matches “${query.trim()}”.")
                }
                else -> groups.forEach { (label, inGroup) ->
                    item(key = "h-$label", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(inGroup, key = { it.id }) { NoteCard(it, today, onClick = { onOpen(it.id) }) }
                }
            }
        }

        // The slim bar, once the heading has gone.
        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.statusBarsPadding().height(56.dp).padding(start = 20.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("All notes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, contentDescription = "Search") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                }
            }
        }

        FloatingActionButton(
            onClick = onNew,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp).size(64.dp),
        ) {
            Icon(Icons.Outlined.EditNote, contentDescription = "New note", modifier = Modifier.size(30.dp))
        }
    }
}

private val NotesHeaderHeight = 220.dp

/** A note on the page: its words on a card, with its title and date under it. */
@Composable
private fun NoteCard(note: Note, today: LocalDate, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            onClick = onClick,
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        ) {
            Box(Modifier.fillMaxSize()) {
                // The text fades out at the foot of the card where it doesn't fit.
                Text(
                    note.body.trim().ifEmpty { note.title.trim() },
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = WritingFont,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 18.dp, top = 18.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(0.7f to Color.Black, 1f to Color.Transparent),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
                if (note.pinned) {
                    Icon(
                        Icons.Filled.PushPin, contentDescription = "Pinned",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            note.title.trim().ifEmpty { "Untitled" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (note.title.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Text(
            NoteGroups.date(note.updatedAt, today),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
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
                // The title, written straight into the bar, beside the back arrow.
                title = {
                    val style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = WritingFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it.replace('\n', ' ') },
                        textStyle = style,
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (title.isEmpty()) Text("Title", style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).semantics { contentDescription = "Title" },
                    )
                },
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
                value = body,
                onValueChange = { body = it },
                placeholder = { Text("Start writing", fontFamily = WritingFont) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = WritingFont),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = plain,
                modifier = Modifier.fillMaxWidth().heightIn(min = 480.dp).focusRequester(bodyFocus),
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
