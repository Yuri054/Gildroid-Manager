@file:OptIn(ExperimentalFoundationApi::class)

package com.floe.app.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import com.floe.app.ui.theme.contentOnColours
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import com.floe.app.ui.theme.hasGradient
import com.floe.app.ui.theme.accentColors
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.Artist
import com.floe.app.api.Playlist

/** A titled row of things to scroll sideways, with "Show all" when there's more. */
fun LazyListScope.shelf(key: String, title: String, onShowAll: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    item(key = "shelf-h-$key") {
        // Encore, measured against Spotify: the heading 9dp over the covers, and (with the 15dp
        // under each shelf's row) 58dp from the last line of one shelf to the next heading.
        val encore = LocalFloeStyle.current.layout.listHeader == "find"
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = if (encore) 25.dp else 20.dp, bottom = if (encore) 0.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = shelfTitleStyle(), modifier = Modifier.weight(1f))
            // Encore puts Show all at the end of the row instead, as a card of its own.
            if (onShowAll != null && LocalFloeStyle.current.layout.listHeader != "find") {
                TextButton(onClick = onShowAll) { Text("Show all", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
            }
        }
    }
    item(key = "shelf-r-$key") {
        val encore = LocalFloeStyle.current.layout.listHeader == "find"
        LazyRow(Modifier.padding(bottom = if (encore) 15.dp else 0.dp), contentPadding = PaddingValues(horizontal = if (encore) 8.dp else 10.dp)) {
            content()
            if (onShowAll != null && encore) item(key = "show-all") { ShowAllCard(onShowAll) }
        }
    }
}

/** The last card of an Encore shelf: a grey square with an arrow, to see everything. */
@Composable
fun ShowAllCard(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(shelfCardWidth()).card(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium).background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Show all", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
    }
}

/** A grey stand-in that breathes while something loads, as Spotify's do. */
@Composable
fun Modifier.placeholder(shape: Shape = RoundedCornerShape(6.dp)): Modifier {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "placeholder")
    val a = t.animateFloat(
        0.55f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    return this.clip(shape).drawBehind { drawRect(color, alpha = a.value) }
}

/** Home while it loads: quick tiles, then shelves of grey squares. */
@Composable
fun HomeSkeleton(tiles: Int = 8) {
    // As Spotify's, when Home takes a moment: the grey stand-ins fade in over about 125ms
    // rather than snapping on.
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown.animateTo(1f, androidx.compose.animation.core.tween(125)) }
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(tiles / 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { Box(Modifier.weight(1f).height(quickTileHeight()).placeholder()) }
                }
            }
        }
        ShelfSkeleton()
    }
}

/** Shelves while they load: a grey heading over three grey squares, three times. */
@Composable
fun ShelfSkeleton() {
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    Column(Modifier.fillMaxWidth()) {
        repeat(3) {
            Box(
                Modifier.padding(start = 16.dp, top = 28.dp, bottom = 12.dp).width(if (it % 2 == 0) 150.dp else 110.dp).height(20.dp)
                    .placeholder(RoundedCornerShape(4.dp)),
            )
            Row(
                Modifier.padding(horizontal = if (encore) 8.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                repeat(3) {
                    Box(Modifier.width(shelfCardWidth()).padding(if (encore) 8.dp else 6.dp).aspectRatio(1f).placeholder(MaterialTheme.shapes.medium))
                }
            }
        }
    }
}

/** A square of colour with an icon, for things with no cover of their own (starred songs, shuffle). */
/**
 * A cover made of an icon: on the theme's accent gradient, or, in a theme whose Liked songs cover
 * is a wash ([ThemeSpec.Layout.likedCover] "wash"), on that same wash with the icon in white, so
 * every icon cover matches Liked songs.
 */
@Composable
fun IconCover(icon: ImageVector, size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    val scheme = MaterialTheme.colorScheme
    val wash = LocalFloeStyle.current.layout.likedCover == "wash"
    // Encore's wash is Spotify's own Liked Songs cover, sampled from its Home (2026-12-17): #450AF5
    // in the top left to #C4EFD9 in the bottom right, the white heart a third of the way across.
    val spotify = wash && LocalFloeStyle.current.layout.listHeader == "find"
    Box(
        (if (size != null) modifier.size(size) else modifier)
            .clip(shape)
            .background(
                when {
                    spotify -> Brush.linearGradient(listOf(Color(0xFF450AF5), Color(0xFFC4EFD9)))
                    wash -> washBrush()
                    else -> Brush.linearGradient(accentColors(listOf(scheme.primary, scheme.tertiary)))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (wash) Color.White else scheme.onPrimary,
            // Material's heart fills 20 of its 24 units across: 0.406 makes Spotify's 0.338.
            modifier = Modifier.fillMaxSize(if (spotify && icon == Icons.Rounded.Favorite) 0.406f else if (wash && icon == Icons.Rounded.Favorite) 0.36f else if (wash) 0.4f else 0.45f),
        )
    }
}

/** The wash behind Liked songs: tertiaryContainer fading corner to corner into tertiary. */
@Composable
fun washBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return Brush.linearGradient(listOf(scheme.tertiaryContainer, lerp(scheme.tertiaryContainer, scheme.tertiary, 0.55f), scheme.tertiary))
}

/** Liked songs' cover: a heart on the theme's accent, or on the wash (see [IconCover]). */
@Composable
fun LikedCover(size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) =
    IconCover(Icons.Rounded.Favorite, size, modifier, shape)

/** One of the home screen's quick picks: a small cover and a name, two to a row. */
@Composable
fun QuickTile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, current: Boolean = false, cover: @Composable () -> Unit) {
    val filled = LocalFloeStyle.current.layout.filledCards
    Row(
        modifier
            .height(quickTileHeight())
            .clip(if (filled) MaterialTheme.shapes.medium else RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .edges(if (filled) MaterialTheme.shapes.medium else RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // On a filled card the cover sits inside it, with its own corners.
        if (filled) Box(Modifier.padding(6.dp).clip(MaterialTheme.shapes.small)) { cover() } else cover()
        Text(
            title,
            // Encore, measured against Spotify's (2026-12-17): 13sp on 18sp lines; the letters
            // were 7% too big at 14sp, and two lines 2dp too far apart.
            style = if (LocalFloeStyle.current.layout.listHeader == "find") MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp) else MaterialTheme.typography.labelLarge,
            fontWeight = if (LocalFloeStyle.current.layout.initialAvatar) FontWeight.Bold else FontWeight.SemiBold,
            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = if (LocalFloeStyle.current.layout.listHeader == "find") 8.dp else 10.dp),
        )
    }
}

/** How wide a shelf's cards are: Encore's covers are 144dp across, as Spotify's are (re-measured 2026-12-16). */
@Composable
fun shelfCardWidth(): androidx.compose.ui.unit.Dp = if (LocalFloeStyle.current.layout.listHeader == "find") 160.dp else 150.dp

/** A shelf card's name: on Encore, as Spotify's, 13sp bold on 20sp lines. */
@Composable
fun cardTitleStyle(): androidx.compose.ui.text.TextStyle =
    if (LocalFloeStyle.current.layout.listHeader == "find") MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    else MaterialTheme.typography.titleSmall

/** A shelf card's grey lines (the artist, "Album"): on Encore, as Spotify's, 13sp on 20sp lines. */
@Composable
fun cardLineStyle(): androidx.compose.ui.text.TextStyle =
    if (LocalFloeStyle.current.layout.listHeader == "find") MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp)
    else MaterialTheme.typography.bodySmall

/** How tall Home's quick tiles are (their covers are square at this size). */
@Composable
fun quickTileHeight(): androidx.compose.ui.unit.Dp = when {
    LocalFloeStyle.current.layout.filledCards -> 68.dp
    LocalFloeStyle.current.layout.initialAvatar -> 48.dp
    else -> 56.dp
}

/** The big round play button of album, playlist and artist pages. */
@Composable
fun PlayFab(onClick: () -> Unit, playing: Boolean = false, enabled: Boolean = true) {
    val gradient = hasGradient
    val colors = accentColors(emptyList())
    val size = playFabSize()
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        // With a gradient, the button is the gradient, glowing a little in its colours.
        modifier = if (gradient) {
            Modifier
                .requiredSize(size)
                .shadow(14.dp, CircleShape, ambientColor = colors.first(), spotColor = colors.last())
                .clip(CircleShape)
                .background(Brush.linearGradient(colors))
        } else {
            Modifier.requiredSize(size)
        },
        colors = if (gradient) {
            IconButtonDefaults.filledIconButtonColors(containerColor = Color.Transparent, contentColor = contentOnColours(colors))
        } else {
            IconButtonDefaults.filledIconButtonColors()
        },
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pause" else "Play",
            modifier = Modifier.size(32.dp),
        )
    }
}

/** A row in Your Library or search: cover, name, and what it is. */
@Composable
fun LibraryRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    current: Boolean = false,
    /** Its own gestures in place of tap and long press (Your Library's tap, menu and drag). */
    press: Modifier? = null,
    /** Kept at the top of Your Library: a pin before the line under the name. */
    pinned: Boolean = false,
    /** An artist: on Encore, the verified badge after the name, as on Spotify. */
    verified: Boolean = false,
    cover: @Composable () -> Unit,
) {
    val card = LocalFloeStyle.current.layout.cardRows
    val encore = LocalFloeStyle.current.layout.listHeader == "find"
    // Encore, as on Spotify: no light-up when pressed.
    val tap = press ?: if (encore) {
        Modifier.combinedClickable(interactionSource = null, indication = null, onClick = onClick, onLongClick = onLongClick)
    } else Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    Row(
        if (card) {
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .edges(MaterialTheme.shapes.large)
                .then(tap)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        } else {
            // Encore, measured against Spotify: covers 10dp in, rows 80dp apart.
            modifier
                .fillMaxWidth()
                .then(tap)
                .padding(
                    horizontal = if (encore) 10.dp else 16.dp,
                    vertical = if (encore) 7.dp else if (LocalFloeStyle.current.layout.initialAvatar) 8.dp else 7.dp,
                )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Spacer(Modifier.width(if (encore) 12.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            // What's playing came from here: its name in the accent.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (verified && encore) {
                    Spacer(Modifier.width(6.dp))
                    VerifiedBadge()
                }
            }
            if (encore) Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pinned) PinMark()
                Text(
                    subtitle,
                    style = if (encore) MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp) else MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A cover over a name and a line under it, for shelves and grids. */
@Composable
fun CoverCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    round: Boolean = false,
    current: Boolean = false,
    press: Modifier? = null,
    pinned: Boolean = false,
    cover: @Composable (Modifier) -> Unit,
) {
    Column(
        (if (width != null) modifier.width(width) else modifier).card(onClick, press),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        cover(Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        Text(title, style = cardTitleStyle(), color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pinned) PinMark()
                Text(subtitle, style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun PlaylistCard(playlist: Playlist, modifier: Modifier = Modifier, width: Dp? = null) {
    val nav = LocalNav.current
    CoverCard(playlist.name, plural(playlist.songCount, "song"), onClick = { nav.playlist(playlist.id) }, modifier = modifier, width = width, current = isSource("Playlist", playlist.name)) {
        Cover(playlist.coverArt, null, it, shape = MaterialTheme.shapes.medium)
    }
}

@Composable
fun ArtistCard(artist: Artist, modifier: Modifier = Modifier, width: Dp? = null, mixed: Boolean = false) {
    val nav = LocalNav.current
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        // As on Spotify's Home: in a shelf of all sorts ([mixed]), the circle, then "Artist" in
        // grey above the name in bold, both to the left; in a shelf of artists alone, just the
        // name, bold and centred.
        Column(
            (if (width != null) modifier.width(width) else modifier).card({ nav.artist(artist.id) }),
            horizontalAlignment = if (mixed) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Cover(artist.coverArt, null, Modifier.fillMaxWidth().aspectRatio(1f), shape = CircleShape)
            Spacer(Modifier.height(8.dp))
            if (mixed) Text("Artist", style = cardLineStyle(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                artist.name, style = cardTitleStyle(),
                color = if (isSource("Artist", artist.name)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = if (mixed) null else androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        return
    }
    CoverCard(artist.name, "Artist", onClick = { nav.artist(artist.id) }, modifier = modifier, width = width, round = true, current = isSource("Artist", artist.name)) {
        Cover(artist.coverArt, null, it, shape = CircleShape)
    }
}

/**
 * A card's frame: just a tap target with a little room ([ThemeSpec.Layout.cards] "plain"), or a
 * rounded card in the theme's colours ("filled").
 */
@Composable
fun Modifier.card(onClick: () -> Unit, press: Modifier? = null): Modifier =
    if (LocalFloeStyle.current.layout.filledCards) {
        this
            .padding(4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .edges(MaterialTheme.shapes.large)
            .then(press ?: Modifier.clickable(onClick = onClick))
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
    } else {
        // Encore, measured against Spotify: 16dp between cards.
        this
            .clip(MaterialTheme.shapes.medium)
            .then(press ?: Modifier.clickable(onClick = onClick))
            .padding(if (LocalFloeStyle.current.layout.listHeader == "find") 8.dp else 6.dp)
    }

/** A list row's frame: a rounded card when the theme asks for card rows ([ThemeSpec.Layout.rows]). */
@Composable
fun Modifier.rowCard(onClick: () -> Unit): Modifier =
    if (LocalFloeStyle.current.layout.cardRows) {
        this
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .edges(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    } else {
        this.clickable(onClick = onClick)
    }

/**
 * A panel's edge, as the theme asks ([ThemeSpec.Layout.edges]): nothing ("flat"); raised like an
 * old hi-fi's panels ("bevel"), light along the top and left and shadow along the bottom and
 * right; or glossy ("gloss"), a sheen over the top half and a fine light rim around [shape].
 */
@Composable
fun Modifier.edges(shape: Shape): Modifier = when (LocalFloeStyle.current.layout.edges) {
    "bevel" -> {
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val light = Color.White.copy(alpha = if (dark) 0.2f else 0.9f)
        val shade = Color.Black.copy(alpha = if (dark) 0.6f else 0.35f)
        drawWithContent {
            drawContent()
            val s = 1.5.dp.toPx()
            val w = size.width
            val h = size.height
            drawRect(light, Offset.Zero, Size(w, s))
            drawRect(light, Offset.Zero, Size(s, h))
            drawRect(shade, Offset(0f, h - s), Size(w, s))
            drawRect(shade, Offset(w - s, 0f), Size(s, h))
        }
    }
    "gloss" -> this
        .drawBehind {
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f),
                    0.5f to Color.White.copy(alpha = 0.04f),
                    0.5001f to Color.Transparent,
                    1f to Color.Transparent,
                ),
            )
        }
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f))), shape)
    else -> this
}

/**
 * The small pin before a pinned item's line in Your Library: Floe's own pin, a rounded bell of a
 * head on a wide collar and a fine needle, leaning as Spotify's does and the same size: 12dp
 * across and 5.3dp from the words (the shape fills 16.6 of the box's 24 units, centred).
 */
@Composable
private fun PinMark() {
    Icon(
        PinGlyph,
        contentDescription = "Pinned",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(end = 2.6.dp).size(17.3.dp).graphicsLayer { rotationZ = 45f },
    )
}

/** The pin standing up (it's drawn leaning), moved down a little so it's centred once leant. */
private val PinGlyph: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("Pin", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                // Head and collar.
                "M9.5,3.75 H14.5 Q16.5,3.75 16.5,5.75 L17.5,12.25 Q20,13.45 20,15.75 H4 Q4,13.45 6.5,12.25 L7.5,5.75 Q7.5,3.75 9.5,3.75 Z " +
                    // Needle.
                    "M11.2,15.75 H12.8 L12.5,22.9 Q12,23.6 11.5,22.9 Z",
            ).toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
        )
    }.build()
}

/** The play button's size: Encore's is a little smaller, as on Spotify. */
@Composable
fun playFabSize(): Dp = if (LocalFloeStyle.current.layout.listHeader == "find") 48.dp else 56.dp

/**
 * The "more" button's three dots. Encore draws them small and spaced out, as on Spotify; other
 * themes use the usual icon.
 */
@Composable
fun MoreDots(contentDescription: String?, muted: Boolean = false) {
    if (LocalFloeStyle.current.layout.listHeader != "find") {
        Icon(androidx.compose.material.icons.Icons.Rounded.MoreVert, contentDescription = contentDescription)
        return
    }
    // On song rows the dots sit back in the secondary grey, as the title's subtitle does.
    val colour = if (muted) androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.material3.LocalContentColor.current
    androidx.compose.foundation.Canvas(
        Modifier.size(24.dp).then(
            if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier,
        ),
    ) {
        val radius = 1.4.dp.toPx()
        val gap = 7.6.dp.toPx()
        for (i in -1..1) drawCircle(colour, radius, center.copy(y = center.y + i * gap))
    }
}
