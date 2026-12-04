@file:OptIn(ExperimentalLayoutApi::class)

package com.scribidib.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scribidib.app.data.WordNerd
import com.scribidib.app.data.WordToUse
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.scribidib.app.ScribidibApp
import com.scribidib.app.ui.components.PhotoImage
import com.scribidib.app.ui.components.PhotoViewer
import kotlinx.coroutines.launch
import java.io.File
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
private const val MAX_PICK = 10

/** Tags and photo names are kept as one string each, so they survive in saved state. */
private fun split(joined: String): List<String> = joined.split(TAG_SEPARATOR).filter { it.isNotEmpty() }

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
    val suggestWords by settings.suggestWords.collectAsStateWithLifecycle()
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
    val tags = remember(tagText) { split(tagText) }
    var photoText by rememberSaveable(day) { mutableStateOf("") }
    val photos = remember(photoText) { split(photoText) }
    var addingPhotos by remember(day) { mutableIntStateOf(0) }
    var viewing by rememberSaveable(day) { mutableStateOf<Int?>(null) }
    // Where the camera app saves the photo being taken; kept across the trip there and back.
    var cameraFile by rememberSaveable(day) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    // The day's word from Word Nerd, encoded; "" for none.
    var wordText by rememberSaveable(day) { mutableStateOf("") }
    val word = remember(wordText) { WordToUse.decode(wordText) }
    var wordPool by remember(day) { mutableStateOf(emptyList<WordToUse>()) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val scope = rememberCoroutineScope()

    LaunchedEffect(day) {
        if (loaded) return@LaunchedEffect
        val entry = journal.get(day)
        if (entry != null) {
            text = entry.body
            mood = entry.mood?.value
            tagText = entry.tags.joinToString(TAG_SEPARATOR)
            photoText = entry.photos.joinToString(TAG_SEPARATOR)
            wordText = entry.word?.encode().orEmpty()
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
                tags = split(tagText),
                createdAt = createdAt,
                updatedAt = now,
                photos = split(photoText),
                word = WordToUse.decode(wordText),
            ),
        )
    }
    fun changed() { edits++ }

    // Fetch Word Nerd's words (again on each return to the app, in case you saved
    // new ones there) and pick the day's word if the entry doesn't have one yet.
    LaunchedEffect(day, loaded, suggestWords, resumes) {
        if (!loaded || !suggestWords) return@LaunchedEffect
        val result = WordNerd.load(context)
        wordPool = if (result is WordNerd.Result.Words) WordNerd.pool(result.words) else emptyList()
        if (wordText.isEmpty()) wordText = WordNerd.forDay(wordPool, day)?.encode().orEmpty()
    }

    fun addPhotos(uris: List<Uri>, afterwards: () -> Unit = {}) {
        if (uris.isEmpty()) return afterwards()
        addingPhotos += uris.size
        scope.launch {
            var failed = 0
            for (uri in uris) {
                try {
                    val name = journal.photos.add(uri)
                    photoText = (split(photoText) + name).joinToString(TAG_SEPARATOR)
                    changed()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    failed++
                } finally {
                    addingPhotos--
                }
            }
            afterwards()
            if (failed > 0) {
                Toast.makeText(
                    context,
                    if (failed == 1) "That picture couldn't be added." else "$failed pictures couldn't be added.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    fun removePhoto(name: String) {
        photoText = (split(photoText) - name).joinToString(TAG_SEPARATOR)
        changed()
        save()
        journal.deletePhoto(name)
    }

    val app = context.applicationContext as ScribidibApp
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val path = cameraFile ?: return@rememberLauncherForActivityResult
        cameraFile = null
        val file = File(path)
        if (taken && file.length() > 0) {
            addPhotos(listOf(Uri.fromFile(file))) { file.delete() }
        } else {
            file.delete()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        addPhotos(uris)
    }
    fun takePhoto() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "page-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        cameraFile = file.path
        app.leavingForAMoment()
        try {
            camera.launch(uri)
        } catch (_: ActivityNotFoundException) {
            cameraFile = null
            Toast.makeText(context, "There's no camera app to take the photo with.", Toast.LENGTH_LONG).show()
        }
    }
    fun pickPhotos() {
        app.leavingForAMoment()
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "There's no app to choose pictures with.", Toast.LENGTH_LONG).show()
        }
    }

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

        if (suggestWords && word != null) {
            val used = remember(text, word) { WordNerd.isUsed(text, word.word) }
            WordCard(
                word = word,
                used = used,
                canShuffle = wordPool.size > 1,
                onShuffle = {
                    wordText = WordNerd.next(wordPool, word)?.encode().orEmpty()
                    changed()
                },
                onOpen = { WordNerd.open(context) },
            )
        }

        PhotoStrip(
            journal = journal,
            names = photos,
            adding = addingPhotos,
            onOpen = { viewing = it },
            onTakePhoto = ::takePhoto,
            onPickPhotos = ::pickPhotos,
        )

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
                        when {
                            photos.isNotEmpty() -> "Add a few words, if you like…"
                            prompt.isEmpty() -> "Write whatever's on your mind…"
                            else -> "Start writing…"
                        },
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
        if (text.isNotBlank() || mood != null || tags.isNotEmpty() || photos.isNotEmpty()) {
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
                    val removed = photos
                    photoText = ""
                    prompt = if (showPrompts) Prompts.forDay(day).text else ""
                    changed()
                    save() // an empty entry deletes the day
                    removed.forEach(journal::deletePhoto)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    viewing?.let { start ->
        PhotoViewer(
            photos = journal.photos,
            names = photos,
            start = start,
            onDismiss = { viewing = null },
            onDelete = ::removePhoto,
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

/** A word from Word Nerd to try using, which turns into a small celebration once you have. */
@Composable
private fun WordCard(word: WordToUse, used: Boolean, canShuffle: Boolean, onShuffle: () -> Unit, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (used) colors.primaryContainer else colors.tertiaryContainer,
            contentColor = if (used) colors.onPrimaryContainer else colors.onTertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when {
                        used -> "You used it!"
                        word.saved -> "Word to use · from your saved words"
                        else -> "Word to use · Word Nerd's word of the day"
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(word.word, style = MaterialTheme.typography.titleLarge, fontFamily = WritingFont, fontWeight = FontWeight.Bold)
                    if (word.partOfSpeech.isNotBlank()) {
                        Text(
                            word.partOfSpeech,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                        )
                    }
                }
                if (word.definition.isNotBlank()) {
                    Text(word.definition, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (used) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).size(24.dp),
                )
            } else if (canShuffle) {
                IconButton(onClick = onShuffle) {
                    Icon(Icons.Outlined.Shuffle, contentDescription = "Another word")
                }
            }
        }
    }
}

/** The entry's photos, and buttons to add more. */
@Composable
private fun PhotoStrip(
    journal: Journal,
    names: List<String>,
    adding: Int,
    onOpen: (Int) -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhotos: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (names.isNotEmpty() || adding > 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(names, key = { _, n -> n }) { i, name ->
                    PhotoImage(
                        journal.photos,
                        name,
                        maxSize = 480,
                        contentDescription = "Photo ${i + 1}",
                        modifier = Modifier
                            .size(width = 120.dp, height = 160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpen(i) },
                    )
                }
                items(adding) {
                    Box(
                        Modifier
                            .size(width = 120.dp, height = 160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(Modifier.size(28.dp)) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = onTakePhoto,
                label = { Text("Photo of a page") },
                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
            AssistChip(
                onClick = onPickPhotos,
                label = { Text("Add a picture") },
                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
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
