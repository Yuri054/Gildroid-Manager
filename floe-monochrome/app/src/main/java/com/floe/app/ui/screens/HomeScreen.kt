@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import com.floe.app.ui.components.isSource
import com.floe.app.ui.components.roundClickable
import com.floe.app.ui.components.Pill
import com.floe.app.ui.components.fadingEdges
import androidx.compose.foundation.layout.fillMaxHeight
import com.floe.app.ui.components.LikedCover
import com.floe.app.ui.components.LocalBottomInset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.floe.app.ui.theme.LocalFloeStyle
import com.floe.app.ui.components.Avatar
import androidx.compose.ui.graphics.Brush
import com.floe.app.ui.theme.hasGradient
import com.floe.app.ui.theme.accentColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.aspectRatio
import com.floe.app.ui.components.card
import com.floe.app.ui.components.cardLineStyle
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.AlbumList
import com.floe.app.api.Playlist
import com.floe.app.api.Artist
import com.floe.app.ui.components.AlbumCard
import com.floe.app.ui.components.ArtistCard
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BarButton
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.IconCover
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.PlaylistCard
import com.floe.app.ui.components.QuickTile
import com.floe.app.ui.components.HomeSkeleton
import com.floe.app.ui.components.shelfCardWidth
import com.floe.app.ui.components.quickTileHeight
import com.floe.app.ui.components.rememberLoader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import com.floe.app.api.FromPhoneOnly
import com.floe.app.ui.components.shelf
import com.floe.app.ui.theme.TitleFont
import com.floe.app.ui.theme.TitleWeight
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar

/** Shuffles songs from the whole library. */
fun shuffleAll(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.randomSongs(200) }
            .onSuccess { if (it.isEmpty()) app.say("No songs on the server yet.") else app.player.play(it, source = PlaySource("Shuffle", "All your music")) }
            .onFailure { app.say(it.message ?: "Couldn't shuffle your music.") }
    }
}

/** Plays your starred songs, shuffled. */
fun playStarred(app: FloeApp) {
    val api = app.api ?: return
    app.scope.launch {
        runCatching { api.starred().songs }
            .onSuccess { if (it.isEmpty()) app.say("Like songs and they'll play here.") else app.player.play(it, shuffle = true, source = PlaySource("Your library", "Liked songs")) }
            .onFailure { app.say(it.message ?: "Couldn't load your liked songs.") }
    }
}

private class HomeData(
    val recent: List<Album>,
    val newest: List<Album>,
    val frequent: List<Album>,
    val starred: List<Album>,
    val random: List<Album>,
    val playlists: List<Playlist>,
    /** The artists you follow. */
    val followed: List<Artist> = emptyList(),
) {
    /**
     * The artists of [from], in order, once each, leaving out "Various Artists" and the like.
     * Their pictures are the ones the artist list named when Your Library last loaded it, else
     * the server's usual "ar-" id, so Home doesn't fetch every artist on the server for them.
     */
    fun artistsOf(from: List<Album>): List<Artist> = from
        .mapNotNull { a -> a.artistId?.let { id -> Artist(id, a.artist, coverArt = com.floe.app.api.AlbumCovers.ofArtist(id) ?: com.floe.app.api.ServerLinks.artistCover(id)) } }
        .filter { it.name.isNotBlank() && !it.name.startsWith("Various", ignoreCase = true) }
        .distinctBy { it.id }
}

/** What a mixed shelf holds: an album, or an artist in a circle. */
private sealed interface Pick {
    val key: String
    class OfAlbum(val album: Album) : Pick { override val key: String get() = "al-" + album.id }
    class OfArtist(val artist: Artist) : Pick { override val key: String get() = "ar-" + artist.id }
}

private class Tile(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?, val coverArt: String?, val source: PlaySource? = null, val onClick: () -> Unit)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** Whether Discover has picked its albums since Floe started. */
private var discoverPicked = false

/** Quick picks up top, then shelves of albums and playlists. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val loader = rememberLoader {
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            // Newest has to load; the others may fail quietly (an older server, say).
            fun quiet(type: AlbumList) = async { runCatching { api.albumList(type, 20) }.getOrDefault(emptyList()) }
            val newest = async { api.albumList(AlbumList.NEWEST, 20) }
            val recent = quiet(AlbumList.RECENT)
            val frequent = quiet(AlbumList.FREQUENT)
            val starred = quiet(AlbumList.STARRED)
            // Discover picks new albums once a run (or on pull to refresh), then keeps them, so
            // coming back to Home doesn't swap in a shelf of covers that have to load.
            val fromPhone = currentCoroutineContext()[FromPhoneOnly.Key] != null
            val random = if (!discoverPicked) quiet(AlbumList.RANDOM).also { if (!fromPhone) discoverPicked = true } else async {
                runCatching { withContext(FromPhoneOnly) { api.albumList(AlbumList.RANDOM, 20) } }.getOrNull()
                    ?: runCatching { api.albumList(AlbumList.RANDOM, 20) }.getOrDefault(emptyList())
            }
            val playlists = async { runCatching { api.playlists() }.getOrDefault(emptyList()) }
            val followed = async { runCatching { api.starred().artists }.getOrDefault(emptyList()) }
            HomeData(recent.await(), newest.await(), frequent.await(), starred.await(), random.await(), playlists.await(), followed.await())
        }
    }
    val layout = LocalFloeStyle.current.layout
    // With a chips header, Home can show everything, just albums, or just playlists.
    var filter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    // Tapping the Home tab, from Home or anywhere, goes back to All, as on Spotify. Only a tap
    // made after Home appeared counts, so coming back to Home some other way keeps the chip.
    val homeTaps = com.floe.app.ui.components.LocalHomeTaps.current
    var tapsSeen by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(homeTaps) }
    if (homeTaps != tapsSeen) {
        tapsSeen = homeTaps
        filter = HomeFilter.ALL
    }
    val hidden by app.library.hidden.collectAsState()
    // Releases you've marked as wanted from an artist's full discography.
    val wanted by app.wanted.albums.collectAsState()
    var openWorld by remember { mutableStateOf<com.floe.app.api.WorldAlbum?>(null) }
    openWorld?.let { com.floe.app.ui.components.WorldAlbumSheet(it) { openWorld = null } }
    // Home's Rewind tab, once there's a year to look back on.
    val rewindYear = if (layout.chipsHeader) rememberRewindYear() else null
    // As Spotify's: choosing a chip slides the row along so the one before it starts the row.
    val chipScroll = rememberScrollState()
    val chipAt = remember { androidx.compose.runtime.mutableStateMapOf<HomeFilter, Int>() }
    LaunchedEffect(filter) {
        val shown = HomeFilter.entries.filter { it in chipAt }
        val i = shown.indexOf(filter)
        val target = if (i <= 0) 0 else chipAt[shown[i - 1]] ?: 0
        chipScroll.animateScrollTo(target.coerceAtMost(chipScroll.maxValue), androidx.compose.animation.core.tween(350, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    // Spotify's Home doesn't colour what's playing; Floe's does only if you turn it on.
    val highlight by app.settings.homeHighlight.collectAsState()
    val booksOn by app.settings.audiobooks.collectAsState()
    val podcastsOn by app.settings.podcasts.collectAsState()
    val mono by app.settings.monochrome.collectAsState()
    val recents by app.recents.items.collectAsState()
    // New releases from artists you follow, looked for once a day. While Monochrome is on,
    // only ones already on the server show (the Deezer-found ones are off with it).
    val newReleasesAll by app.newReleases.releases.collectAsState()
    val newReleases = if (mono) newReleasesAll.filter { it.albumId != null } else newReleasesAll
    LaunchedEffect(Unit) { app.newReleases.refreshIfDue() }
    // The daylist for this part of the day, from your listening history.
    val playsChanged by app.plays.changes.collectAsState()
    val daylistOn by app.settings.daylist.collectAsState()
    val daylist by androidx.compose.runtime.produceState<com.floe.app.data.Daylist?>(null, playsChanged / 20) {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.floe.app.data.Daylist.of(app.plays.all()) }.getOrNull() }
    }
    // Turning audiobooks off while on their chip goes back to All.
    // Music from Monochrome for you, while it's on: kept on the phone, looked for twice a day
    // or when Home is pulled down; and mixes of what you play, made when they're tapped.
    var forYouTick by remember { mutableStateOf(0) }
    val notAlbums by com.floe.app.data.NotInterested.albums.collectAsState()
    val notArtists by com.floe.app.data.NotInterested.artists.collectAsState()
    // Read here so Home looks again when either changes.
    @Suppress("UNUSED_VARIABLE") val notInterestedCount = notAlbums.size + notArtists.size
    val forYou by androidx.compose.runtime.produceState(remember(mono) { if (mono) com.floe.app.data.ForYou.kept(app) else null }, mono, forYouTick) {
        if (!mono) { value = null; return@produceState }
        value = com.floe.app.data.ForYou.kept(app) ?: value
        value = runCatching { com.floe.app.data.ForYou.load(app, force = forYouTick > 0) }.getOrNull() ?: value
    }
    val mixes by androidx.compose.runtime.produceState(emptyList<com.floe.app.data.ForYou.Mix>(), mono, playsChanged / 20) {
        value = if (mono) com.floe.app.data.ForYou.mixes(com.floe.app.data.Taste.of(app)) else emptyList()
    }
    if (!booksOn && filter == HomeFilter.AUDIOBOOKS) filter = HomeFilter.ALL
    if (!podcastsOn && filter == HomeFilter.PODCASTS) filter = HomeFilter.ALL
    androidx.compose.runtime.CompositionLocalProvider(com.floe.app.ui.components.LocalShowPlaying provides highlight) {
    Column(modifier.fillMaxSize()) {
        if (layout.chipsHeader) {
            Row(
                // Measured against Spotify: a lower bar, a 32dp picture 12dp from the first chip.
                // Measured against Spotify's: the chips run to the screen's right edge (12dp past the
                // last at the end), and fade out over 13dp from the picture's edge as they scroll
                // under it, rather than being cut off.
                Modifier.fillMaxWidth().statusBarsPadding().height(48.dp).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(size = 32.dp)
                Row(
                    Modifier.weight(1f).fillMaxHeight().fadingEdges(chipScroll, start = 13.dp, end = 0.dp).horizontalScroll(chipScroll).padding(start = 12.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeFilter.entries.forEach { f ->
                        if ((f != HomeFilter.REWIND || rewindYear != null) && (f != HomeFilter.AUDIOBOOKS || booksOn) && (f != HomeFilter.PODCASTS || podcastsOn)) Box(Modifier.onPlaced { chipAt[f] = it.positionInParent().x.toInt() }) {
                            if (f == HomeFilter.REWIND) RewindChip(selected = filter == f) { filter = f }
                            else Pill(f.label, selected = filter == f) { filter = f }
                        }
                    }
                }
            }
        } else Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                greeting(),
                // In the theme's gradient, if it has one.
                style = if (hasGradient) {
                    MaterialTheme.typography.headlineSmall.copy(brush = Brush.linearGradient(accentColors(emptyList())))
                } else {
                    MaterialTheme.typography.headlineSmall
                },
                fontFamily = TitleFont,
                fontWeight = TitleWeight,
                modifier = Modifier.weight(1f),
            )
            BarButton(Icons.Outlined.NotificationsNone, "What's New", onClick = nav::whatsNew)
            if (!layout.initialAvatar) BarButton(Icons.Outlined.Settings, "Settings", onClick = nav::settings)
        }
        // Changing chip fades the page out, then the new one in, as Spotify's does.
        androidx.compose.animation.AnimatedContent(
            targetState = filter,
            transitionSpec = {
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(250, delayMillis = 150)) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
            },
            modifier = Modifier.weight(1f),
            label = "home-page",
        ) { page ->
        val albums = page != HomeFilter.PLAYLISTS
        val lists = page != HomeFilter.ALBUMS
        if (page == HomeFilter.REWIND && rewindYear != null) {
            RewindTab(rewindYear, Modifier.fillMaxSize())
            return@AnimatedContent
        }
        if (page == HomeFilter.AUDIOBOOKS) {
            AudiobooksHome(Modifier.fillMaxSize())
            return@AnimatedContent
        }
        if (page == HomeFilter.PODCASTS) {
            PodcastsHome(Modifier.fillMaxSize())
            return@AnimatedContent
        }
        PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = { discoverPicked = false; if (mono) forYouTick++; loader.reload() }, modifier = Modifier.fillMaxSize()) {
            Loaded(loader, loading = { HomeSkeleton(if (albums) 8 else 0) }) { loaded ->
                // Albums you've hidden stay off Home.
                val d = remember(loaded, hidden) {
                    if (hidden.isEmpty()) loaded else {
                        fun List<Album>.shown() = filter { it.id !in hidden }
                        HomeData(loaded.recent.shown(), loaded.newest.shown(), loaded.frequent.shown(), loaded.starred.shown(), loaded.random.shown(), loaded.playlists, loaded.followed)
                    }
                }
                // Shuffle lives on Your Library's sort row in the Spotify-style theme, so an album takes its place.
                val shuffleHere = LocalFloeStyle.current.layout.listHeader != "find"
                val quick = (d.recent.ifEmpty { d.newest }).take(if (shuffleHere) 6 else 7)
                val sideMenu = LocalFloeStyle.current.layout.initialAvatar
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                    if (albums) item(key = "quick") {
                        // Fixed tiles first, then recent albums (or new ones before anything's played).
                        val tiles = buildList {
                            add(Tile("Liked songs", Icons.Rounded.Favorite, null, PlaySource("Your library", "Liked songs")) { playStarred(app) })
                            if (shuffleHere) add(Tile("Shuffle all", com.floe.app.ui.components.FloeIcons.Shuffle, null, PlaySource("Shuffle", "All your music")) { shuffleAll(app) })
                            quick.forEach { a -> add(Tile(a.name, null, a.coverArt, PlaySource("Album", a.name)) { nav.album(a.id) }) }
                        }
                        // Encore, measured against Spotify (2026-12-17): the tiles start 49px (16.3dp) under
                        // the chips, not 36px, and "Jump back in" is 6px further down.
                        Column(
                            Modifier.padding(horizontal = 16.dp).padding(top = if (shuffleHere) 4.dp else 8.33.dp, bottom = if (shuffleHere) 4.dp else 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tiles.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { t ->
                                        QuickTile(t.title, t.onClick, Modifier.weight(1f), current = t.source?.let { isSource(it.kind, it.name) } == true) {
                                            val side = if (LocalFloeStyle.current.layout.filledCards) 56.dp else quickTileHeight()
                                            if (t.icon == Icons.Rounded.Favorite) LikedCover(side) else if (t.icon != null) IconCover(t.icon, side)
                                            else Cover(t.coverArt, side, shape = MaterialTheme.shapes.extraSmall)
                                        }
                                    }
                                    if (pair.size == 1) Box(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    // With a side menu, Rewind lives there instead.
                    if (page == HomeFilter.ALL && !sideMenu) item(key = "rewind") {
                        // In Rewind season, Spotify's big card; the rest of the year, the banner.
                        val month = java.time.LocalDate.now().monthValue
                        if (rewindYear != null && (month == 12 || month == 1)) {
                            RewindHero(rewindYear, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)) { nav.rewind(rewindYear.toString()) }
                        } else RewindBanner(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    if (listOf(d.recent, d.newest, d.random).all { it.isEmpty() }) {
                        item { Empty("No music yet", "Your server has no albums yet, or it's still scanning. Pull down to check again.") }
                    }
                    // Jump back in mixes in the artists of what you've played, in circles, as on Spotify.
                    if (albums && d.recent.isNotEmpty()) {
                        val people = ArrayDeque(d.artistsOf(d.recent).take(6))
                        val mixed = buildList {
                            d.recent.forEachIndexed { i, a ->
                                add(Pick.OfAlbum(a))
                                if (i % 2 == 1) people.removeFirstOrNull()?.let { add(Pick.OfArtist(it)) }
                            }
                        }
                        shelf("recent", "Jump back in", { nav.albums(AlbumList.RECENT.type) }) {
                            items(mixed, key = { it.key }) { p ->
                                when (p) {
                                    is Pick.OfAlbum -> AlbumCard(p.album, width = shelfCardWidth(), labelled = true)
                                    is Pick.OfArtist -> ArtistCard(p.artist, width = shelfCardWidth(), mixed = true)
                                }
                            }
                        }
                    }
                    // As Spotify's "Soundtrack your Wednesday afternoon": the daylist, then mixes of
                    // the artists you play at this time of day.
                    daylist?.takeIf { daylistOn && albums }?.let { dl ->
                        shelf("daylist", "Soundtrack your ${dl.day} ${dl.part}") {
                            item(key = "daylist-card") {
                                MixCard("Your day in a playlist.", width = shelfCardWidth(), onClick = { com.floe.app.data.Daylist.play(app, dl) }) {
                                    DaylistArt(dl.part)
                                }
                            }
                            item(key = "dj-card") {
                                MixCard("Your music, with a word between the sets.", width = shelfCardWidth(), onClick = { app.dj.start() }) { DjArt() }
                            }
                            items(dl.artists, key = { "mix-" + (it.artistId ?: it.artist) }) { a ->
                                MixCard("${a.artist} and more like them", width = shelfCardWidth(), onClick = {
                                    com.floe.app.player.Radio.play(
                                        app,
                                        com.floe.app.player.Radio.of(com.floe.app.api.Artist(a.artistId ?: "", a.artist)),
                                        title = "${a.artist} Mix",
                                    )
                                }) {
                                    Cover(a.coverArt, null, Modifier.matchParentSize(), shape = androidx.compose.ui.graphics.RectangleShape)
                                    MixLabel("${a.artist} Mix")
                                }
                            }
                        }
                    }
                    // Mixes of what you play, from Monochrome's music you haven't heard.
                    if (albums && mixes.isNotEmpty()) {
                        shelf("mono-mixes", "Made for you") {
                            items(mixes, key = { "mono-mix-" + it.name }) { m ->
                                MixCard(m.line, width = shelfCardWidth(), onClick = { com.floe.app.data.ForYou.play(app, m) }) {
                                    Cover(m.coverArt, null, Modifier.matchParentSize(), shape = androidx.compose.ui.graphics.RectangleShape)
                                    MixLabel(m.name)
                                }
                            }
                        }
                    }
                    if (albums) albumShelf("newest", "Recently added", d.newest) { nav.albums(AlbumList.NEWEST.type) }
                    if (albums && newReleases.isNotEmpty()) {
                        shelf("new-releases", "New releases for you", nav::whatsNew) {
                            items(newReleases.take(10), key = { "nr-" + it.key }) { r ->
                                NewReleaseCard(r, width = shelfCardWidth()) {
                                    if (r.albumId != null) nav.album(r.albumId) else r.world?.let { openWorld = it }
                                }
                            }
                        }
                    }
                    forYou?.takeIf { albums }?.let { fy ->
                        // What you've since marked Not interested goes at once.
                        fun shown(list: List<Album>) = list.filter { it.id !in hidden && !com.floe.app.data.NotInterested.blocksAlbum(it) }
                        albumShelf("mono-new", "New on Monochrome" + (fy.newGenre?.let { " in $it" } ?: ""), shown(fy.newAlbums)) {
                            nav.explore(com.floe.app.ui.screens.exploreKey(null, fy.newGenre))
                        }
                        albumShelf("mono-albums", "Albums for you", shown(fy.albums), null)
                        artistShelf("mono-artists", "Artists you might like", fy.artists.filter { !com.floe.app.data.NotInterested.isArtist(it.name) })
                    }
                    if (lists && d.playlists.isNotEmpty()) {
                        shelf("playlists", "Your playlists") {
                            items(d.playlists, key = { it.id }) { PlaylistCard(it, width = shelfCardWidth()) }
                        }
                    }
                    // Spotify's Recents: what you've played from lately, in smaller cards.
                    if (recents.size >= 2) recentsShelf(recents.take(12), d.playlists)
                    if (albums && wanted.isNotEmpty() && !mono) {
                        shelf("wanted", "Albums you want") {
                            items(wanted, key = { "w-" + it.id }) { w ->
                                com.floe.app.ui.components.WorldAlbumCard(w, width = shelfCardWidth()) { openWorld = w }
                            }
                        }
                    }
                    if (albums) {
                        albumShelf("frequent", "Most played", d.frequent) { nav.albums(AlbumList.FREQUENT.type) }
                        // The artists you play most, then the ones you follow that aren't among them.
                        val top = d.artistsOf(d.frequent).take(10)
                        artistShelf("top-artists", "Your top artists", top)
                        artistShelf("followed", "Artists you follow", d.followed.filter { f -> top.none { it.id == f.id } }.take(12))
                        albumShelf("starred", "Liked albums", d.starred) { nav.albums(AlbumList.STARRED.type) }
                        albumShelf("random", "Discover", d.random) { nav.albums(AlbumList.RANDOM.type) }
                        artistShelf("explore", "Artists to explore", d.artistsOf(d.random).filter { a -> top.none { it.id == a.id } }.take(10))
                    }
                    if (!albums && d.playlists.isEmpty()) {
                        item { Empty("No playlists yet", "Make one in Your Library.") }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
        }
    }
    }
}

/**
 * Spotify's Recents shelf, measured from its Home (2026-12-17, 3px a dp): 98dp covers 16dp
 * apart, the heading 31dp over them with Show all at its end, then the name and what it is.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.recentsShelf(
    entries: List<com.floe.app.data.RecentlyPlayed.Entry>,
    playlists: List<com.floe.app.api.Playlist>,
) {
    item(key = "shelf-h-recents") {
        val nav = com.floe.app.ui.components.LocalNav.current
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 25.dp, bottom = 3.7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Recents", style = com.floe.app.ui.components.shelfTitleStyle(), modifier = Modifier.weight(1f))
            Text(
                "Show all",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB3B3B3),
                modifier = Modifier.roundClickable(onClick = nav::library).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
    item(key = "shelf-r-recents") {
        // A row keeps its place by the card it shows first, so something newly played would slip in
        // out of sight to its left: back to the start whenever the latest changes.
        val row = androidx.compose.foundation.lazy.rememberLazyListState()
        val latest = entries.firstOrNull()?.key
        androidx.compose.runtime.LaunchedEffect(latest) { row.scrollToItem(0) }
        androidx.compose.foundation.lazy.LazyRow(Modifier.padding(bottom = 15.dp), state = row, contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(entries, key = { it.key }) { e -> RecentCard(e, playlists.firstOrNull { it.id == e.id }) }
        }
    }
}

@Composable
private fun RecentCard(entry: com.floe.app.data.RecentlyPlayed.Entry, playlist: com.floe.app.api.Playlist?) {
    val nav = com.floe.app.ui.components.LocalNav.current
    val open = {
        when (entry.kind) {
            "liked" -> nav.starredSongs()
            "playlist" -> nav.playlist(entry.id)
            "artist" -> nav.artist(entry.id)
            else -> nav.album(entry.id)
        }
    }
    // 98dp of cover in the card's 8dp frame either side.
    Column(Modifier.width(114.dp).card(onClick = open)) {
        if (entry.kind == "liked") com.floe.app.ui.components.LikedCover(98.dp, shape = MaterialTheme.shapes.medium)
        else Cover(playlist?.coverArt ?: entry.cover, 98.dp, shape = if (entry.kind == "artist") androidx.compose.foundation.shape.CircleShape else MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        Text(
            playlist?.name ?: entry.title,
            style = com.floe.app.ui.components.cardTitleStyle(),
            color = if (isSource(when (entry.kind) { "album" -> "Album"; "liked" -> "Your library"; "artist" -> "Artist"; else -> "Playlist" }, entry.title)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            entry.subtitle,
            style = com.floe.app.ui.components.cardLineStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumShelf(key: String, title: String, albums: List<Album>, onShowAll: (() -> Unit)?) {
    if (albums.isEmpty()) return
    shelf(key, title, onShowAll) {
        items(albums, key = { it.id }) { AlbumCard(it, width = shelfCardWidth()) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.artistShelf(key: String, title: String, artists: List<Artist>) {
    if (artists.size < 2) return
    shelf(key, title) {
        items(artists, key = { it.id }) { ArtistCard(it, width = shelfCardWidth()) }
    }
}

private enum class HomeFilter(val label: String) { ALL("All"), ALBUMS("Albums"), PLAYLISTS("Playlists"), PODCASTS("Podcasts"), AUDIOBOOKS("Audiobooks"), REWIND("Rewind") }

/**
 * A mix card in the daylist's shelf, as Spotify's: a square picture with the mix's name on it,
 * and under it a line about it (no title, the picture has it). Measured on the user's
 * screenshot (2026-12-16): the line 11dp under the picture, two lines at most.
 */
@Composable
private fun MixCard(line: String, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit, art: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Column(Modifier.width(width).card(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium), content = art)
        Spacer(Modifier.height(11.dp))
        Text(line, style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A mix's name over its picture, bottom left in bold white, as Spotify's. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.MixLabel(name: String) {
    Box(
        Modifier.matchParentSize().background(
            Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f)),
        ),
    )
    Text(
        name,
        color = Color.White,
        fontSize = 16.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 10.dp, bottom = 13.dp),
    )
}

/** The DJ's picture: a disc of light on deep blue, and its name. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DjArt() {
    Box(
        Modifier.matchParentSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF123A5C), Color(0xFF071521))))
            val middle = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.42f)
            val r = size.width * 0.27f
            drawCircle(Brush.radialGradient(listOf(Color(0xFF7FE3F5).copy(alpha = 0.55f), Color.Transparent), center = middle, radius = r * 2f), radius = r * 2f, center = middle)
            drawCircle(Brush.linearGradient(listOf(Color(0xFFCBF7FF), Color(0xFF3FA9E0)), start = middle.copy(y = middle.y - r), end = middle.copy(y = middle.y + r)), radius = r, center = middle)
            drawCircle(Color(0xFF0B2338), radius = r * 0.3f, center = middle)
        },
    )
    Text(
        "DJ",
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 13.dp),
    )
}

/**
 * The daylist's picture: a soft glow that changes with the time of day (Spotify's afternoon
 * one, sampled from the user's screenshot, is yellow at the top fading through to blue), and
 * "daylist" bottom left.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DaylistArt(part: String) {
    val stops = when (part) {
        "morning" -> listOf(Color(0xFFFFF1A6), Color(0xFFFFC27A), Color(0xFFF08DB4), Color(0xFF9C7BE0))
        "afternoon" -> listOf(Color(0xFFF7A93B), Color(0xFFF2E24C), Color(0xFF8FB8D8), Color(0xFF2F6AD8))
        "evening" -> listOf(Color(0xFFFFB36B), Color(0xFFE8607E), Color(0xFF8A3D9E), Color(0xFF3B1F78))
        else -> listOf(Color(0xFF8F7BF0), Color(0xFF5643C9), Color(0xFF26278A), Color(0xFF0E1340))
    }
    Box(
        Modifier.matchParentSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(stops[2], stops[3])))
            drawRect(
                Brush.radialGradient(
                    0f to stops[0], 0.3f to stops[1], 0.75f to stops[1].copy(alpha = 0f),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.28f),
                    radius = size.width * 0.62f,
                ),
            )
        },
    )
    Text(
        "daylist",
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 13.dp),
    )
}
