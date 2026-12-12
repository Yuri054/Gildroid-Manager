@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.scribidib.app.ui.screens

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribidib.app.data.Ink
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Note
import com.scribidib.app.data.NoteText
import com.scribidib.app.ui.theme.WritingFont
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** How a note is open: typing, writing by hand, or just reading. */
private enum class NoteMode { TYPE, DRAW, READ }

/** The text sizes Aa steps through, as multiples of the usual size. */
private val TEXT_SIZES = listOf(0.9f, 1f, 1.2f, 1.45f)

/**
 * A note, open to read and write. The title sits in the bar beside the back arrow, the words
 * fill the page, and a toolbar along the bottom (above the keyboard) writes by hand, makes
 * checklists, styles text, sizes it and undoes. It saves as you go (and when you leave); a note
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
    var body by rememberSaveable(id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(start.body)) }
    var ink by rememberSaveable(id) { mutableStateOf(start.ink) }
    var pinned by rememberSaveable(id) { mutableStateOf(start.pinned) }
    var updatedAt by rememberSaveable(id) { mutableStateOf(start.updatedAt) }
    var mode by rememberSaveable(id) { mutableStateOf(NoteMode.TYPE) }
    var deleting by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    var sizeStep by remember { mutableStateOf(textSizeStep(context)) }
    // A new note opens ready to type its title.
    LaunchedEffect(id) { if (start.isEmpty) runCatching { titleFocus.requestFocus() } }

    // Undo and redo: snapshots of the words (typing in a burst counts as one step), and of the
    // handwriting.
    val undo = remember(id) { mutableStateListOf<NoteStep>() }
    val redo = remember(id) { mutableStateListOf<NoteStep>() }
    var lastPush by remember { mutableStateOf(0L) }
    fun snapshot() = NoteStep(body, ink)
    fun record(burst: Boolean) {
        val now = System.currentTimeMillis()
        if (!burst || now - lastPush > 1_000 || undo.isEmpty()) {
            undo.add(snapshot())
            if (undo.size > 100) undo.removeAt(0)
        }
        lastPush = now
        redo.clear()
    }
    fun restore(s: NoteStep) {
        body = s.body
        ink = s.ink
    }
    fun setBody(new: TextFieldValue, burst: Boolean = false) {
        if (new.text != body.text) record(burst)
        body = new
    }

    fun current() = start.copy(title = title, body = body.text, ink = ink, pinned = pinned, updatedAt = updatedAt)
    // What's in the database, to tell whether there's anything new to save.
    val saved = remember(id) { arrayOf(start) }
    fun sameAsSaved(n: Note) = saved[0].let { it.title == n.title && it.body == n.body && it.ink == n.ink && it.pinned == n.pinned }
    fun save() {
        if (sameAsSaved(current())) return
        updatedAt = System.currentTimeMillis()
        val n = current()
        saved[0] = n
        journal.saveNote(n)
    }
    // Saves a moment after typing stops, and once more on the way out.
    LaunchedEffect(title, body.text, ink, pinned) {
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
    BackHandler {
        if (mode == NoteMode.DRAW) mode = NoteMode.TYPE else onBack()
    }

    fun changeMode(to: NoteMode) {
        mode = to
        if (to != NoteMode.TYPE) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    fun insertAtCursor(text: String) {
        val s = body.selection.min
        val e = body.selection.max
        val t = body.text.substring(0, s) + text + body.text.substring(e)
        setBody(TextFieldValue(t, TextRange(s + text.length)))
    }
    fun wrap(mark: String) {
        val (t, s, e) = NoteText.toggleWrap(body.text, body.selection.start, body.selection.end, mark)
        setBody(TextFieldValue(t, TextRange(s, e)))
        runCatching { bodyFocus.requestFocus() }
    }
    fun linePrefix(prefix: String) {
        val (t, c) = NoteText.toggleLinePrefix(body.text, body.selection.end, prefix)
        setBody(TextFieldValue(t, TextRange(c)))
        runCatching { bodyFocus.requestFocus() }
    }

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
                        readOnly = mode == NoteMode.READ,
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
                    // Reading mode: no keyboard and no toolbar, just the note (boxes still tick).
                    IconToggleButton(
                        checked = mode == NoteMode.READ,
                        onCheckedChange = { changeMode(if (it) NoteMode.READ else NoteMode.TYPE) },
                    ) {
                        Icon(
                            if (mode == NoteMode.READ) Icons.Outlined.EditNote else Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = if (mode == NoteMode.READ) "Edit" else "Reading mode",
                        )
                    }
                    Box {
                        IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add") }
                        DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                            DropdownMenuItem(
                                text = { Text("Checklist") },
                                leadingIcon = { Icon(Icons.Outlined.CheckBox, contentDescription = null) },
                                onClick = { adding = false; changeMode(NoteMode.TYPE); linePrefix("${NoteText.BOX} ") },
                            )
                            DropdownMenuItem(
                                text = { Text("Handwriting") },
                                leadingIcon = { Icon(Icons.Outlined.Draw, contentDescription = null) },
                                onClick = { adding = false; changeMode(NoteMode.DRAW) },
                            )
                            DropdownMenuItem(
                                text = { Text("Date and time") },
                                leadingIcon = { Icon(Icons.Outlined.Event, contentDescription = null) },
                                onClick = {
                                    adding = false
                                    changeMode(NoteMode.TYPE)
                                    insertAtCursor(LocalDateTime.now().format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)))
                                },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (pinned) "Unpin" else "Pin") },
                                leadingIcon = { Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
                                onClick = { menu = false; pinned = !pinned },
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                enabled = title.isNotBlank() || body.text.isNotBlank(),
                                onClick = {
                                    menu = false
                                    val text = listOf(title.trim(), NoteText.plain(body.text).trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
                                        )
                                    }
                                },
                            )
                            if (ink.isNotEmpty()) DropdownMenuItem(
                                text = { Text("Clear handwriting") },
                                leadingIcon = { Icon(Icons.Outlined.LayersClear, contentDescription = null) },
                                onClick = { menu = false; record(false); ink = "" },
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
        bottomBar = {
            if (mode != NoteMode.READ) {
                NoteToolbar(
                    drawing = mode == NoteMode.DRAW,
                    canUndo = undo.isNotEmpty(),
                    canRedo = redo.isNotEmpty(),
                    onPen = { changeMode(if (mode == NoteMode.DRAW) NoteMode.TYPE else NoteMode.DRAW) },
                    onChecklist = { changeMode(NoteMode.TYPE); linePrefix("${NoteText.BOX} ") },
                    onBold = { wrap("**") },
                    onItalic = { wrap("*") },
                    onStrike = { wrap("~~") },
                    onHeading = { linePrefix("# ") },
                    onSize = {
                        sizeStep = (sizeStep + 1) % TEXT_SIZES.size
                        saveTextSizeStep(context, sizeStep)
                    },
                    onUndo = {
                        undo.removeLastOrNull()?.let { redo.add(snapshot()); restore(it) }
                    },
                    onRedo = {
                        redo.removeLastOrNull()?.let { undo.add(snapshot()); restore(it) }
                    },
                )
            }
        },
    ) { padding ->
        val scroll = rememberScrollState()
        val strokes = remember(ink) { Ink.decode(ink) }
        val pageMin = maxOf(480f, Ink.bottom(strokes) + 240f).dp
        val scale = TEXT_SIZES[sizeStep]
        val textStyle = MaterialTheme.typography.bodyLarge.let {
            it.copy(
                fontFamily = WritingFont,
                fontSize = it.fontSize * scale,
                lineHeight = it.lineHeight * scale,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        val faint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        val styles = remember(faint) { NoteStyles(faint) }

        // Keeps the line being typed on above the keyboard: whenever the cursor moves, or the
        // keyboard opens, the page scrolls so the cursor (and a little around it) shows.
        val bring = remember { BringIntoViewRequester() }
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        var bodyFocused by remember { mutableStateOf(false) }
        val imeVisible = WindowInsets.isImeVisible
        LaunchedEffect(body.selection, imeVisible, bodyFocused) {
            if (!bodyFocused) return@LaunchedEffect
            delay(120) // let the page shrink for the keyboard first
            val l = layout ?: return@LaunchedEffect
            val at = body.selection.end.coerceIn(0, l.layoutInput.text.length)
            val r = l.getCursorRect(at)
            val pad = with(density) { 16.dp.toPx() }
            val margin = with(density) { 56.dp.toPx() }
            bring.bringIntoView(Rect(r.left, r.top + pad - margin, r.right + pad, r.bottom + pad + margin))
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll, enabled = mode != NoteMode.DRAW),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = pageMin)) {
                BasicTextField(
                    value = body,
                    onValueChange = { new ->
                        // A tap on a checklist box ticks it, without moving on to type.
                        val ticked = if (new.text == body.text && new.selection.collapsed && new.selection != body.selection &&
                            new.selection.start - NoteText.lineStart(new.text, new.selection.start) <= 1
                        ) NoteText.toggleBox(new.text, new.selection.start) else null
                        if (ticked != null) {
                            val ls = NoteText.lineStart(new.text, new.selection.start)
                            setBody(TextFieldValue(ticked, TextRange((ls + 2).coerceAtMost(ticked.length))))
                        } else {
                            // Enter on a checklist line starts the next with a box.
                            val enter = new.selection.collapsed && new.text.length == body.text.length + 1 &&
                                new.selection.start > 0 && new.text[new.selection.start - 1] == '\n'
                            val listed = if (enter) NoteText.continueList(new.text, new.selection.start) else null
                            if (listed != null) setBody(TextFieldValue(listed.first, TextRange(listed.second)))
                            else setBody(new, burst = true)
                        }
                    },
                    readOnly = mode != NoteMode.TYPE,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    visualTransformation = styles,
                    onTextLayout = { layout = it },
                    decorationBox = { inner ->
                        Box(Modifier.padding(16.dp)) {
                            if (body.text.isEmpty() && strokes.isEmpty()) {
                                Text("Start writing", style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = pageMin)
                        .bringIntoViewRequester(bring)
                        .focusRequester(bodyFocus)
                        .onFocusChanged { bodyFocused = it.isFocused }
                        .semantics { contentDescription = "Note" },
                )
                // The handwriting, over the words. Only catches touches while the pen is on.
                InkLayer(
                    strokes = strokes,
                    drawing = mode == NoteMode.DRAW,
                    onStroke = { stroke ->
                        record(false)
                        ink = Ink.encode(strokes + stroke)
                    },
                    modifier = Modifier.matchParentSize(),
                )
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                Text(editedLabel(updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** A step to undo to: the words (with the cursor) and the handwriting. */
private data class NoteStep(val body: TextFieldValue, val ink: String)

/** The bar along the bottom, above the keyboard: the pen, then the text tools, then undo. */
@Composable
private fun NoteToolbar(
    drawing: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onPen: () -> Unit,
    onChecklist: () -> Unit,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onStrike: () -> Unit,
    onHeading: () -> Unit,
    onSize: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.imePadding()) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().height(60.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The pen, ringed (and filled while it's on), like the others' first.
                Surface(
                    onClick = onPen,
                    shape = CircleShape,
                    color = if (drawing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(48.dp).semantics { contentDescription = if (drawing) "Stop handwriting" else "Handwriting" },
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Draw, contentDescription = null) }
                }
                if (!drawing) {
                    IconButton(onClick = onChecklist) { Icon(Icons.Outlined.CheckBox, contentDescription = "Checklist") }
                    IconButton(onClick = onBold) { Icon(Icons.Filled.FormatBold, contentDescription = "Bold") }
                    IconButton(onClick = onItalic) { Icon(Icons.Filled.FormatItalic, contentDescription = "Italic") }
                    IconButton(onClick = onStrike) { Icon(Icons.Filled.FormatStrikethrough, contentDescription = "Strikethrough") }
                    IconButton(onClick = onHeading) { Icon(Icons.Filled.Title, contentDescription = "Heading") }
                    IconButton(onClick = onSize) { Icon(Icons.Outlined.TextFields, contentDescription = "Text size") }
                } else {
                    Text(
                        "Write with your finger",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
                IconButton(onClick = onRedo, enabled = canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
            }
        }
    }
}

/** Draws [strokes], and with [drawing] on, turns finger movements into new ones. */
@Composable
private fun InkLayer(strokes: List<Ink.Stroke>, drawing: Boolean, onStroke: (Ink.Stroke) -> Unit, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    val live = remember { mutableStateListOf<Offset>() }
    val finish by rememberUpdatedState(onStroke)
    val gestures = if (!drawing) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val w = size.width.toFloat().coerceAtLeast(1f)
            val down = awaitFirstDown()
            down.consume()
            live.clear()
            live.add(down.position)
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume()
                live.add(change.position)
            }
            if (live.isNotEmpty()) {
                val points = live.map { Ink.Point(it.x / w, it.y.toDp().value) }
                live.clear()
                finish(Ink.Stroke(points))
            }
        }
    }
    Canvas(modifier.then(gestures)) {
        val width = 3.dp.toPx()
        val style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun path(points: List<Offset>) = Path().apply {
            points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            if (points.size == 1) lineTo(points[0].x + 0.1f, points[0].y)
        }
        for (s in strokes) {
            val pts = s.points.map { Offset(it.x * size.width, it.y.dp.toPx()) }
            drawPath(path(pts), color, style = style)
        }
        if (live.isNotEmpty()) drawPath(path(live.toList()), color, style = style)
    }
}

/**
 * Shows the note's marks as styles, leaving every character where it is (so the cursor never
 * jumps): **bold**, *italic*, ~~struck~~ with the marks themselves faint, "# " lines as headings,
 * and ticked checklist lines struck through.
 */
private class NoteStyles(private val faint: androidx.compose.ui.graphics.Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(style(text.text), OffsetMapping.Identity)

    fun style(t: String): AnnotatedString = buildAnnotatedString {
        append(t)
        val mark = SpanStyle(color = faint)
        fun pairs(regex: Regex, markLen: Int, style: SpanStyle) {
            regex.findAll(t).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(style, s, e)
                addStyle(mark, s, s + markLen)
                addStyle(mark, e - markLen, e)
            }
        }
        pairs(Regex("""\*\*(.+?)\*\*"""), 2, SpanStyle(fontWeight = FontWeight.Bold))
        pairs(Regex("""(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)"""), 1, SpanStyle(fontStyle = FontStyle.Italic))
        pairs(Regex("""~~(.+?)~~"""), 2, SpanStyle(textDecoration = TextDecoration.LineThrough))
        var lineStart = 0
        for (line in t.split('\n')) {
            val end = lineStart + line.length
            when {
                line.startsWith("# ") -> {
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.3.em), lineStart, end)
                    addStyle(mark, lineStart, lineStart + 2)
                }
                line.startsWith("${NoteText.TICKED} ") ->
                    addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = faint), lineStart + 2, end)
            }
            lineStart = end + 1
        }
    }
}

private fun textSizeStep(context: Context): Int =
    context.getSharedPreferences("notes", Context.MODE_PRIVATE).getInt("text_size", 1).coerceIn(0, TEXT_SIZES.lastIndex)

private fun saveTextSizeStep(context: Context, step: Int) =
    context.getSharedPreferences("notes", Context.MODE_PRIVATE).edit().putInt("text_size", step).apply()

/** "Edited 5 minutes ago", "Edited Dec 3" and so on. */
private fun editedLabel(at: Long): String =
    "Edited " + DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
