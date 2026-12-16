package com.floe.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.CreditSection
import com.floe.app.api.Credits
import com.floe.app.api.Song
import com.floe.app.api.SongCredits
import com.floe.app.api.StarKind
import kotlinx.coroutines.launch

/** [song]'s credits: null while they're looked up, [SongCredits.NONE] when there are none. */
@Composable
fun rememberCredits(song: Song): SongCredits? {
    var credits by remember(song.id) { mutableStateOf<SongCredits?>(null) }
    LaunchedEffect(song.id) { credits = Credits.of(song) ?: SongCredits.NONE }
    return credits
}

/**
 * The player's Credits card, measured against Spotify's (the user's screenshot, 2026-12-16): the
 * same width as About the artist, 24dp inside; "Credits" bold with a green "Show all"; the main
 * artist with Follow, then the next two people with all their roles on one grey line.
 */
@Composable
fun CreditsCard(song: Song, credits: SongCredits, onShowAll: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Credits", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            if (credits.people.isNotEmpty() || credits.labels.isNotEmpty()) Text(
                "Show all",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.primary,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onShowAll).padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        MainArtistRow(song)
        credits.everyone.take(2).forEach { (name, roles) -> PersonRow(name, roles) }
    }
}

/**
 * Every credit, as Spotify's sheet: the song and artist centred over a divider, then Artist,
 * Composition & Lyrics, Production & Engineering, Performers and Sources, each person once a
 * section with their roles under them; it ends with "Fix on MusicBrainz", where they come from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsSheet(song: Song, onDismiss: () -> Unit) {
    val credits = rememberCredits(song)
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
        SheetUnderNavBar()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                song.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            Text(
                song.artist, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp),
            )
            HorizontalDivider(Modifier.padding(top = 12.dp))
            Column(Modifier.padding(horizontal = 16.dp)) {
                Heading("Artist")
                MainArtistRow(song)
                when {
                    credits == null -> Text(
                        "Looking for credits…", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    credits.people.isEmpty() && credits.labels.isEmpty() -> Text(
                        "No other credits known for this song.", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    else -> {
                        for (s in CreditSection.entries) {
                            val people = credits.section(s)
                            if (people.isEmpty()) continue
                            Heading(s.heading)
                            people.forEach { PersonRow(it.name, it.roles) }
                        }
                        if (credits.labels.isNotEmpty()) {
                            Heading("Sources")
                            credits.labels.forEach { label ->
                                Text(label, fontSize = 17.sp, color = Color.White, modifier = Modifier.padding(vertical = 14.dp))
                            }
                        }
                    }
                }
            }
            // Spotify's "Report error": these come from MusicBrainz, so they're put right there.
            val page = credits?.recording?.let { "https://musicbrainz.org/recording/$it" }
                ?: "https://musicbrainz.org/search?type=recording&query=" + java.net.URLEncoder.encode("${song.title} ${song.artist}", "UTF-8")
            Box(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                        .clickable {
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(page))) }
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Fix on MusicBrainz", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
}

/** The main artist: "Main Artist" under the name, Follow beside it when the server knows them. */
@Composable
private fun MainArtistRow(song: Song) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().let { m -> song.artistId?.let { id -> m.clickable { nav.artist(id) } } ?: m }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(song.artist, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Main Artist", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
        }
        song.artistId?.let { id ->
            val following = starred(id, false)
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .height(31.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                    .clickable { app.setStarred(id, StarKind.ARTIST, !following) }
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (following) "Following" else "Follow", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** A person and their roles ("Writer • Producer"); tapping one on your server opens their page. */
@Composable
private fun PersonRow(name: String, roles: List<String>) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().clickable {
            scope.launch {
                val plain = com.floe.app.api.MusicBrainz.plain(name)
                val found = runCatching { app.api?.search(name, artists = 5, albums = 0, songs = 0)?.artists }.getOrNull().orEmpty()
                    .firstOrNull { com.floe.app.api.MusicBrainz.plain(it.name) == plain }
                if (found != null) nav.artist(found.id) else app.say("$name isn't on your server")
            }
        }.padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(name, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(roles.joinToString(" • "), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
