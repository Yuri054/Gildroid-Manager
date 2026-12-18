@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.launch

/** A folder's picture, as Spotify's: a grey square with a thin folder outline in the middle. */
@Composable
internal fun FolderCover(size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    Box(
        (if (size != null) modifier.size(size) else modifier).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxSize(0.42f))
    }
}

/**
 * What the "+" makes, as Spotify's sheet (measured on the user's screenshot of 2026-12-16): two
 * rows 64dp apart, each a 48dp grey circle with its glyph, then a bold name and a grey line.
 */
@Composable
internal fun CreateSheet(onDismiss: () -> Unit, onPlaylist: () -> Unit, onFolder: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun pick(then: () -> Unit) { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = {
            Box(
                Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape),
            )
        },
    ) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().padding(top = 8.dp, bottom = 16.dp)) {
            CreateRow(Icons.Rounded.MusicNote, "Playlist", "Create a playlist with songs") { pick(onPlaylist) }
            CreateRow(Icons.Rounded.Folder, "Folder", "Organize your playlists") { pick(onFolder) }
        }
    }
}

@Composable
private fun CreateRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(detail, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Names a folder: a new one ([initial] empty) or one being renamed. */
@Composable
internal fun FolderNameDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onDone(name.trim().ifEmpty { "New Folder" }) }) { Text(if (initial.isEmpty()) "Create" else "Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Where to move a playlist or a folder ([moving], which can't go inside itself): Your Library
 * itself or any folder, nested ones indented, the one it's in now ([current]) ticked; or a new folder.
 */
@Composable
internal fun MoveToFolderSheet(moving: String?, current: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val app = LocalFloe.current
    val state by app.folders.state.collectAsState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var naming by remember { mutableStateOf(false) }
    val out = remember(moving, state) { moving?.let { state.within(it) }.orEmpty() }
    if (!naming) ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            Text("Move to folder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            MoveRow(Icons.Outlined.CreateNewFolder, "New folder", 0, false) { naming = true }
            MoveRow(Icons.Outlined.LibraryMusic, "Your Library", 0, current == null) { onPick(null) }
            fun level(parent: String?, depth: Int): List<Pair<com.floe.app.data.PlaylistFolders.Folder, Int>> =
                state.children(parent).filter { it.id !in out }.sortedBy { it.name.lowercase() }.flatMap { f -> listOf(f to depth) + level(f.id, depth + 1) }
            level(null, 1).forEach { (f, depth) -> MoveRow(Icons.Outlined.Folder, f.name, depth, current == f.id) { onPick(f.id) } }
        }
    }
    if (naming) FolderNameDialog("New folder", "", onDismiss = onDismiss) { name -> onPick(app.folders.create(name, null)) }
}

@Composable
private fun MoveRow(icon: ImageVector, label: String, depth: Int, ticked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp + 20.dp * (depth - 1).coerceAtLeast(0), end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (ticked) Icon(Icons.Rounded.Check, contentDescription = "Here now", tint = MaterialTheme.colorScheme.primary)
    }
}
