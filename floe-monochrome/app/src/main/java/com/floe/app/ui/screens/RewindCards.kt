package com.floe.app.ui.screens

import android.content.Context
import com.floe.app.ui.components.roundClickable
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import coil.imageLoader
import coil.request.ImageRequest
import com.floe.app.FloeApp
import com.floe.app.R
import com.floe.app.ui.components.LocalFloe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Picks a card, shows it, and saves or shares it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardPicker(data: CardData, onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val designs = CardDesign.entries
    val made = remember { mutableStateMapOf<CardDesign, Bitmap>() }
    val pager = rememberPagerState { designs.size }
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F1F1F),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp)) {
                Text("Save a card", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.align(Alignment.Center))
                Box(
                    Modifier.align(Alignment.CenterEnd).size(40.dp).roundClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }
            Spacer(Modifier.height(10.dp))
            // Swiping between cards mustn't pull the sheet away: a drag that turns out up or down
            // over the cards is kept here, so only one from the title closes it.
            HorizontalPager(
                pager,
                contentPadding = PaddingValues(horizontal = 84.dp),
                pageSpacing = 14.dp,
                modifier = Modifier.pointerInput(Unit) { detectVerticalDragGestures { change, _ -> change.consume() } },
            ) { i ->
                val design = designs[i]
                LaunchedEffect(design) {
                    if (made[design] == null) runCatching { renderCard(context, app, design, data) }.onSuccess { made[design] = it }
                }
                Box(
                    Modifier.fillMaxWidth().aspectRatio(CARD_W.toFloat() / CARD_H).clip(RoundedCornerShape(10.dp)).background(Color(0xFF121212)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = made[design]
                    if (bitmap == null) CircularProgressIndicator(color = Color(0xFFD7F25B))
                    else Image(bitmap.asImageBitmap(), contentDescription = design.label, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(12.dp))
            val design = designs[pager.currentPage]
            Text(design.label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(design.about, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                designs.indices.forEach { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.35f)))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                fun act(share: Boolean) {
                    val bitmap = made[design] ?: return
                    if (busy) return
                    busy = true
                    val name = "floe-rewind-${data.period.key}-${design.name.lowercase()}.png"
                    scope.launch {
                        runCatching { if (share) shareImage(context, bitmap, name) else saveImage(context, bitmap, name) }
                            .onSuccess { if (!share) app.say("Saved to Pictures/Floe") }
                            .onFailure { app.say(if (share) "Couldn't share the picture." else "Couldn't save the picture.") }
                        busy = false
                    }
                }
                SheetButton("Save", Icons.Rounded.Download, filled = true) { act(share = false) }
                SheetButton("Share", Icons.Rounded.Share, filled = false) { act(share = true) }
            }
        }
    }
}

@Composable
private fun SheetButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Color.Black else Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (filled) Color.Black else Color.White)
    }
}

// ---- Drawing ----

/** Draws [design] as a picture, with the covers it needs from the server. */
internal suspend fun renderCard(context: Context, app: FloeApp, design: CardDesign, d: CardData): Bitmap {
    val s = d.s
    val covers = when (design) {
        CardDesign.YEAR -> listOf(s.topArtists.firstOrNull()?.coverArt ?: s.topSongs.firstOrNull()?.coverArt)
        CardDesign.ARTISTS -> s.topArtists.take(5).map { it.coverArt }
        CardDesign.SONGS -> s.topSongs.take(5).map { it.coverArt }
        CardDesign.ALBUM -> listOf(s.topAlbums.firstOrNull()?.coverArt)
        else -> emptyList()
    }.map { loadCover(context, app, it) }
    return withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val pen = Pen(
            Canvas(bitmap),
            heavy = ResourcesCompat.getFont(context, R.font.figtree_800) ?: Typeface.DEFAULT_BOLD,
            bold = ResourcesCompat.getFont(context, R.font.figtree_700) ?: Typeface.DEFAULT_BOLD,
            plain = ResourcesCompat.getFont(context, R.font.figtree_400) ?: Typeface.DEFAULT,
            logo = ContextCompat.getDrawable(context, R.drawable.ic_floe_mark),
        )
        when (design) {
            CardDesign.YEAR -> pen.year(d, covers[0])
            CardDesign.ARTISTS -> pen.artists(d, covers)
            CardDesign.SONGS -> pen.songs(d, covers)
            CardDesign.NUMBERS -> pen.numbers(d)
            CardDesign.CLOCK -> pen.clock(d)
            CardDesign.ALBUM -> pen.album(d, covers[0])
        }
        bitmap
    }
}

private suspend fun loadCover(context: Context, app: FloeApp, coverArt: String?): Bitmap? {
    coverArt ?: return null
    val server = app.settings.server.value ?: return null
    val urls = listOfNotNull(app.artwork.of(coverArt), server.coverUrl(coverArt, 600))
    for (url in urls) {
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
        val bitmap = runCatching { (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap }.getOrNull()
        if (bitmap != null) return bitmap
    }
    return null
}
