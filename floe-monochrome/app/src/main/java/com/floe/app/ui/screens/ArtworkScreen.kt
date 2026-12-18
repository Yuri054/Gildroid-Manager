package com.floe.app.ui.screens

import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.floe.app.api.ArtworkOption
import com.floe.app.api.ArtworkSources
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.rememberLoader

/** What a picked picture is for: its name, the search to start with, and the coverArt ids it replaces. */
private class Target(val title: String, val query: String, val artist: String?, val album: String?, val coverArt: String?, val ids: List<String>, val musicBrainzId: String? = null)

/** Choose an album's cover ([kind] "album") or an artist's photo ("artist") from artwork databases. */
@Composable
fun ArtworkScreen(kind: String, id: String) {
    val app = LocalFloe.current
    val isArtist = kind == "artist"
    val loader = rememberLoader(kind, id) {
        if (isArtist) {
            if (com.floe.app.api.Monochrome.isArtist(id)) {
                val a = com.floe.app.api.Monochrome.artist(id).detail.artist
                Target(a.name, a.name, a.name, null, a.coverArt, listOfNotNull(a.coverArt))
            } else {
                val api = app.api ?: error("Not signed in.")
                val a = api.artist(id).artist
                // Its MusicBrainz id lets TheAudioDB and Wikidata find exactly this artist.
                val mbid = runCatching { api.artistInfo(id, 0).musicBrainzId }.getOrNull()
                Target(a.name, a.name, a.name, null, a.coverArt, listOfNotNull(a.coverArt), mbid)
            }
        } else {
            if (com.floe.app.api.Monochrome.isAlbum(id)) {
                val d = com.floe.app.api.Monochrome.release(id)
                val a = d.album
                Target(a.name, "${a.artist} ${a.name}".trim(), a.artist, a.name, a.coverArt, listOfNotNull(a.coverArt) + d.songs.mapNotNull { it.coverArt })
            } else {
                val api = app.api ?: error("Not signed in.")
                val d = api.album(id)
                val a = d.album
                Target(a.name, "${a.artist} ${a.name}".trim(), a.artist, a.name, a.coverArt, listOfNotNull(a.coverArt) + d.songs.mapNotNull { it.coverArt })
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackBar(if (isArtist) "Artist photo" else "Album cover")
        Loaded(loader) { target -> Picker(kind, id, isArtist, target) }
    }
}

@Composable
private fun Picker(kind: String, id: String, isArtist: Boolean, target: Target) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val keyboard = LocalSoftwareKeyboardController.current
    val owner = "$kind:$id"
    val overrides by app.artwork.overrides.collectAsState()
    val hasPick = com.floe.app.data.ArtworkStore.picked(overrides, target.ids)
    var query by rememberSaveable { mutableStateOf(target.query) }
    var searchFor by rememberSaveable { mutableStateOf(target.query) }
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<ArtworkOption>?>(null) }

    LaunchedEffect(searchFor, attempt) {
        results = null
        val q = searchFor.trim()
        // The suggested search can ask MusicBrainz precisely; a typed one goes as it is.
        val exact = q == target.query.trim()
        results = if (isArtist) ArtworkSources.artists(q, if (exact) target.musicBrainzId else null)
        else ArtworkSources.albums(q, if (exact) target.artist else null, if (exact) target.album else null)
    }

    fun choose(option: ArtworkOption) {
        if (target.ids.isEmpty()) {
            app.say("Your server gives this ${if (isArtist) "artist" else "album"} no picture to replace.")
            return
        }
        app.artwork.set(owner, target.ids, option.url)
        app.say(if (isArtist) "Photo changed" else "Cover changed")
        nav.back()
    }

    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp + LocalBottomInset.current),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(target.coverArt, 72.dp, shape = if (isArtist) CircleShape else MaterialTheme.shapes.small)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (hasPick) "Using a picture you picked" else "Using the server's",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (hasPick) {
                        com.floe.app.ui.components.PillButton(onClick = { app.artwork.reset(owner); app.say("Back to the server's") }) { Text("Use the server's") }
                    }
                }
                OutlinedTextField(
                    query, { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    trailingIcon = {
                        com.floe.app.ui.components.IconButton(onClick = { keyboard?.hide(); searchFor = query; attempt++ }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); searchFor = query; attempt++ }),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                Text(
                    if (isArtist) "From Deezer, TheAudioDB, Wikidata and Wikipedia. Only what you search for is sent, and the artist's MusicBrainz id where your server knows it."
                    else "From Deezer, iTunes and MusicBrainz's Cover Art Archive. Only what you search for is sent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
            }
        }
        val r = results
        when {
            r == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            r.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Empty("Nothing found", "Try fewer words, or check the spelling. If you're offline, the databases can't be reached.")
            }
            else -> items(r, key = { it.url }) { option -> OptionTile(option, round = isArtist, onClick = { choose(option) }) }
        }
    }
}

@Composable
private fun OptionTile(option: ArtworkOption, round: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(option.thumb).crossfade(true).build(),
            contentDescription = listOf(option.title, option.source).filter { it.isNotEmpty() }.joinToString(", "),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(if (round) CircleShape else MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Text(option.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(
            listOfNotNull(option.source, option.size?.let { "$it px" }, option.subtitle.takeIf { it.isNotEmpty() }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
