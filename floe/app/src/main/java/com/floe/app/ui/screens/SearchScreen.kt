package com.floe.app.ui.screens

import androidx.compose.foundation.layout.width
import com.floe.app.ui.components.shelfTitleStyle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.theme.accentColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateMapOf
import com.floe.app.api.AlbumList
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.floe.app.api.Song
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floe.app.api.SearchResults
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.ArtistCard
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Problem
import com.floe.app.ui.components.SongRow
import com.floe.app.ui.components.TabHeader
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private enum class Filter(val label: String) { ALL("All"), SONGS("Songs"), LYRICS("Lyrics"), ALBUMS("Albums"), ARTISTS("Artists") }

/** Deep, saturated tiles that read with white text in both themes. */
private val GENRE_COLOURS = listOf(
    0xFF1E6F8C, 0xFF8C3B5E, 0xFF5B4A9E, 0xFF2E7D5B, 0xFFB0532A, 0xFF7A5C1E,
    0xFF3F5F9E, 0xFF9E3B3B, 0xFF2F7A7A, 0xFF6B3F8C, 0xFF4F7A2E, 0xFF8C4F2E,
).map { Color(it) }

fun genreColour(name: String): Color = GENRE_COLOURS[(name.lowercase().hashCode() and 0x7fffffff) % GENRE_COLOURS.size]

/** A search box over genres to browse; as you type, what matches. */
@Composable
fun SearchScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var results by remember { mutableStateOf<SearchResults?>(null) }
    // Songs whose words match, from the lyrics kept on the phone.
    var lyricHits by remember { mutableStateOf<List<com.floe.app.data.LyricHit>>(emptyList()) }
    // Songs MusicBrainz knows that the server doesn't have.
    var worldSongs by remember { mutableStateOf<List<com.floe.app.api.WorldSong>>(emptyList()) }
    var worldArtists by remember { mutableStateOf<List<com.floe.app.api.WorldArtist>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val vibeKey by app.settings.geminiKey.collectAsState()
    val light = LocalFloeStyle.current.layout.searchField == "light"
    var focused by remember { mutableStateOf(false) }
    // A light-field theme swaps the header for a back arrow and a round field while you search.
    val typing = light && (focused || query.isNotEmpty())
    val recentPrefs = remember { app.getSharedPreferences("search", android.content.Context.MODE_PRIVATE) }
    var recents by remember { mutableStateOf(recentPrefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }.map(Recent::read)) }
    fun saveRecents() = recentPrefs.edit().putString("recent", recents.joinToString("\n") { it.line() }).apply()
    fun keepSearch(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        recents = (listOf(Recent.text(t)) + recents.filter { it.key != Recent.text(t).key }).take(20)
        saveRecents()
    }
    // As on Spotify: what you open from the results takes the place of what you typed to find it.
    fun keepPick(picked: Recent) {
        val typed = Recent.text(query.trim()).key
        recents = (listOf(picked) + recents.filter { it.key != picked.key && it.key != typed }).take(20)
        saveRecents()
    }
    fun forgetSearch(r: Recent) {
        recents = recents.filter { it.key != r.key }
        saveRecents()
    }
    fun leave() {
        query = ""
        focus.clearFocus()
    }
    BackHandler(typing) { leave() }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; lyricHits = emptyList(); worldSongs = emptyList(); worldArtists = emptyList(); problem = null; return@LaunchedEffect }
        delay(300)
        searching = true
        try {
            lyricHits = app.lyricsIndex.search(q)
            worldSongs = emptyList()
            worldArtists = emptyList()
            results = app.api?.search(q)
            if (app.settings.searchWorld.value) {
                // After the server's own, so they never hold those up; quietly nothing if it can't be reached.
                val mine = results?.songs.orEmpty() + lyricHits.map { it.song }
                val world = runCatching { com.floe.app.api.WorldSearch.search(q) }.getOrDefault(com.floe.app.api.WorldResults.NONE)
                worldSongs = world.songs.filterNot { com.floe.app.api.MusicBrainz.onServer(it, mine) }.take(15)
                worldArtists = world.artists.filterNot { com.floe.app.api.WorldSearch.onServer(it, results?.artists.orEmpty()) }.take(5)
            }
            problem = null
            // A search you stay on for a moment, that found something, is kept for next time.
            if (results?.isEmpty == false) { searching = false; delay(1_500); keepSearch(q) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.message ?: "Couldn't search."
        } finally {
            searching = false
        }
    }

    Column(modifier.fillMaxSize()) {
        AnimatedVisibility(!typing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { TabHeader("Search") }
        Row(
            Modifier.fillMaxWidth().then(if (typing) Modifier.statusBarsPadding().padding(top = 8.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        AnimatedVisibility(typing, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
            IconButton(onClick = ::leave, modifier = Modifier.padding(start = 4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Stop searching") }
        }
        TextField(
            query, { query = it },
            placeholder = { Text(if (light) "What do you want to hear?" else "Songs, albums or artists", fontWeight = if (light) FontWeight.SemiBold else null) },
            leadingIcon = if (typing) null else ({ Icon(Icons.Rounded.Search, contentDescription = null) }),
            trailingIcon = {
                when {
                    searching -> CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp)
                    query.isNotEmpty() -> IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                }
            },
            singleLine = true,
            shape = if (typing) CircleShape else if (light) MaterialTheme.shapes.small else RoundedCornerShape(12.dp),
            // A light field is white with dark text, whatever the theme; while searching, a grey pill.
            colors = if (typing) {
                TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            } else if (light) {
                TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedTextColor = Color(0xFF121212),
                    unfocusedTextColor = Color(0xFF121212),
                    focusedPlaceholderColor = Color(0xFF535353),
                    unfocusedPlaceholderColor = Color(0xFF535353),
                    focusedLeadingIconColor = Color(0xFF121212),
                    unfocusedLeadingIconColor = Color(0xFF121212),
                    focusedTrailingIconColor = Color(0xFF121212),
                    unfocusedTrailingIconColor = Color(0xFF121212),
                    cursorColor = Color(0xFF121212),
                )
            } else {
                TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); keepSearch(query) }),
            modifier = Modifier
                .weight(1f)
                .padding(start = if (typing) 0.dp else 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
                .onFocusChanged { focused = it.isFocused },
        )
        }
        val r = results
        when {
            query.isBlank() && typing -> RecentSearches(recents, onPick = { p ->
                when (p.kind) {
                    Recent.ALBUM -> nav.album(p.id)
                    Recent.ARTIST -> nav.artist(p.id)
                    Recent.SONG -> p.song?.let { app.player.play(listOf(it), source = PlaySource("Search", it.title)) }
                    else -> query = p.title
                }
            }, onForget = ::forgetSearch)
            query.isBlank() -> Browse(showVibe = vibeKey.isNotEmpty())
            problem != null && r == null -> Problem(problem!!)
            r == null -> Unit
            r.isEmpty && lyricHits.isEmpty() && worldSongs.isEmpty() && worldArtists.isEmpty() -> Empty("Nothing found", "Nothing on your server matches “${query.trim()}”.")
            else -> {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Filter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }, shape = CircleShape)
                    }
                }
                val source = PlaySource("Search", "“${query.trim()}”")
                // Opening an album or artist from here, or playing a song, goes in your recent searches.
                val recording = remember(nav, r) {
                    object : com.floe.app.ui.components.Nav by nav {
                        override fun album(id: String) {
                            r.albums.firstOrNull { it.id == id }?.let { keepPick(Recent.of(it)) }
                            nav.album(id)
                        }
                        override fun artist(id: String) {
                            r.artists.firstOrNull { it.id == id }?.let { keepPick(Recent.of(it)) }
                            nav.artist(id)
                        }
                    }
                }
                fun playSong(song: Song) {
                    keepPick(Recent.of(song))
                    app.player.play(r.songs, r.songs.indexOf(song).coerceAtLeast(0), source = source)
                }
                CompositionLocalProvider(LocalNav provides recording, LocalPlaySearchSong provides ::playSong) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                    when (filter) {
                        Filter.ALL -> {
                            item(key = "top") { TopResult(r, query.trim()) }
                            // Artists straight after, so a name you're typing shows up at once.
                            if (r.artists.isNotEmpty()) {
                                val ranked = rankArtists(r.artists, query.trim())
                                shelf("artists", "Artists") { items(ranked, key = { it.id }) { ArtistCard(it, width = 130.dp) } }
                            }
                            if (r.songs.isNotEmpty()) {
                                item(key = "songs-h") { ResultsHeader("Songs") }
                                items(r.songs.take(4), key = { "s-" + it.id }) { song ->
                                    SongRow(song, onClick = { playSong(song) })
                                }
                            }
                            if (lyricHits.isNotEmpty()) {
                                item(key = "lyrics-h") { ResultsHeader("In the lyrics") }
                                items(lyricHits.take(4), key = { "l-" + it.song.id }) { hit -> LyricRow(hit, query.trim(), lyricHits) }
                            }
                            if (worldSongs.isNotEmpty() || worldArtists.isNotEmpty()) {
                                item(key = "world-h") { ResultsHeader("Not on your server") }
                                items(worldArtists.take(2), key = { "wa-" + it.id }) { WorldArtistRow(it) }
                                items(worldSongs.take(5), key = { "w-" + it.id }) { WorldRow(it) }
                            }
                            if (r.albums.isNotEmpty()) {
                                shelf("albums", "Albums") { items(r.albums, key = { it.id }) { AlbumCard(it, width = 150.dp) } }
                            }
                        }
                        Filter.SONGS -> {
                            items(r.songs, key = { "s-" + it.id }) { song ->
                                SongRow(song, onClick = { playSong(song) })
                            }
                            if (worldSongs.isNotEmpty()) {
                                item(key = "world-h") { ResultsHeader("Not on your server") }
                                items(worldSongs, key = { "w-" + it.id }) { WorldRow(it) }
                            }
                        }
                        Filter.LYRICS -> items(lyricHits, key = { "l-" + it.song.id }) { hit -> LyricRow(hit, query.trim(), lyricHits) }
                        Filter.ALBUMS -> items(r.albums, key = { "al-" + it.id }) { a ->
                            com.floe.app.ui.components.LibraryRow(a.name, "Album · ${a.artist}", onClick = { nav.album(a.id) }) {
                                Cover(a.coverArt, 56.dp, shape = MaterialTheme.shapes.small)
                            }
                        }
                        Filter.ARTISTS -> {
                            items(rankArtists(r.artists, query.trim()), key = { "ar-" + it.id }) { a ->
                                com.floe.app.ui.components.LibraryRow(a.name, "Artist", onClick = { nav.artist(a.id) }) {
                                    Cover(a.coverArt, 56.dp, shape = CircleShape)
                                }
                            }
                            if (worldArtists.isNotEmpty()) {
                                item(key = "world-ah") { ResultsHeader("Not on your server") }
                                items(worldArtists, key = { "wa-" + it.id }) { WorldArtistRow(it) }
                            }
                        }
                    }
                    val empty = when (filter) {
                        Filter.SONGS -> r.songs.isEmpty() && worldSongs.isEmpty()
                        Filter.ALBUMS -> r.albums.isEmpty()
                        Filter.ARTISTS -> r.artists.isEmpty() && worldArtists.isEmpty()
                        Filter.LYRICS -> lyricHits.isEmpty()
                        Filter.ALL -> false
                    }
                    if (empty && filter == Filter.LYRICS) item {
                        Empty("No lyrics match", "No song's words have “${query.trim()}” in them. To search more songs' lyrics, collect them in Settings under Search by lyrics.")
                    } else if (empty) item { Empty("Nothing here", "No ${filter.label.lowercase()} match “${query.trim()}”.") }
                }
                }
            }
        }
    }
}

/**
 * A song your server doesn't have, from MusicBrainz: its cover, title, artist and album, and a
 * tap opens it in Spotify (a search there for its title and artist), or on Spotify's website.
 */
@Composable
private fun WorldRow(song: com.floe.app.api.WorldSong) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun open() = openInSpotify(context, song.lookup)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = ::open).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (song.coverUrl != null) {
                coil.compose.AsyncImage(
                    model = song.coverUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(song.artist, song.album, song.year).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = ::open) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in Spotify", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Opens a search for [q] in the Spotify app, or on Spotify's website without it. */
private fun openInSpotify(context: android.content.Context, q: String) {
    val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("spotify:search:" + android.net.Uri.encode(q)))
    val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://open.spotify.com/search/" + android.net.Uri.encode(q)))
    runCatching { context.startActivity(app) }.onFailure { runCatching { context.startActivity(web) } }
}

/** An artist your server doesn't have: their photo, name and following, opening in Spotify. */
@Composable
private fun WorldArtistRow(artist: com.floe.app.api.WorldArtist) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun open() = openInSpotify(context, artist.name)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = ::open).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Text(artist.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (artist.pictureUrl != null) {
                coil.compose.AsyncImage(
                    model = artist.pictureUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Artist · " + fans(artist.fans),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        IconButton(onClick = ::open) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in Spotify", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun fans(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM fans".format(n / 1_000_000.0).replace(".0M", "M")
    n >= 1_000 -> "${n / 1_000}K fans"
    else -> "$n fans"
}

/** A song found by its words: its cover, title and artist, and the line with the words in it. */
@Composable
private fun LyricRow(hit: com.floe.app.data.LyricHit, query: String, all: List<com.floe.app.data.LyricHit>) {
    val app = LocalFloe.current
    val playing by app.player.state.collectAsState()
    val current = playing.current?.id == hit.song.id
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { app.player.play(all.map { it.song }, all.indexOf(hit), source = PlaySource("Search", "lyrics “$query”")) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(hit.song.coverArt, 48.dp, shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                hit.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(hit.song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hit.line.isNotEmpty()) {
                Text(
                    "“${hit.line}”",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ResultsHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

/** How well an artist's name matches: 3 exactly, 2 starts with it, 1 has it, 0 not at all. */
private fun artistScore(name: String, query: String): Int = when {
    name.equals(query, ignoreCase = true) -> 3
    name.startsWith(query, ignoreCase = true) || name.removePrefix("The ").startsWith(query, ignoreCase = true) -> 2
    name.contains(query, ignoreCase = true) -> 1
    else -> 0
}

/** The server's artists with the best name matches first, otherwise in its order. */
private fun rankArtists(artists: List<com.floe.app.api.Artist>, query: String) =
    artists.sortedByDescending { artistScore(it.name, query) }

/** The best match, big: an artist whose name matches, else the first album, else the first song. */
@Composable
private fun TopResult(r: SearchResults, query: String) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val pickSong = LocalPlaySearchSong.current
    val album = r.albums.firstOrNull()
    val song = r.songs.firstOrNull()
    // Artists come first: one whose name is the query or starts with it, or one whose name has
    // it and who made the best song or album match.
    val artist = rankArtists(r.artists, query).firstOrNull { a ->
        artistScore(a.name, query) >= 2 ||
            (artistScore(a.name, query) == 1 && (song?.artistId == a.id || album?.artistId == a.id || song?.artist.equals(a.name, ignoreCase = true)))
    }
    val (title, kind, cover, round, onClick) = when {
        artist != null -> Top(artist.name, "Artist", artist.coverArt, true) { nav.artist(artist.id) }
        album != null && (song == null || album.name.contains(query, ignoreCase = true)) ->
            Top(album.name, "Album · ${album.artist}", album.coverArt, false) { nav.album(album.id) }
        song != null -> Top(song.title, "Song · ${song.artist}", song.coverArt, false) {
            pickSong?.invoke(song) ?: app.player.play(r.songs, 0, source = PlaySource("Search", "“$query”"))
        }
        r.artists.isNotEmpty() -> r.artists.first().let { a -> Top(a.name, "Artist", a.coverArt, true) { nav.artist(a.id) } }
        else -> return
    }
    ResultsHeader("Top result")
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Cover(cover, 92.dp, shape = if (round) CircleShape else MaterialTheme.shapes.small)
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(kind, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private data class Top(val title: String, val kind: String, val cover: String?, val round: Boolean, val onClick: () -> Unit)

/** Genres as coloured tiles, with the vibe mix first when it's set up. */
@Composable
private fun Browse(showVibe: Boolean) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val light = LocalFloeStyle.current.layout.searchField == "light"
    val wash = LocalFloeStyle.current.layout.likedCover == "wash"
    // One album cover per genre, fetched as its tile first shows and kept while you browse.
    val covers = remember { mutableStateMapOf<String, String?>() }
    val genres = rememberLoader { (app.api ?: error("Not signed in.")).genres().filter { it.songCount > 0 || it.albumCount > 0 }.sortedByDescending { it.songCount } }
    LazyVerticalGrid(
        // Two tiles across on a phone.
        GridCells.Adaptive(140.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + LocalBottomInset.current),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showVibe) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (wash) com.floe.app.ui.components.washBrush() else androidx.compose.ui.graphics.Brush.linearGradient(accentColors(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))))
                        .clickable(onClick = nav::vibe)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // On the wash, white reads on both the deep and the pale end.
                    val ink = if (wash) Color.White else MaterialTheme.colorScheme.onPrimary
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ink)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Vibe mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
                        Text("Describe a mood and get a queue from your music", style = MaterialTheme.typography.bodySmall, color = ink)
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Browse all", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        }
        when (val g = genres.value) {
            null -> if (genres.state is com.floe.app.ui.components.Load.Failed) {
                item(span = { GridItemSpan(maxLineSpan) }) { Empty("No genres", "Your server didn't list any genres.") }
            }
            else -> {
                if (g.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Empty("No genres yet", "Genres show up here once your music is tagged with them.")
                }
                items(g, key = { it.name }) { genre ->
                    if (light) {
                        GenreTile(genre.name, covers) { nav.genre(genre.name) }
                        return@items
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(genreColour(genre.name))
                            .clickable { nav.genre(genre.name) }
                            .padding(12.dp),
                    ) {
                        Text(genre.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** A genre in its colour, its name on top and one of its albums tipped into the corner. */
@Composable
private fun GenreTile(name: String, covers: MutableMap<String, String?>, onClick: () -> Unit) {
    val app = LocalFloe.current
    LaunchedEffect(name) {
        if (name !in covers) {
            covers[name] = runCatching { app.api?.albumList(AlbumList.BY_GENRE, size = 1, genre = name)?.firstOrNull()?.coverArt }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .clip(MaterialTheme.shapes.small)
            .background(genreColour(name))
            .clickable(onClick = onClick),
    ) {
        covers[name]?.let { art ->
            Cover(
                art, 60.dp,
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 4.dp)
                    .graphicsLayer { rotationZ = 25f }
                    .shadow(6.dp, RoundedCornerShape(4.dp)),
                shape = RoundedCornerShape(4.dp),
            )
        }
        Text(
            name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 44.dp),
        )
    }
}

/** What you searched for before, newest first, each with a way to forget it. */
@Composable
private fun RecentSearches(recents: List<Recent>, onPick: (Recent) -> Unit, onForget: (Recent) -> Unit) {
    if (recents.isEmpty()) {
        Empty("Find your music", "Search for songs, albums or artists.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        item(key = "h") { Text(if (LocalFloeStyle.current.layout.listHeader == "find") "Recents" else "Recent searches", style = shelfTitleStyle(), modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)) }
        items(recents, key = { it.key }) { q ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(q) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp).animateItem(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (q.kind == Recent.TEXT) {
                    Box(
                        Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    // Artists round, albums and songs square, as on Spotify.
                    Cover(q.cover, 48.dp, shape = if (q.kind == Recent.ARTIST) CircleShape else MaterialTheme.shapes.small)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(q.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (q.subtitle.isNotEmpty()) Text(q.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onForget(q) }) { Icon(Icons.Rounded.Close, contentDescription = "Forget \"${q.title}\"") }
            }
        }
    }
}

/** Plays a song from the search results, keeping it in your recent searches. */
private val LocalPlaySearchSong = androidx.compose.runtime.compositionLocalOf<((Song) -> Unit)?> { null }

/** One of your recent searches: what you typed, or an album, artist or song you opened from the results. */
private class Recent(val kind: String, val id: String, val title: String, val subtitle: String = "", val cover: String? = null, val song: Song? = null) {
    val key get() = if (kind == TEXT) "q:" + title.lowercase() else "$kind:$id"

    /** A line to keep: plain text for what you typed, fields split by tabs for the rest. */
    fun line(): String = if (kind == TEXT) clean(title)
    else listOf(kind, id, title, subtitle, cover.orEmpty(), song?.toJson()?.toString().orEmpty()).joinToString("\t") { clean(it) }

    companion object {
        const val TEXT = "q"
        const val ALBUM = "al"
        const val ARTIST = "ar"
        const val SONG = "so"
        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')
        fun text(q: String) = Recent(TEXT, "", q)
        fun of(a: com.floe.app.api.Album) = Recent(ALBUM, a.id, a.name, "Album • ${a.artist}", a.coverArt)
        fun of(a: com.floe.app.api.Artist) = Recent(ARTIST, a.id, a.name, "Artist", a.coverArt)
        fun of(s: Song) = Recent(SONG, s.id, s.title, "Song • ${s.artist}", s.coverArt, s)
        fun read(line: String): Recent {
            val f = line.split('\t')
            if (f.size < 5) return text(line)
            val song = f.getOrNull(5)?.takeIf { it.isNotEmpty() }?.let { runCatching { Song.from(org.json.JSONObject(it)) }.getOrNull() }
            return Recent(f[0], f[1], f[2], f[3], f[4].ifEmpty { null }, song)
        }
    }
}
