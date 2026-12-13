@file:OptIn(ExperimentalMaterial3Api::class)

package com.mule.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mule.app.audio.Tuning
import com.mule.app.data.Riff
import com.mule.app.data.RiffSort
import com.mule.app.data.Riffs
import com.mule.app.data.Settings
import com.mule.app.data.filtered
import com.mule.app.data.videoExtension
import com.mule.app.ui.components.AppTitle
import com.mule.app.ui.components.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun RiffsScreen(
    riffs: Riffs,
    settings: Settings,
    appScope: CoroutineScope,
    onOpen: (Long) -> Unit,
    onRecord: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val all by riffs.all.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    // The file the camera app is filming into; kept across Mule being stopped while it's open.
    var pendingVideo by rememberSaveable { mutableStateOf<String?>(null) }
    val film = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val file = pendingVideo?.let { File(riffs.folder, it) } ?: return@rememberLauncherForActivityResult
        pendingVideo = null
        if (!ok || file.length() == 0L) {
            file.delete()
            if (ok) scope.launch { snackbar.showSnackbar("The camera app didn't save the video") }
            return@rememberLauncherForActivityResult
        }
        appScope.launch {
            val ms = withContext(Dispatchers.IO) { videoLength(file) }
            val tuning = settings.tuning.value
            val id = riffs.add(
                Riff(
                    id = 0,
                    title = riffs.nextTitle(video = true),
                    file = file.name,
                    durationMs = ms,
                    created = System.currentTimeMillis(),
                    tuning = if (tuning == Tuning.CHROMATIC) "" else tuning.label,
                ),
            )
            riffs.practised(ms / 1000)
            onOpen(id)
        }
    }
    // Videos picked from the gallery are copied into the riffs folder, so the riff doesn't depend on the original.
    var importing by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        appScope.launch {
            val file = withContext(Dispatchers.IO) { copyVideo(context, riffs, uri) }
            importing = false
            if (file == null) {
                snackbar.showSnackbar("Couldn't import that video")
                return@launch
            }
            val ms = withContext(Dispatchers.IO) { videoLength(file) }
            val tuning = settings.tuning.value
            val id = riffs.add(
                Riff(
                    id = 0,
                    title = riffs.nextTitle(video = true),
                    file = file.name,
                    durationMs = ms,
                    created = System.currentTimeMillis(),
                    tuning = if (tuning == Tuning.CHROMATIC) "" else tuning.label,
                ),
            )
            onOpen(id)
        }
    }
    fun importVideo() {
        try {
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("There's no gallery to pick a video from") }
        }
    }

    fun recordVideo() {
        val file = riffs.newFile("mp4")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        pendingVideo = file.name
        try {
            film.launch(uri)
        } catch (_: ActivityNotFoundException) {
            pendingVideo = null
            scope.launch { snackbar.showSnackbar("There's no camera app to film with") }
        } catch (_: SecurityException) {
            pendingVideo = null
            scope.launch { snackbar.showSnackbar("The camera app wouldn't open") }
        }
    }

    val list = all.orEmpty()
    val tags = remember(list) { list.flatMap { it.tags }.distinct().sorted() }
    val shown = remember(list, query, tag, starredOnly, kind, sort) { list.filtered(query, tag, starredOnly, kind, sort) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            RiffSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label) },
                                    leadingIcon = { RadioButton(selected = s == sort, onClick = null) },
                                    onClick = {
                                        settings.setSort(s)
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFloatingActionButton(onClick = { if (!importing) importVideo() }) {
                    Icon(Icons.Outlined.VideoLibrary, contentDescription = "Import video from gallery")
                }
                SmallFloatingActionButton(onClick = ::recordVideo) {
                    Icon(Icons.Outlined.Videocam, contentDescription = "Record video")
                }
                ExtendedFloatingActionButton(
                    onClick = onRecord,
                    icon = { Icon(Icons.Outlined.Mic, contentDescription = "Record audio") },
                    text = { Text("Record") },
                )
            }
        },
    ) { padding ->
        if (importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = padding.calculateTopPadding()))
        }
        if (all != null && list.isEmpty()) {
            Empty(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 160.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search riffs") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(starredOnly, { starredOnly = !starredOnly }, { Text("Starred") },
                        leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp)) })
                    FilterChip(kind == false, { kind = if (kind == false) null else false }, { Text("Sounds") })
                    FilterChip(kind == true, { kind = if (kind == true) null else true }, { Text("Videos") })
                    tags.forEach { t ->
                        FilterChip(tag == t, { tag = if (tag == t) null else t }, { Text("#$t") })
                    }
                }
            }
            if (shown.isEmpty() && list.isNotEmpty()) {
                item {
                    Text(
                        "No riffs match",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
            items(shown, key = { it.id }) { riff ->
                RiffCard(
                    riff,
                    onClick = { onOpen(riff.id) },
                    onStar = { appScope.launch { riffs.update(riff.copy(starred = !riff.starred)) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

private val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun Riff.date(): String = dateFormat.format(Instant.ofEpochMilli(created).atZone(ZoneId.systemDefault()))

/** "0:23 · A minor · 92 bpm · Drop D" */
fun Riff.details(): String = listOfNotNull(
    formatTime(durationMs),
    key.takeIf { it.isNotEmpty() },
    bpm?.let { "$it bpm" },
    tuning.takeIf { it.isNotEmpty() },
).joinToString(" · ")

@Composable
private fun RiffCard(riff: Riff, onClick: () -> Unit, onStar: () -> Unit, modifier: Modifier) {
    ElevatedCard(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (riff.isVideo) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    if (riff.isVideo) Icons.Outlined.Videocam else Icons.Outlined.Mic,
                    contentDescription = if (riff.isVideo) "Video" else "Sound",
                    modifier = Modifier.padding(10.dp).size(22.dp),
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(riff.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    riff.details(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (listOf(riff.date()) + riff.tags.map { "#$it" }).joinToString("  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onStar) {
                Icon(
                    if (riff.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (riff.starred) "Unstar" else "Star",
                    tint = if (riff.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Empty(modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text("No riffs yet", style = MaterialTheme.typography.titleLarge)
        Text(
            "Record one with the mic, film yourself playing it, or import a video from your gallery, and it'll wait here for you.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** How long a video is, in milliseconds (0 if it can't be read). */
fun videoLength(file: File): Long = runCatching {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.path)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } finally {
        r.release()
    }
}.getOrDefault(0L)

/**
 * Copies a picked video into a new file in the riffs folder and returns it, or null if it couldn't be read.
 * The riff keeps its own copy, so moving or deleting the original doesn't touch it.
 */
private fun copyVideo(context: Context, riffs: Riffs, uri: Uri): File? {
    val resolver = context.contentResolver
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
    val file = riffs.newFile(videoExtension(resolver.getType(uri), name))
    val ok = runCatching {
        val input = resolver.openInputStream(uri) ?: return@runCatching false
        input.use { i -> file.outputStream().use { o -> i.copyTo(o) } }
        true
    }.getOrDefault(false)
    if (!ok || file.length() == 0L) {
        file.delete()
        return null
    }
    return file
}
