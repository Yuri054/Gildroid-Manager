@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.Album
import com.floe.app.api.Playlist
import com.floe.app.api.Song
import com.floe.app.api.StarKind
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.AddToPlaylistDialog
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.LikedCover
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.plural
import kotlinx.coroutines.launch

internal enum class LibraryType(val noun: String) { LIKED("playlist"), PLAYLIST("playlist"), ALBUM("album"), ARTIST("artist"), BOOK("audiobook"), FOLDER("folder"), PODCAST("podcast") }

/** One thing in Your Library, whatever it is. */
internal class LibraryItem(
    val key: String,
    val type: LibraryType,
    val id: String,
    val title: String,
    val subtitle: String,
    val coverArt: String?,
    val sortDate: String,
    /** What playing it from here is called, to show it in the accent while it plays. */
    val source: PlaySource?,
    val playlist: Playlist? = null,
    val album: Album? = null,
    val open: () -> Unit,
) {
    val round get() = type == LibraryType.ARTIST
}

/**
 * Your Library's gestures on one item: a tap opens it; a long press that lets go opens its menu;
 * a long press that moves picks it up to drag ([onDragStart] null to never drag).
 */
@Composable
internal fun rememberLibraryPress(
    key: Any,
    onTap: () -> Unit,
    onMenu: () -> Unit,
    onDragStart: (() -> Unit)?,
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
): Modifier {
    val tap by rememberUpdatedState(onTap)
    val menu by rememberUpdatedState(onMenu)
    val start by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    // Encore, as on Spotify: a row doesn't light up when pressed.
    val encore = com.floe.app.ui.theme.LocalFloeStyle.current.layout.listHeader == "find"
    return Modifier
        .semantics {
            role = Role.Button
            onClick { tap(); true }
            onLongClick("More options") { menu(); true }
        }
        .then(if (encore) Modifier else Modifier.indication(source, ripple()))
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val press = PressInteraction.Press(down.position)
                source.tryEmit(press)
                var timedOut = true
                val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    waitForUpOrCancellation().also { timedOut = false }
                }
                if (!timedOut) {
                    if (up != null) {
                        up.consume()
                        source.tryEmit(PressInteraction.Release(press))
                        tap()
                    } else {
                        source.tryEmit(PressInteraction.Cancel(press))
                    }
                    return@awaitEachGesture
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                var dragging = false
                var travelled = Offset.Zero
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val delta = change.positionChange()
                        travelled += delta
                        if (!dragging && start != null && travelled.getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            source.tryEmit(PressInteraction.Cancel(press))
                            start?.invoke()
                        }
                        if (dragging) drag(delta)
                        change.consume()
                    }
                } finally {
                    if (dragging) {
                        end()
                    } else {
                        source.tryEmit(PressInteraction.Release(press))
                    }
                }
                if (!dragging) menu()
            }
        }
}

private enum class MenuPage { ADD_HERE, EDIT, DETAILS, DELETE, ADD_ELSEWHERE, MOVE, RENAME_FOLDER, DELETE_FOLDER }

/**
 * What you can do with something in Your Library, from a long press: pin it, change a playlist of
 * yours (add to it, reorder it, its name and details, delete it), take an album or artist out of
 * your library, queue it, or add its songs to another playlist.
 *
 * [pinned] is null where pinning has no place.
 */
@Composable
internal fun LibraryMenu(item: LibraryItem, pinned: Boolean?, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showSheet by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf<MenuPage?>(null) }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val stars by app.stars.collectAsState()
    val hidden by app.library.hidden.collectAsState()

    suspend fun load(): List<Song>? {
        // An audiobook's chapters come from the Internet Archive, not the server.
        if (item.type == LibraryType.BOOK) return runCatching { com.floe.app.api.Audiobooks.songs(com.floe.app.api.Audiobooks.book(item.id)) }.getOrNull()
        val api = app.api ?: return null
        return runCatching {
            when (item.type) {
                LibraryType.PLAYLIST -> api.playlist(item.id).songs
                LibraryType.ALBUM -> api.album(item.id).songs
                LibraryType.LIKED -> api.starred().songs
                LibraryType.ARTIST, LibraryType.BOOK, LibraryType.FOLDER, LibraryType.PODCAST -> null
            }
        }.getOrNull()
    }
    LaunchedEffect(item.key) {
        if (item.type != LibraryType.ARTIST && item.type != LibraryType.FOLDER && item.type != LibraryType.PODCAST) songs = load()
        loaded = true
    }

    fun done() {
        page = null
        onDismiss()
    }
    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            showSheet = false
            then()
            if (page == null) onDismiss()
        }
    }
    fun open(p: MenuPage) = close { page = p }
    fun withSongs(action: (List<Song>) -> Unit) = close {
        app.scope.launch {
            val s = songs ?: load()
            when {
                s == null -> app.say("Couldn't get its songs.")
                s.isEmpty() -> app.say("Nothing in it yet.")
                else -> action(s)
            }
        }
    }

    val playlist = item.playlist
    val mine = playlist != null && (playlist.owner.isEmpty() || playlist.owner == app.userOn(playlist.id))

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheet,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            com.floe.app.ui.components.SheetUnderNavBar()
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.type == LibraryType.LIKED) {
                        LikedCover(52.dp, shape = MaterialTheme.shapes.small)
                    } else if (item.type == LibraryType.FOLDER) {
                        FolderCover(52.dp, shape = MaterialTheme.shapes.small)
                    } else {
                        Cover(item.coverArt, 52.dp, shape = if (item.round) CircleShape else MaterialTheme.shapes.small)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val line = when {
                            playlist != null && mine -> (if (playlist.public) "Public playlist" else "Private playlist") +
                                (playlist.owner.takeIf { it.isNotEmpty() }?.let { " · by $it" } ?: "")
                            playlist != null -> "Playlist · by ${playlist.owner}"
                            else -> item.subtitle
                        }
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                // A folder, as Spotify's menu for one: move, rename, delete.
                if (item.type == LibraryType.FOLDER) {
                    SheetRow(Icons.Outlined.Folder, "Move to folder") { open(MenuPage.MOVE) }
                    SheetRow(Icons.Outlined.Edit, "Rename folder") { open(MenuPage.RENAME_FOLDER) }
                    SheetRow(Icons.Outlined.Delete, "Delete folder") { open(MenuPage.DELETE_FOLDER) }
                }
                if (mine) {
                    SheetRow(Icons.Outlined.AddCircleOutline, "Add to this playlist") { open(MenuPage.ADD_HERE) }
                    SheetRow(Icons.Rounded.Reorder, "Edit playlist") { open(MenuPage.EDIT) }
                    SheetRow(Icons.Outlined.Edit, "Name & details") { open(MenuPage.DETAILS) }
                    SheetRow(Icons.Outlined.Delete, "Delete playlist") { open(MenuPage.DELETE) }
                }
                if (pinned != null) {
                    SheetRow(Icons.Outlined.PushPin, (if (pinned) "Unpin " else "Pin ") + item.type.noun) {
                        close {
                            app.library.pin(item.key, !pinned)
                            app.say(if (pinned) "Unpinned" else "Pinned to the top of Your Library")
                        }
                    }
                }
                if (item.type == LibraryType.PLAYLIST) SheetRow(Icons.Outlined.Folder, "Move to folder") { open(MenuPage.MOVE) }
                if (item.type != LibraryType.ARTIST && item.type != LibraryType.FOLDER && item.type != LibraryType.PODCAST) {
                    // Your server's playlists can't hold an audiobook's chapters.
                    if (item.type != LibraryType.BOOK) SheetRow(Icons.AutoMirrored.Outlined.PlaylistAdd, if (playlist != null || item.type == LibraryType.LIKED) "Add to other playlist" else "Add to playlist") { open(MenuPage.ADD_ELSEWHERE) }
                    SheetRow(Icons.AutoMirrored.Outlined.PlaylistPlay, "Play next") {
                        withSongs { s -> app.player.playNext(s); app.say("${plural(s.size, "song")} play next") }
                    }
                    SheetRow(Icons.AutoMirrored.Outlined.QueueMusic, "Add to queue") {
                        withSongs { s -> app.player.addToQueue(s); app.say("${plural(s.size, "song")} added to the queue") }
                    }
                }
                if (mine && playlist != null) {
                    SheetRow(if (playlist.public) Icons.Outlined.Lock else Icons.Outlined.Public, if (playlist.public) "Make private" else "Make public") {
                        close {
                            val api = app.api ?: return@close
                            app.scope.launch {
                                runCatching { api.updatePlaylistDetails(playlist.id, playlist.name, playlist.comment, !playlist.public) }
                                    .onSuccess { app.say(if (playlist.public) "Made it private" else "Made it public"); onChanged() }
                                    .onFailure { app.say(it.message ?: "Couldn't change it.") }
                            }
                        }
                    }
                }
                when (item.type) {
                    LibraryType.ALBUM -> {
                        SheetRow(Icons.Outlined.RemoveCircleOutline, "Remove from Your Library") {
                            close { app.setStarred(item.id, StarKind.ALBUM, false); app.library.pin(item.key, false) }
                        }
                        val isHidden = item.id in hidden
                        SheetRow(if (isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (isHidden) "Unhide album" else "Hide album") {
                            close {
                                app.hideAlbum(item.album ?: com.floe.app.api.Album(item.id, item.title, coverArt = item.coverArt), hide = !isHidden)
                            }
                        }
                        item.album?.artistId?.let { artistId ->
                            SheetRow(Icons.Outlined.Person, "Go to artist") { close { nav.artist(artistId) } }
                        }
                    }
                    LibraryType.ARTIST -> {
                        val following = stars[item.id] ?: item.sortDate.isNotEmpty()
                        SheetRow(if (following) Icons.Outlined.PersonRemove else Icons.Outlined.PersonAdd, if (following) "Unfollow" else "Follow") {
                            close {
                                app.setStarred(item.id, StarKind.ARTIST, !following)
                                if (following) app.library.pin(item.key, false)
                            }
                        }
                        SheetRow(Icons.Outlined.Person, "Go to artist") { close(item.open) }
                    }
                    LibraryType.BOOK -> {
                        SheetRow(Icons.Outlined.RemoveCircleOutline, "Remove from Your Library") {
                            close { app.savedBooks.remove(item.id); app.library.pin(item.key, false) }
                        }
                    }
                    LibraryType.PODCAST -> {
                        SheetRow(Icons.Outlined.RemoveCircleOutline, "Unfollow") {
                            close { app.podcasts.unfollow(item.id); app.library.pin(item.key, false) }
                        }
                        SheetRow(Icons.Outlined.Podcasts, "Go to show") { close(item.open) }
                    }
                    else -> {}
                }
            }
        }
    }

    if ((page == MenuPage.EDIT || page == MenuPage.ADD_ELSEWHERE) && songs == null && loaded) {
        LaunchedEffect(Unit) { app.say("Couldn't get its songs."); done() }
    }
    when (page) {
        MenuPage.ADD_HERE -> AddToThisPlaylistPage(item.id, remember { AddPageState(songs.orEmpty().map { it.id }.toSet()) }) { added ->
            done()
            if (added) onChanged()
        }
        MenuPage.EDIT -> songs?.let { current ->
            EditPlaylistPage(current, onCancel = ::done) { newOrder ->
                done()
                val api = app.api ?: return@EditPlaylistPage
                app.scope.launch {
                    runCatching { api.replacePlaylist(item.id, newOrder.map { it.id }) }
                        .onSuccess { app.say("Saved the playlist"); onChanged() }
                        .onFailure { app.say(it.message ?: "Couldn't save the playlist.") }
                }
            }
        }
        MenuPage.DETAILS -> if (playlist != null) {
            NameDetailsSheet(playlist, onDismiss = ::done, onDelete = { page = MenuPage.DELETE }) { name, comment, public ->
                done()
                val api = app.api ?: return@NameDetailsSheet
                app.scope.launch {
                    runCatching { api.updatePlaylistDetails(playlist.id, name, comment, public.takeIf { it != playlist.public }) }
                        .onSuccess { onChanged() }
                        .onFailure { app.say(it.message ?: "Couldn't change it.") }
                }
            }
        }
        MenuPage.DELETE -> AlertDialog(
            onDismissRequest = ::done,
            title = { Text("Delete ${item.title}?") },
            text = { Text("The playlist goes from the server. The songs in it stay.") },
            confirmButton = {
                TextButton(onClick = {
                    done()
                    val api = app.api ?: return@TextButton
                    app.scope.launch {
                        runCatching { api.deletePlaylist(item.id) }
                            .onSuccess {
                                app.library.pin(item.key, false)
                                app.say("Deleted ${item.title}")
                                onChanged()
                            }
                            .onFailure { app.say(it.message ?: "Couldn't delete it.") }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = ::done) { Text("Cancel") } },
        )
        MenuPage.ADD_ELSEWHERE -> songs?.let { AddToPlaylistDialog(it, onDone = ::done) }
        MenuPage.MOVE -> MoveToFolderSheet(
            moving = if (item.type == LibraryType.FOLDER) item.id else null,
            current = if (item.type == LibraryType.FOLDER) app.folders.state.value.folder(item.id)?.parent else app.folders.state.value.placed[item.id],
            onDismiss = ::done,
        ) { to ->
            done()
            if (item.type == LibraryType.FOLDER) app.folders.moveFolder(item.id, to) else app.folders.movePlaylist(item.id, to)
            app.say(if (to == null) "Moved to Your Library" else "Moved to ${app.folders.state.value.folder(to)?.name ?: "the folder"}")
        }
        MenuPage.RENAME_FOLDER -> FolderNameDialog("Rename folder", item.title, onDismiss = ::done) { name ->
            done()
            app.folders.rename(item.id, name)
        }
        MenuPage.DELETE_FOLDER -> AlertDialog(
            onDismissRequest = ::done,
            title = { Text("Delete ${item.title}?") },
            text = { Text("The folder goes. What's in it stays, a level up.") },
            confirmButton = {
                TextButton(onClick = {
                    done()
                    app.folders.delete(item.id)
                    app.library.pin(item.key, false)
                    app.say("Deleted ${item.title}")
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = ::done) { Text("Cancel") } },
        )
        null -> {}
    }
}
