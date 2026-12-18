package com.floe.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.ArtistDetail
import com.floe.app.api.ArtistInfo
import com.floe.app.data.Play
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.coverTint
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.components.shelfTitleStyle
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private class AboutData(val detail: ArtistDetail, val info: ArtistInfo?)

/**
 * An artist's About page, as on Spotify: a big number, the whole biography, a card of details
 * from your server and your listening, then links to read more elsewhere.
 */
@Composable
fun AboutArtistScreen(id: String) {
    val app = LocalFloe.current
    val loader = rememberLoader(id) {
        // A Monochrome artist: its details from Monochrome; the biography is found by name.
        if (com.floe.app.api.Monochrome.isArtist(id)) {
            val r = com.floe.app.api.Monochrome.artist(id)
            return@rememberLoader AboutData(r.detail, monochromeInfo(r.detail.artist.name, bio = r.bio))
        }
        val api = app.api ?: error("Not signed in.")
        coroutineScope {
            val info = async { runCatching { api.artistInfo(id, 0) }.getOrNull() }
            AboutData(api.artist(id), info.await())
        }
    }
    val plays = rememberPlays()
    val detail = loader.value?.detail
    val photo = detail?.artist?.coverArt ?: detail?.albums?.firstOrNull()?.coverArt
    val surface = MaterialTheme.colorScheme.surface
    val bar = lerp(coverTint(photo, surface, strength = 1.2f), surface, 0.5f)
    Column(Modifier.fillMaxSize()) {
        BackBar(detail?.artist?.name.orEmpty(), centred = true, container = bar)
        Loaded(loader, Modifier.weight(1f)) { data -> About(data, plays) }
    }
}

@Composable
private fun About(data: AboutData, plays: List<Play>?) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val artist = data.detail.artist
    val albums = data.detail.albums
    val songs = albums.sumOf { it.songCount }
    val starred = com.floe.app.ui.components.starred(artist.id, artist.starred)
    // Your listens to them, by id where the log has it, else by name.
    val theirs = remember(plays, artist.id) {
        plays.orEmpty().filter { it.counted && (it.artistId == artist.id || it.artist.equals(artist.name, ignoreCase = true)) }
    }
    fun browse(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    // Where their music is: "your server" with just one, else the name of the server it's on
    // (as you named it in Settings, Servers), or "your servers" if it's on more than one.
    val app = LocalFloe.current
    val others by app.settings.otherServers.collectAsState()
    val homeName by app.settings.homeName.collectAsState()
    val place = remember(albums, artist.id, others, homeName) {
        if (com.floe.app.api.Monochrome.isArtist(artist.id)) "Monochrome"
        else if (others.isEmpty()) "your server" else {
            val keys = (albums.map { it.id }.ifEmpty { listOf(artist.id) })
                .map { com.floe.app.api.ServerLinks.keyOf(it).ifEmpty { com.floe.app.data.HOME } }.distinct()
            if (keys.size == 1) serverName(app.settings, keys[0]) ?: "your server" else "your servers"
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        // The big number: how often you've played them, or how much of them is on the server.
        val (number, label) = if (theirs.isNotEmpty()) "%,d".format(theirs.size) to (if (theirs.size == 1) "time you've played them" else "times you've played them")
        else "%,d".format(songs) to (if (songs == 1) "song on $place" else "songs on $place")
        Text(number, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        // The server's biography, else one found on Last.fm, Wikipedia or Bandcamp.
        val load = com.floe.app.data.rememberBioLoad(artist.name, data.info?.biography, mbid = data.info?.musicBrainzId)
        val bio = load.bio
        Text(
            bio?.text ?: if (load.done) "No biography found for ${artist.name}." else "Looking for a biography…",
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
            color = if (bio != null) scheme.onSurface else scheme.onSurfaceVariant,
        )
        // Where it's from, when it's not your server: Wikipedia's words, say, are theirs to credit.
        if (bio != null && bio.source != "your server") Text(
            "From ${bio.source}",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(24.dp))

        // Artist details, from the server and your own listening.
        val details = buildList {
            val years = albums.mapNotNull { it.year }.filter { it > 0 }
            add(
                Icons.Outlined.Album to buildString {
                    append("Has ${plural(albums.size, "album")} and ${plural(songs, "song")} on $place")
                    if (years.isNotEmpty()) {
                        val from = years.min()
                        val to = years.max()
                        append(if (from == to) ", from $from" else ", released from $from to $to")
                    }
                    append(".")
                },
            )
            albums.mapNotNull { it.genre?.trim()?.takeIf(String::isNotEmpty) }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                ?.let { add(Icons.Outlined.Category to "Mostly $it, going by the albums on $place.") }
            if (starred) add(Icons.Outlined.FavoriteBorder to "You follow them, so they're in Your Library.")
            if (theirs.isNotEmpty()) {
                val minutes = (theirs.sumOf { it.listenedMs } / 60_000).toInt()
                val top = theirs.groupBy { it.songId }.maxByOrNull { it.value.size }
                add(
                    Icons.Outlined.Insights to buildString {
                        append("You've listened for ${hours(minutes)}")
                        if (top != null && top.value.size > 1) append(", most of all to ${top.value.last().title} (${plural(top.value.size, "play")})")
                        append(".")
                    },
                )
                val first = Instant.ofEpochMilli(theirs.minOf { it.startedAt }).atZone(ZoneId.systemDefault()).toLocalDate()
                add(Icons.Outlined.History to "First played on ${first.dayOfMonth} ${first.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${first.year}.")
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainerHigh).padding(16.dp),
        ) {
            Text("Artist details", style = shelfTitleStyle(), modifier = Modifier.padding(bottom = 12.dp))
            details.forEachIndexed { i, (icon, text) ->
                Row(Modifier.padding(top = if (i == 0) 0.dp else 12.dp)) {
                    Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }

        // Somewhere to read more.
        val links = listOfNotNull<Triple<ImageVector, String, String>>(
            data.info?.lastFmUrl?.let { Triple(Icons.Outlined.Public, "Last.fm", it) },
            data.info?.musicBrainzId?.let { Triple(Icons.Outlined.Language, "MusicBrainz", "https://musicbrainz.org/artist/$it") },
            Triple(Icons.Outlined.TravelExplore, "Wikipedia", "https://en.wikipedia.org/wiki/Special:Search?search=" + Uri.encode(artist.name)),
        )
        Spacer(Modifier.height(16.dp))
        links.forEach { (icon, label, url) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { browse(url) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(16.dp + LocalBottomInset.current))
    }
}
