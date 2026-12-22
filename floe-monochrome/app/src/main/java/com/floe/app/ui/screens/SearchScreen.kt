package com.floe.app.ui.screens

import androidx.compose.material.icons.outlined.Radio
import androidx.compose.foundation.layout.width
import com.floe.app.ui.components.roundClickable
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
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
import com.floe.app.ui.components.IconButton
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

private enum class Filter(val label: String) { ALL("All"), SONGS("Songs"), LYRICS("Lyrics"), ALBUMS("Albums"), ARTISTS("Artists"), PODCASTS("Podcasts") }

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
    val podcastsOn by app.settings.podcasts.collectAsState()
    if (!podcastsOn && filter == Filter.PODCASTS) filter = Filter.ALL
    // Shows by that name, asked for only once their pill is chosen; null while they come.
    var shows by remember { mutableStateOf<Result<List<com.floe.app.api.Show>>?>(null) }
    LaunchedEffect(query.trim(), filter) {
        shows = null
        if (filter != Filter.PODCASTS || query.isBlank()) return@LaunchedEffect
        delay(400)
        shows = runCatching { com.floe.app.api.Podcasts.search(query.trim()) }
    }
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
    val mono by app.settings.monochrome.collectAsState()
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
    // Tapping the Search tab while typing goes back to Search's own page, as on Spotify.
    val searchTaps = com.floe.app.ui.components.LocalSearchTaps.current
    var tapsSeen by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(searchTaps) }
    LaunchedEffect(searchTaps) {
        if (searchTaps != tapsSeen) {
            tapsSeen = searchTaps
            leave()
        }
    }

    LaunchedEffect(query, mono) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; lyricHits = emptyList(); worldSongs = emptyList(); worldArtists = emptyList(); problem = null; return@LaunchedEffect }
        delay(300)
        searching = true
        try {
            lyricHits = app.lyricsIndex.search(q)
            worldSongs = emptyList()
            worldArtists = emptyList()
            // Monochrome's catalog is asked alongside the server's; the library snapshot lets
            // its copies of music you already have be left out.
            val monoSearch = if (mono) async { runCatching { com.floe.app.api.Monochrome.search(q) }.getOrNull() } else null
            val library = if (mono) async<List<com.floe.app.api.Song>> { runCatching { app.serverLibrary() }.getOrDefault(emptyList<com.floe.app.api.Song>()) } else null
            val base = app.api?.search(q)
            results = base
            if (mono) {
                val found = monoSearch?.await()
                if (found != null) {
                    // Music on a server and on Monochrome shows once, from whichever comes first
                    // in Settings > Servers (Monochrome is last until it's moved).
                    val s = app.settings
                    fun above(id: String) = s.aboveMonochrome(com.floe.app.api.ServerLinks.keyOf(id))
                    val hidden = app.library.hidden.value
                    val have = com.floe.app.api.Monochrome.ServerLibrary(
                        songs = (library?.await().orEmpty() + base?.songs.orEmpty() + lyricHits.map { it.song }).filter { above(it.id) },
                        albums = base?.albums.orEmpty().filter { above(it.id) } + hidden.values.map { com.floe.app.api.Album(it.id, it.name, it.artist) },
                        artists = base?.artists.orEmpty().filter { above(it.id) },
                    )
                    val monoHas = com.floe.app.api.Monochrome.ServerLibrary(found.songs, found.albums, found.artists, keep = { true })
                    val mine = SearchResults(
                        artists = base?.artists.orEmpty().filter { above(it.id) || !monoHas.hasArtist(it) },
                        albums = base?.albums.orEmpty().filter { above(it.id) || !monoHas.hasAlbum(it) },
                        songs = base?.songs.orEmpty().filter { above(it.id) || !monoHas.hasSong(it) },
                    )
                    val theirs = SearchResults(
                        artists = found.artists.filterNot { have.hasArtist(it) }.take(5),
                        albums = found.albums.filterNot { have.hasAlbum(it) }.take(6),
                        songs = found.songs.filterNot { have.hasSong(it) }.take(10),
                    )
                    // Monochrome's come first when it's ranked above the signed-in server.
                    val (first, second) = if (s.aboveMonochrome("")) mine to theirs else theirs to mine
                    results = SearchResults(
                        artists = first.artists + second.artists,
                        albums = first.albums + second.albums,
                        songs = first.songs + second.songs,
                    )
                }
            } else if (app.settings.searchWorld.value) {
                // After the server's own, so they never hold those up; quietly nothing if it can't be reached.
                val mine = base?.songs.orEmpty() + lyricHits.map { it.song }
                val world = runCatching { com.floe.app.api.WorldSearch.search(q) }.getOrDefault(com.floe.app.api.WorldResults.NONE)
                worldSongs = world.songs.filterNot { com.floe.app.api.MusicBrainz.onServer(it, mine) }.take(15)
                worldArtists = world.artists.filterNot { com.floe.app.api.WorldSearch.onServer(it, base?.artists.orEmpty()) }.take(5)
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

    // Spotify's Search, measured frame by frame (2026-12-17): the title row and 16dp under it
    // (64dp) scroll away with the genres and the field stays 8dp under the status bar. Any scroll
    // back up brings them back first, 1:1 with the finger, before the genres move; no snapping.
    val titleShift = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val titleHeight = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(typing) { titleShift.floatValue = 0f }
    val collapse = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val before = titleShift.floatValue
                titleShift.floatValue = (before + available.y).coerceIn(-titleHeight.intValue.toFloat(), 0f)
                return androidx.compose.ui.geometry.Offset(0f, titleShift.floatValue - before)
            }
        }
    }
    Column(modifier.fillMaxSize().then(if (light) Modifier.nestedScroll(collapse) else Modifier)) {
        if (light) {
            // The status bar's strip stays put, so the title slides up under it.
            AnimatedVisibility(!typing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    Box(
                        Modifier
                            .consumeWindowInsets(WindowInsets.statusBars)
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val p = measurable.measure(constraints)
                                titleHeight.intValue = p.height
                                val shift = titleShift.floatValue.roundToInt()
                                layout(p.width, (p.height + shift).coerceAtLeast(0)) { p.place(0, shift) }
                            },
                    ) {
                        // The 16dp under the title goes with it, so the field ends 8dp under the status bar.
                        Column { TabHeader("Search"); Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        } else {
            AnimatedVisibility(!typing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { TabHeader("Search") }
        }
        if (light) {
            LightSearchField(
                query = query,
                onQuery = { query = it },
                typing = typing,
                searching = searching,
                onBack = ::leave,
                onSearch = { keyboard?.hide(); keepSearch(query) },
                onFocus = { focused = it },
            )
        } else {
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
            // With podcasts on there may be a show by that name, whatever the server has.
            r.isEmpty && lyricHits.isEmpty() && worldSongs.isEmpty() && worldArtists.isEmpty() && !podcastsOn -> Empty("Nothing found", "Nothing on your server${if (mono) " or Monochrome" else ""} matches “${query.trim()}”.")
            else -> {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Filter.entries.filter { it != Filter.PODCASTS || podcastsOn }.forEach { f ->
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
                // Encore, as on Spotify: the green tick by songs you've saved.
                val encoreRows = LocalFloeStyle.current.layout.listHeader == "find"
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
                                    SongRow(song, onClick = { playSong(song) }, showSaved = encoreRows)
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
                            // Free audiobooks whose title or author matches.
                            if (app.settings.audiobooks.value) item(key = "books") { SearchBooks(query.trim()) }
                        }
                        Filter.SONGS -> {
                            items(r.songs, key = { "s-" + it.id }) { song ->
                                SongRow(song, onClick = { playSong(song) }, showSaved = encoreRows)
                            }
                            if (worldSongs.isNotEmpty()) {
                                item(key = "world-h") { ResultsHeader("Not on your server") }
                                items(worldSongs, key = { "w-" + it.id }) { WorldRow(it) }
                            }
                        }
                        Filter.PODCASTS -> Unit
                        Filter.LYRICS -> items(lyricHits, key = { "l-" + it.song.id }) { hit -> LyricRow(hit, query.trim(), lyricHits) }
                        Filter.ALBUMS -> items(r.albums, key = { "al-" + it.id }) { a ->
                            com.floe.app.ui.components.LibraryRow(a.name, "Album · ${a.artist}", onClick = { nav.album(a.id) }) {
                                Cover(a.coverArt, 56.dp, shape = MaterialTheme.shapes.small)
                            }
                        }
                        Filter.ARTISTS -> {
                            items(rankArtists(r.artists, query.trim()), key = { "ar-" + it.id }) { a ->
                                com.floe.app.ui.components.LibraryRow(a.name, "Artist", onClick = { nav.artist(a.id) }, verified = true) {
                                    Cover(a.coverArt, 56.dp, shape = CircleShape)
                                }
                            }
                            if (worldArtists.isNotEmpty()) {
                                item(key = "world-ah") { ResultsHeader("Not on your server") }
                                items(worldArtists, key = { "wa-" + it.id }) { WorldArtistRow(it) }
                            }
                        }
                    }
                    if (filter == Filter.PODCASTS) podcastResults(shows, open = { app.podcasts.remember(it); nav.podcast(it.id) })
                    val empty = when (filter) {
                        // It says so itself.
                        Filter.PODCASTS -> false
                        Filter.SONGS -> r.songs.isEmpty() && worldSongs.isEmpty()
                        Filter.ALBUMS -> r.albums.isEmpty()
                        Filter.ARTISTS -> r.artists.isEmpty() && worldArtists.isEmpty()
                        Filter.LYRICS -> lyricHits.isEmpty()
                        Filter.ALL -> r.isEmpty && lyricHits.isEmpty() && worldSongs.isEmpty() && worldArtists.isEmpty()
                    }
                    if (empty && filter == Filter.LYRICS) item {
                        Empty("No lyrics match", "No song's words have “${query.trim()}” in them. To search more songs' lyrics, collect them in Settings under Search by lyrics.")
                    } else if (empty) item { Empty("Nothing here", if (filter == Filter.ALL) "Nothing on your server${if (mono) " or Monochrome" else ""} matches “${query.trim()}”." else "No ${filter.label.lowercase()} match “${query.trim()}”.") }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (round && LocalFloeStyle.current.layout.listHeader == "find") {
                Spacer(Modifier.width(8.dp))
                com.floe.app.ui.components.VerifiedBadge(size = 16.dp)
            }
        }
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
    val monoGenres = rememberMonochromeGenres()
    var allMono by rememberSaveable { mutableStateOf(false) }
    if (light) {
        SectionedBrowse(showVibe, genres.value, genres.state is com.floe.app.ui.components.Load.Failed, covers)
        return
    }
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
        monochromeExplore(monoGenres, allMono, { allMono = !allMono }) { g ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(genreColour(g.name))
                    .clickable { openExplore(nav, g) }
                    .padding(12.dp),
            ) {
                Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = nav::stations).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Radio stations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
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


/**
 * Monochrome's genres to explore while it's on: Hot & new (everything), then the genres you play
 * most, then the rest. Null while they load, or with Monochrome off.
 */
@Composable
private fun rememberMonochromeGenres(): List<com.floe.app.api.MonochromeDiscover.Genre>? {
    val app = LocalFloe.current
    val mono by app.settings.monochrome.collectAsState()
    val genres by androidx.compose.runtime.produceState<List<com.floe.app.api.MonochromeDiscover.Genre>?>(null, mono) {
        if (!mono) { value = null; return@produceState }
        val all = runCatching { com.floe.app.api.MonochromeDiscover.genres() }.getOrDefault(emptyList())
        val taste = runCatching { com.floe.app.data.Taste.of(app) }.getOrNull()
        val mine = taste?.genres.orEmpty().mapNotNull { com.floe.app.api.MonochromeDiscover.genreFor(it, all) }.distinct()
        value = listOf(com.floe.app.api.MonochromeDiscover.Genre(0, "Hot & new")) + mine + all.filter { it !in mine }
    }
    return genres
}

private fun openExplore(nav: com.floe.app.ui.components.Nav, g: com.floe.app.api.MonochromeDiscover.Genre) =
    nav.explore(if (g.id == 0) exploreKey(null, null) else exploreKey(g.id, g.name))

private suspend fun MonochromeDiscoverCover(id: Int): String? = com.floe.app.api.MonochromeDiscover.keptCover(id)

/** Search's Explore Monochrome section: its heading, then six genres (or all of them), each drawn by [tile]. */
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.monochromeExplore(
    genres: List<com.floe.app.api.MonochromeDiscover.Genre>?,
    all: Boolean,
    toggle: () -> Unit,
    tile: @Composable (com.floe.app.api.MonochromeDiscover.Genre) -> Unit,
) {
    if (genres.isNullOrEmpty()) return
    val many = genres.size > 6
    item(key = "mono-explore-title", span = { GridItemSpan(maxLineSpan) }) {
        BrowseHeading("Explore Monochrome", if (many) (if (all) "Show less" else "See all") else null, toggle)
    }
    items(if (all) genres else genres.take(6), key = { "mono:" + it.id }) { tile(it) }
}

// Spotify's browse colours, near enough: the top tiles and the year's own.
private val TILE_PINK = Color(0xFFDC148C)
private val TILE_GREEN = Color(0xFF006450)
private val TILE_NAVY = Color(0xFF1E3264)
private val TILE_VIOLET = Color(0xFF8400E7)
private val TILE_LILAC = Color(0xFF9C7FC7)
private val TILE_ORANGE = Color(0xFFE8730A)
/** Spotify's Wrapped tiles: #1F1F1F, measured 2026-12-17. */
private val TILE_WRAPPED = Color(0xFF1F1F1F)
private val TILE_RED = Color(0xFFE91429)
private val TILE_BLUE = Color(0xFF0D72EA)
private val TILE_TEAL = Color(0xFF27856A)

private class BrowseTile(val key: String, val title: String, val colour: Color, val cover: suspend () -> String?, val onClick: () -> Unit)

/**
 * Search's browse page as Spotify lays it out: short tiles first, a row of tall cards to
 * discover genres, your year, more lists, then the genres two by two, with See all.
 * Measured: tiles 156dp across with 16dp between; the first ones 67dp tall, the rest 100dp;
 * cards 119 by 172dp.
 */
@Composable
private fun SectionedBrowse(showVibe: Boolean, genres: List<com.floe.app.api.Genre>?, failed: Boolean, covers: MutableMap<String, String?>) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val year = remember { java.time.Year.now().value.toString() }
    val month = remember { java.time.YearMonth.now().toString() }
    var allGenres by rememberSaveable { mutableStateOf(false) }
    var allBooks by rememberSaveable { mutableStateOf(false) }
    val booksOn by app.settings.audiobooks.collectAsState()
    val podcastsOn by app.settings.podcasts.collectAsState()
    fun firstCover(list: AlbumList, at: Int = 0): suspend () -> String? = { app.api?.albumList(list, size = at + 1)?.getOrNull(at)?.coverArt }
    val top = buildList {
        add(BrowseTile("newest", "Recently added", TILE_PINK, firstCover(AlbumList.NEWEST)) { nav.albums(AlbumList.NEWEST.type) })
        add(BrowseTile("frequent", "Most played", TILE_GREEN, firstCover(AlbumList.FREQUENT)) { nav.albums(AlbumList.FREQUENT.type) })
        // Spotify puts Audiobooks here; Recently played stays on Home and in Your Library.
        if (booksOn) add(BrowseTile("audiobooks", "Audiobooks", TILE_NAVY, { com.floe.app.api.Audiobooks.books(rows = 1).firstOrNull()?.cover }) { nav.books("all") })
        else add(BrowseTile("recent", "Recently played", TILE_NAVY, firstCover(AlbumList.RECENT)) { nav.albums(AlbumList.RECENT.type) })
        // Spotify's Podcasts tile: shows you follow and the charts, from Apple's directory.
        if (podcastsOn) add(BrowseTile("podcasts", "Podcasts", TILE_TEAL, {
            app.podcasts.followed.value.firstOrNull()?.show?.artwork
                ?: com.floe.app.api.Podcasts.top(java.util.Locale.getDefault().country.ifEmpty { "US" }).firstOrNull()?.artwork
        }) { nav.podcasts() })
        // Your server's internet radio stations.
        add(BrowseTile("stations", "Radio stations", TILE_LILAC, { null }) { nav.stations() })
        add(BrowseTile("liked", "Liked songs", TILE_VIOLET, firstCover(AlbumList.STARRED)) { nav.starredSongs() })
        if (showVibe) add(BrowseTile("vibe", "Made For You", TILE_LILAC, firstCover(AlbumList.RANDOM)) { nav.vibe() })
    }
    val yours = listOf(
        // As Spotify's Wrapped tiles (2026-12-17): dark grey, the cover's colours do the rest.
        BrowseTile("rewind", "$year Rewind", TILE_WRAPPED, firstCover(AlbumList.FREQUENT, 1)) { nav.rewind(year) },
        BrowseTile("month", "This month", TILE_WRAPPED, firstCover(AlbumList.FREQUENT, 2)) { nav.rewind(month) },
        BrowseTile("stats", "Your listening", TILE_WRAPPED, firstCover(AlbumList.RECENT, 1)) { nav.stats() },
        BrowseTile("collection", "Your collection", TILE_WRAPPED, firstCover(AlbumList.NEWEST, 1)) { nav.collection() },
    )
    val more = listOf(
        BrowseTile("random", "Discover", TILE_LILAC, firstCover(AlbumList.RANDOM, 1)) { nav.albums(AlbumList.RANDOM.type) },
        BrowseTile("az", "A to Z", TILE_NAVY, firstCover(AlbumList.BY_NAME)) { nav.albums(AlbumList.BY_NAME.type) },
        BrowseTile("byartist", "By artist", TILE_PINK, firstCover(AlbumList.BY_ARTIST)) { nav.albums(AlbumList.BY_ARTIST.type) },
        BrowseTile("starred", "Liked albums", TILE_VIOLET, firstCover(AlbumList.STARRED, 1)) { nav.albums(AlbumList.STARRED.type) },
    )
    val monoGenres = rememberMonochromeGenres()
    var allMono by rememberSaveable { mutableStateOf(false) }
    // A handful of the bigger genres to discover, picked afresh each time you come to Search.
    val discover = remember(genres) { genres.orEmpty().take(30).shuffled().take(8) }
    // Artists already on a Discover card, so the next card picks someone else.
    val discoverArtists = remember(genres) { HashSet<String>() }
    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp + LocalBottomInset.current),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(top, key = { it.key }) { TiltTile(it.title, it.colour, 68.dp, "top:" + it.key, covers, it.cover, it.onClick) }
        if (discover.isNotEmpty()) {
            item(key = "discover-title", span = { GridItemSpan(maxLineSpan) }) { BrowseHeading("Discover something new") }
            item(key = "discover", span = { GridItemSpan(maxLineSpan) }) {
                androidx.compose.foundation.lazy.LazyRow(
                    // Measured against Spotify's (2026-12-17): the cards 77px (25.7dp) apart, and the
                    // row cut off at the grid's 16dp margins rather than running to the screen's edges.
                    // Spotify's cards start 7dp further under the heading than the grid's gap.
                    Modifier.fillMaxWidth().padding(top = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(25.7.dp),
                ) {
                    items(discover, key = { it.name }) { g -> DiscoverCard(g.name, covers, discoverArtists) { nav.genrePreview(g.name, covers["discover:${g.name}"]) } }
                }
            }
        }
        monochromeExplore(monoGenres, allMono, { allMono = !allMono }) { g ->
            TiltTile(g.name, genreColour(g.name), 100.dp, "mono:" + g.id, covers, { MonochromeDiscoverCover(g.id) }) { openExplore(nav, g) }
        }
        item(key = "yours-title", span = { GridItemSpan(maxLineSpan) }) { BrowseHeading("Your $year") }
        items(yours, key = { it.key }) { TiltTile(it.title, it.colour, 100.dp, "top:" + it.key, covers, it.cover, it.onClick) }
        item(key = "more-title", span = { GridItemSpan(maxLineSpan) }) { BrowseHeading("More for you") }
        items(more, key = { it.key }) { TiltTile(it.title, it.colour, 100.dp, "top:" + it.key, covers, it.cover, it.onClick) }
        // Free audiobooks from LibriVox, as Spotify has its Audiobooks: the charts, then by subject.
        if (booksOn) {
            val subjects = com.floe.app.api.Audiobooks.subjects
            item(key = "books-title", span = { GridItemSpan(maxLineSpan) }) {
                BrowseHeading("Audiobooks", if (allBooks) "Show less" else "See all") { allBooks = !allBooks }
            }
            item(key = "books-popular") {
                TiltTile("Audiobook charts", TILE_NAVY, 100.dp, "books:popular", covers, { com.floe.app.api.Audiobooks.books(rows = 1).firstOrNull()?.cover }) { nav.books("popular") }
            }
            items(if (allBooks) subjects else subjects.take(5), key = { "books:" + it.first }) { (name, query) ->
                TiltTile(name, genreColour(name), 100.dp, "books:$name", covers, { com.floe.app.api.Audiobooks.books(subject = query, rows = 1).firstOrNull()?.cover }) { nav.books(name) }
            }
        }
        when {
            genres == null -> if (failed) item(span = { GridItemSpan(maxLineSpan) }) { Empty("No genres", "Your server didn't list any genres.") }
            genres.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { Empty("No genres yet", "Genres show up here once your music is tagged with them.") }
            else -> {
                val many = genres.size > 6
                item(key = "genres-title", span = { GridItemSpan(maxLineSpan) }) {
                    BrowseHeading("Genres", if (many) (if (allGenres) "Show less" else "See all") else null) { allGenres = !allGenres }
                }
                items(if (allGenres) genres else genres.take(6), key = { "g:" + it.name }) { g ->
                    TiltTile(g.name, genreColour(g.name), 100.dp, g.name, covers, { app.api?.albumList(AlbumList.BY_GENRE, size = 1, genre = g.name)?.firstOrNull()?.coverArt }) { nav.genre(g.name) }
                }
            }
        }
    }
}

/** A section's title, and Spotify's small See all at the other end. */
@Composable
private fun BrowseHeading(title: String, action: String? = null, onAction: () -> Unit = {}) {
    // Spotify's headings sit 21dp under the tiles above: just the grid's 16dp gap.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = shelfTitleStyle(), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB3B3B3),
                modifier = Modifier.roundClickable(onClick = onAction).padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

/** A coloured tile, its name hyphenated down the left and a cover tipped into the corner. */
@Composable
private fun TiltTile(
    title: String,
    colour: Color,
    height: androidx.compose.ui.unit.Dp,
    key: String,
    covers: MutableMap<String, String?>,
    cover: suspend () -> String?,
    onClick: () -> Unit,
) {
    LaunchedEffect(key) { if (key !in covers) covers[key] = runCatching { cover() }.getOrNull() }
    val tall = height > 80.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(colour)
            .clickable(onClick = onClick),
    ) {
        covers[key]?.let { art ->
            // Measured against Spotify's (2026-12-17), turned 25°: on the 68dp tiles a 61dp cover,
            // its top corner 6.7dp under the tile's top and 40dp in from its right edge; on the
            // 100dp ones an 84dp cover, its top corner 17.5dp down and 36dp in.
            Cover(
                art, if (tall) 84.dp else 61.dp,
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = if (tall) 25.9.dp else 5.5.dp, y = if (tall) 14.3.dp else 10.4.dp)
                    .graphicsLayer { rotationZ = 25f }
                    .shadow(6.dp, RoundedCornerShape(4.dp)),
                shape = RoundedCornerShape(4.dp),
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                // Spotify's tall tiles: 22dp lines, in a narrow column ("2026 / in / Music").
                lineHeight = if (tall) 22.sp else 21.sp,
                hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
                lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph,
            ),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = if (tall) 3 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(if (tall) 0.4f else 0.62f).padding(start = 8.dp, top = 10.dp),
        )
    }
}

/** A tall card to discover a genre by: one of its covers, the genre's tag along the bottom. */
@Composable
private fun DiscoverCard(genre: String, covers: MutableMap<String, String?>, taken: MutableSet<String>, onClick: () -> Unit) {
    val app = LocalFloe.current
    val key = "discover:$genre"
    LaunchedEffect(key) {
        if (key !in covers) covers[key] = runCatching {
            // A random artist of the genre, then one of their albums, so an artist with thirty
            // albums is as likely as one with one; one not on another card if there is one.
            val byArtist = app.api?.albumList(AlbumList.BY_GENRE, size = 500, genre = genre).orEmpty()
                .groupBy { it.artistId ?: it.artist }
            val artist = byArtist.keys.filter { it !in taken }.randomOrNull() ?: byArtist.keys.randomOrNull()
            artist?.let { taken += it }
            byArtist[artist]?.randomOrNull()?.coverArt
        }.getOrNull()
    }
    Box(
        Modifier
            .size(width = 119.dp, height = 172.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(genreColour(genre))
            .clickable(onClick = onClick),
    ) {
        covers[key]?.let { Cover(it, null, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp)) }
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))),
        )
        Text(
            "#" + genre.lowercase(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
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

/**
 * The light-field themes' search field. At rest it is white with a magnifier; while you search
 * it becomes Spotify's header, measured off it: a #1F1F1F bar 48dp under the status bar, the back
 * arrow centred 24dp in, and a 32dp grey pill from 48dp in to 16dp from the edge, its words 14dp in.
 */
@Composable
private fun LightSearchField(
    query: String,
    onQuery: (String) -> Unit,
    typing: Boolean,
    searching: Boolean,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    val bar by androidx.compose.animation.animateColorAsState(if (typing) Color(0xFF1F1F1F) else Color.Transparent, label = "bar")
    val height by androidx.compose.animation.core.animateDpAsState(if (typing) 32.dp else 48.dp, label = "field")
    val ink = if (typing) MaterialTheme.colorScheme.onSurface else Color(0xFF121212)
    Row(
        Modifier
            .fillMaxWidth()
            .background(bar)
            .then(if (typing) Modifier.statusBarsPadding().height(48.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(typing, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
            // Spotify's arrow: 15dp across and tall, in a thinner line than Material's.
            val arrowInk = MaterialTheme.colorScheme.onSurface
            Box(
                Modifier.size(48.dp).roundClickable(onClick = onBack).semantics { contentDescription = "Stop searching" },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Canvas(Modifier.size(15.dp)) {
                    val w = 1.6.dp.toPx()
                    val half = w / 2f
                    val mid = size.height / 2f
                    val tip = androidx.compose.ui.geometry.Offset(half, mid)
                    val cap = androidx.compose.ui.graphics.StrokeCap.Round
                    drawLine(arrowInk, tip, androidx.compose.ui.geometry.Offset(size.width - half, mid), w, cap)
                    drawLine(arrowInk, tip, androidx.compose.ui.geometry.Offset(size.width / 2f, half), w, cap)
                    drawLine(arrowInk, tip, androidx.compose.ui.geometry.Offset(size.width / 2f, size.height - half), w, cap)
                }
            }
        }
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(if (typing) MaterialTheme.colorScheme.primary else ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier
                .weight(1f)
                // Spotify's box: 48dp, 24dp under the title's row, its tiles 17dp under it.
                .padding(start = if (typing) 0.dp else 16.dp, end = 16.dp, top = if (typing) 0.dp else 8.dp, bottom = if (typing) 0.dp else 12.7.dp)
                .height(height)
                .onFocusChanged { onFocus(it.isFocused) },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxSize()
                        .clip(if (typing) CircleShape else MaterialTheme.shapes.small)
                        .background(if (typing) Color(0xFF363636) else Color.White),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (typing) {
                        Spacer(Modifier.width(14.dp))
                    } else {
                        // Spotify's magnifier is larger, 20.7dp, 9.3dp in, with its words 40.7dp in.
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = ink, modifier = Modifier.padding(start = 6.dp).size(28.dp))
                        Spacer(Modifier.width(6.7.dp))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "What do you want to listen to?",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (typing) null else FontWeight.SemiBold,
                                color = if (typing) Color(0xFFB3B3B3) else Color(0xFF535353),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                    when {
                        searching -> CircularProgressIndicator(Modifier.padding(horizontal = 10.dp).size(if (typing) 16.dp else 20.dp), strokeWidth = 2.dp, color = ink)
                        query.isNotEmpty() -> Box(
                            Modifier.size(if (typing) 32.dp else 48.dp).roundClickable { onQuery("") },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = ink, modifier = Modifier.size(if (typing) 20.dp else 24.dp)) }
                        else -> Spacer(Modifier.width(12.dp))
                    }
                }
            },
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
    val app = LocalFloe.current
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    // What's liked on the server, for the plus or the tick by albums and songs.
    val liked by androidx.compose.runtime.produceState<Set<String>>(emptySet(), encore) {
        if (encore) value = runCatching { app.api?.starred() }.getOrNull()?.let { s -> (s.albums.map { it.id } + s.songs.map { it.id }).toSet() }.orEmpty()
    }
    val inPlaylists by app.inPlaylists.collectAsState()
    LaunchedEffect(encore) { if (encore) app.loadInPlaylists() }
    var savedIn by remember { mutableStateOf<Song?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        // Encore, measured against Spotify: "Recents" a size up, 21dp under the bar; rows 64dp apart.
        item(key = "h") {
            Text(
                if (encore) "Recents" else "Recent searches",
                style = if (encore) shelfTitleStyle().copy(fontSize = 23.sp, lineHeight = 30.sp) else shelfTitleStyle(),
                modifier = Modifier.padding(start = 16.dp, top = if (encore) 13.dp else 16.dp, bottom = if (encore) 5.dp else 8.dp),
            )
        }
        items(recents, key = { it.key }) { q ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(q) }
                    .padding(start = 16.dp, end = if (encore) 0.dp else 4.dp, top = if (encore) 8.dp else 6.dp, bottom = if (encore) 8.dp else 6.dp)
                    .animateItem(),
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
                Spacer(Modifier.width(if (encore) 12.dp else 14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            q.title,
                            style = if (encore) MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp) else MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (encore && q.kind == Recent.ARTIST) {
                            Spacer(Modifier.width(6.dp))
                            com.floe.app.ui.components.VerifiedBadge()
                        }
                    }
                    if (q.subtitle.isNotEmpty()) Text(q.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // Monochrome's music can't be saved to the server's library, so no plus by it.
                if (encore && (q.kind == Recent.ALBUM || q.kind == Recent.SONG) && !com.floe.app.api.Monochrome.isId(q.id)) {
                    // As on Spotify: a plus to save it, or the green tick once it's saved.
                    val isSong = q.kind == Recent.SONG
                    val starredNow = com.floe.app.ui.components.starred(q.id, q.id in liked)
                    val saved = starredNow || (isSong && inPlaylists?.get(q.id).isNullOrEmpty() == false)
                    Box(
                        Modifier.size(48.dp).roundClickable {
                            when {
                                isSong && saved -> savedIn = q.song
                                else -> app.setStarred(q.id, if (isSong) com.floe.app.api.StarKind.SONG else com.floe.app.api.StarKind.ALBUM, !saved, q.song)
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        com.floe.app.ui.components.PlusCheck(
                            saved,
                            size = 15.dp,
                            contentDescription = if (saved) "Saved: ${q.title}" else "Save ${q.title}",
                            ring = Color(0xFFB3B3B3),
                        )
                    }
                }
                if (encore) {
                    // Spotify's cross: thin and grey.
                    Box(Modifier.size(48.dp).roundClickable { onForget(q) }.semantics { contentDescription = "Forget \"${q.title}\"" }, contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Canvas(Modifier.size(13.dp)) {
                            val w = 1.5.dp.toPx()
                            val grey = Color(0xFFB3B3B3)
                            drawLine(grey, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, size.height), w)
                            drawLine(grey, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), w)
                        }
                    }
                } else {
                    IconButton(onClick = { onForget(q) }) { Icon(Icons.Rounded.Close, contentDescription = "Forget \"${q.title}\"") }
                }
            }
        }
    }
    savedIn?.let { song -> com.floe.app.ui.components.AddToPlaylistDialog(listOf(song), onDone = { savedIn = null }) }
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
