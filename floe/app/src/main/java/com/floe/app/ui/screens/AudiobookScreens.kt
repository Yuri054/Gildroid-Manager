package com.floe.app.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.FloeApp
import com.floe.app.api.Audiobooks
import com.floe.app.api.Book
import com.floe.app.api.BookDetail
import com.floe.app.player.PlaySource
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.Cover
import com.floe.app.ui.components.Empty
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.ShowAllCard
import com.floe.app.ui.components.cardLineStyle
import com.floe.app.ui.components.cardTitleStyle
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelfCardWidth
import com.floe.app.ui.components.shelfTitleStyle
import com.floe.app.ui.theme.LocalFloeStyle

/*
 * Free audiobooks: LibriVox's public-domain recordings from the Internet Archive
 * ([Audiobooks]). Home's Audiobooks chip, Search's Audiobooks tiles, a list of books, and a
 * book's own page with its chapters. A book carries on where you stopped ([FloeApp.books]).
 */

/** What [BooksScreen] shows for a key: the charts, a subject, or books matching some words. */
private fun booksTitle(key: String): String = when {
    key == "popular" -> "Audiobook charts"
    key.startsWith("search:") -> "\"" + key.removePrefix("search:") + "\""
    else -> key
}

private suspend fun booksFor(key: String, page: Int): List<Book> = when {
    key == "popular" -> Audiobooks.books(page = page)
    key.startsWith("search:") -> Audiobooks.books(words = key.removePrefix("search:"), page = page)
    else -> Audiobooks.books(subject = Audiobooks.subjects.firstOrNull { it.first == key }?.second, page = page)
}

/**
 * Plays [detail] from where you stopped in it, or from [chapter]'s start (where you stopped,
 * if that's the chapter you were in).
 */
fun playBook(app: FloeApp, detail: BookDetail, chapter: Int? = null) {
    val songs = Audiobooks.songs(detail)
    if (songs.isEmpty()) {
        app.say("This book has no chapters to play")
        return
    }
    val place = app.books.of(detail.book.id)?.takeIf { !it.finished }
    val at = (chapter ?: place?.chapter ?: 0).coerceIn(0, songs.lastIndex)
    val from = if (place != null && place.chapter == at) place.positionMs else 0L
    app.player.play(songs, at, source = PlaySource("Audiobook", detail.book.title), startMs = from)
}

/** A list of books: the charts, a subject's, or those matching what you searched for. */
@Composable
fun BooksScreen(key: String) {
    // Search's Audiobooks tile: the same shelves as Home's Audiobooks chip, on a page of their own.
    if (key == "all") {
        Column(Modifier.fillMaxSize()) {
            BackBar("Audiobooks", centred = true)
            AudiobooksHome(Modifier.weight(1f))
        }
        return
    }
    val nav = LocalNav.current
    val books = remember(key) { mutableStateListOf<Book>() }
    var page by rememberSaveable(key) { mutableStateOf(1) }
    var loading by remember(key) { mutableStateOf(true) }
    var failed by remember(key) { mutableStateOf<String?>(null) }
    var more by remember(key) { mutableStateOf(true) }
    var tries by remember(key) { mutableStateOf(0) }
    LaunchedEffect(key, page, tries) {
        loading = true
        runCatching { booksFor(key, page) }
            .onSuccess { got ->
                val have = books.map { it.id }.toSet()
                books.addAll(got.filter { it.id !in have })
                more = got.size >= 30
                failed = null
            }
            .onFailure { failed = it.message ?: "Couldn't reach the Internet Archive." }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        BackBar(booksTitle(key))
        when {
            books.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            books.isEmpty() && failed != null -> com.floe.app.ui.components.Problem(failed!!, onRetry = { tries++ })
            books.isEmpty() -> Empty("No books found", "Try other words. These are free public-domain recordings from LibriVox, mostly books from before 1930.")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                items(books, key = { it.id }) { b -> BookRow(b) { nav.book(b.id) } }
                if (more) item(key = "more") {
                    LaunchedEffect(books.size) { if (!loading) page++ }
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                }
                item(key = "credit") { Credit() }
            }
        }
    }
}

/** A book in a list, as Spotify lists audiobooks: cover, title, "Audiobook • author", a little of what it's about, and how long. */
@Composable
fun BookRow(book: Book, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Cover(book.cover, 56.dp, shape = RoundedCornerShape(4.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf("Audiobook", book.author).filter { it.isNotEmpty() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (book.description.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(book.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val length = Audiobooks.runtimeText(book.runtime)
            if (length.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(length, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A book on a shelf: its cover, title and author. */
@Composable
fun BookCard(book: Book, width: Dp, progress: Float? = null, onClick: () -> Unit) {
    Column(Modifier.width(width).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(8.dp)) {
        Cover(book.cover, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium)
        if (progress != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, style = cardTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (book.author.isNotEmpty()) Text(book.author, style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A shelf of books that loads its own, with its heading and Show all. */
@Composable
private fun BookShelf(title: String, key: String) {
    val nav = LocalNav.current
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    var books by remember(key) { mutableStateOf<List<Book>?>(null) }
    LaunchedEffect(key) { books = runCatching { booksFor(key, 1).take(12) }.getOrDefault(emptyList()) }
    val shown = books
    if (shown != null && shown.isEmpty()) return
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = if (encore) 25.dp else 20.dp, bottom = if (encore) 0.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = shelfTitleStyle(), modifier = Modifier.weight(1f))
            if (!encore) TextButton(onClick = { nav.books(key) }) { Text("Show all", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
        }
        val width = shelfCardWidth()
        if (shown == null) {
            // Room for the covers while they come.
            Box(Modifier.fillMaxWidth().height(width + 56.dp))
        } else LazyRow(Modifier.padding(bottom = if (encore) 15.dp else 0.dp), contentPadding = PaddingValues(horizontal = if (encore) 8.dp else 10.dp)) {
            items(shown, key = { it.id }) { b -> BookCard(b, width) { nav.book(b.id) } }
            if (encore) item(key = "show-all") { ShowAllCard { nav.books(key) } }
        }
    }
}

/**
 * Home's Audiobooks chip: the books you're listening to, then the charts and shelves by
 * subject, all free from LibriVox.
 */
@Composable
fun AudiobooksHome(modifier: Modifier = Modifier) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val places by app.books.places.collectAsState()
    val going = places.filter { !it.finished }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        if (going.isNotEmpty()) {
            item(key = "going-h") {
                Text(
                    "Continue listening", style = shelfTitleStyle(),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (LocalFloeStyle.current.layout.listHeader == "find") 25.dp else 20.dp),
                )
            }
            item(key = "going") {
                val width = shelfCardWidth()
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(going, key = { it.bookId }) { p ->
                        BookCard(Book(p.bookId, p.title, p.author), width) { nav.book(p.bookId) }
                    }
                }
            }
        }
        item(key = "popular") { BookShelf("Popular audiobooks", "popular") }
        Audiobooks.subjects.forEach { (name, _) ->
            item(key = "s-$name") { BookShelf(name, name) }
        }
        item(key = "credit") { Credit() }
    }
}

/** Where the books come from. */
@Composable
private fun Credit() {
    Text(
        "Free public-domain recordings by LibriVox volunteers, from the Internet Archive.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

/** A book's page: its cover, what it's about, a play button that carries on where you stopped, and its chapters. */
@Composable
fun BookScreen(id: String) {
    val app = LocalFloe.current
    val loader = rememberLoader(id) { Audiobooks.book(id) }
    val state by app.player.state.collectAsState()
    val places by app.books.places.collectAsState()
    val place = places.firstOrNull { it.bookId == id }
    Column(Modifier.fillMaxSize()) {
        BackBar(loader.value?.book?.title.orEmpty(), centred = true)
        Loaded(loader) { detail ->
            val book = detail.book
            val current = state.current?.takeIf { Audiobooks.isBook(it.id) && Audiobooks.bookOf(it.id) == id }
            val playingThis = current != null && state.playing
            var more by rememberSaveable(id) { mutableStateOf(false) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                item(key = "head") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Cover(book.cover, 220.dp, shape = RoundedCornerShape(6.dp))
                        Spacer(Modifier.height(20.dp))
                        Text(book.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (book.author.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(book.author, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            listOfNotNull(
                                "Audiobook",
                                Audiobooks.runtimeText(book.runtime).ifEmpty { null },
                                com.floe.app.ui.components.plural(detail.chapters.size, "chapter"),
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        // One big button: play from where you stopped, or pause what's playing of it.
                        val resume = place != null && !place.finished && (place.chapter > 0 || place.positionMs > 0)
                        Row(
                            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                                .clickable { if (current != null) app.player.toggle() else playBook(app, detail) }
                                .padding(horizontal = 28.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (playingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    playingThis -> "Pause"
                                    current != null || resume -> "Resume"
                                    else -> "Play"
                                },
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        // Add to Your Library and download, under the play button.
                        val saved by app.savedBooks.books.collectAsState()
                        val isSaved = saved.any { it.book.id == id }
                        val songs = remember(detail) { Audiobooks.songs(detail) }
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.IconButton(onClick = {
                                if (isSaved) { app.savedBooks.remove(id); app.say("Removed from Your Library") }
                                else { app.savedBooks.add(book); app.say("Added to Your Library") }
                            }) {
                                com.floe.app.ui.components.PlusCheck(
                                    isSaved,
                                    size = 25.dp,
                                    contentDescription = if (isSaved) "Remove from Your Library" else "Add to Your Library",
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            com.floe.app.ui.components.DownloadButton("book:$id", songs)
                        }
                        if (place != null && current == null) {
                            Text(
                                if (place.finished) "Finished" else "Chapter ${place.chapter + 1} of ${detail.chapters.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            TextButton(onClick = { app.books.forget(id); playBook(app, detail, 0) }) {
                                Text("Start from the beginning", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (book.description.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                book.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (more) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clickable { more = !more },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
                item(key = "chapters-h") {
                    Text("Chapters", style = shelfTitleStyle(), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                itemsIndexed(detail.chapters, key = { _, c -> c.file }) { i, c ->
                    val now = current?.track == i + 1
                    // Chapters before where you are count as heard.
                    val heard = place != null && (place.finished || i < place.chapter)
                    Row(
                        Modifier.fillMaxWidth().clickable { playBook(app, detail, i) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${i + 1}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(32.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = when {
                                    now -> MaterialTheme.colorScheme.primary
                                    heard -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (c.seconds > 0) {
                                Text(
                                    Audiobooks.runtimeText(c.seconds.toString()).ifEmpty { "${c.seconds} s" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item(key = "credit") { Credit() }
            }
        }
    }
}

/** Search's free audiobooks for [words]: the first few, and See all. */
@Composable
fun SearchBooks(words: String) {
    val nav = LocalNav.current
    var books by remember(words) { mutableStateOf<List<Book>>(emptyList()) }
    LaunchedEffect(words) {
        // Only once typing pauses.
        kotlinx.coroutines.delay(500)
        books = if (words.length < 3) emptyList() else runCatching { Audiobooks.books(words = words, rows = 10) }.getOrDefault(emptyList())
    }
    if (books.isEmpty()) return
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Audiobooks", style = shelfTitleStyle(), modifier = Modifier.weight(1f))
            if (books.size > 3) TextButton(onClick = { nav.books("search:$words") }) {
                Text("See all", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        }
        books.take(3).forEach { b -> BookRow(b) { nav.book(b.id) } }
    }
}
