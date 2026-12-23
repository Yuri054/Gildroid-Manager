package com.floe.app.ui.screens

import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import coil.imageLoader
import com.floe.app.data.CACHE_ALL
import com.floe.app.data.CACHE_SIZES
import com.floe.app.data.SpaceUse.Companion.sizeOf
import com.floe.app.data.cacheLabel
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.PillButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** How the phone's space is shared out, in bytes. */
private data class Space(val total: Long, val free: Long, val downloads: Long, val cache: Long) {
    val others get() = (total - free - downloads - cache).coerceAtLeast(0L)
}

/** The size Floe suggests keeping as songs play: 4 GB, or less on a small phone. */
private const val RECOMMENDED_MB = 4096

private val OTHER_APPS = Color(0xFF4F8EF7)

/**
 * Floe's part of the phone's storage, as Spotify lays theirs out: a bar of what other apps,
 * downloads, kept songs and covers take and what's free; then removing all downloads, how much
 * to keep as songs play, and clearing what's kept.
 */
@Composable
fun StorageManager() {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val settings = app.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val lists by app.downloads.lists.collectAsState()
    val cacheMb by settings.cacheMb.collectAsState()
    var space by remember { mutableStateOf<Space?>(null) }
    var stamp by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<String?>(null) }
    var changed by remember { mutableStateOf(false) }

    LaunchedEffect(stamp, lists.size) {
        space = withContext(Dispatchers.IO) {
            runCatching {
                val stat = StatFs(app.filesDir.path)
                val downloads = runCatching { app.downloads.cache.cacheSpace }.getOrDefault(0L)
                val music = runCatching { app.musicCache.cacheSpace }.getOrDefault(0L)
                val kept = music + sizeOf(app.filesDir.resolve("covers")) + sizeOf(app.filesDir.resolve("responses")) +
                    (app.filesDir.listFiles { f -> f.isDirectory && f.name.startsWith("responses-") }?.sumOf { sizeOf(it) } ?: 0L) +
                    sizeOf(app.cacheDir)
                Space(stat.totalBytes, stat.availableBytes, downloads, kept)
            }.getOrNull()
        }
    }

    val grey = scheme.onSurfaceVariant
    val cacheColour = scheme.onSurface.copy(alpha = 0.75f)
    val freeColour = scheme.surfaceContainerHighest

    // Tapping anywhere on the bar and its list opens what's behind them ([StorageDetailsScreen]).
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = "See what's taking up space") { nav.storageDetails() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = grey)
        }
        Spacer(Modifier.height(12.dp))
        val s = space
        // The bar: each part as wide as its share, with a sliver kept for any part that's there at all.
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (s == null || s.total <= 0) {
                Box(Modifier.weight(1f).height(10.dp).background(freeColour))
            } else {
                listOf(s.others to OTHER_APPS, s.downloads to scheme.primary, s.cache to cacheColour, s.free to freeColour)
                    .filter { it.first > 0 }
                    .forEach { (bytes, colour) ->
                        Box(Modifier.weight((bytes.toFloat() / s.total).coerceAtLeast(0.006f)).height(10.dp).background(colour))
                    }
            }
        }
        Spacer(Modifier.height(14.dp))
        Legend(OTHER_APPS, "Other apps", s?.others)
        Legend(scheme.primary, "Floe downloads", s?.downloads)
        Legend(cacheColour, "Floe cache", s?.cache)
        Legend(freeColour, "Free", s?.free)
    }

    Action(
        "Remove all downloads",
        if (lists.isEmpty()) "Nothing is downloaded" else "Remove all the Floe music you've downloaded to play offline",
        "Remove", enabled = lists.isNotEmpty(),
    ) { ask = "downloads" }

    // How much to keep as songs play, from the smallest size to as much as fits.
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Cache limit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(
            "Songs you play are kept up to this size, so they play again without the network" +
                if (changed) ". The new size applies next time Floe starts" else "",
            style = MaterialTheme.typography.bodyMedium, color = grey,
        )
        Spacer(Modifier.height(16.dp))
        val last = CACHE_SIZES.lastIndex
        val recommended = CACHE_SIZES.indexOf(RECOMMENDED_MB)
        var position by remember(cacheMb) { mutableFloatStateOf(CACHE_SIZES.indexOf(cacheMb).coerceAtLeast(0).toFloat()) }
        val shown = CACHE_SIZES[position.roundToInt().coerceIn(0, last)]
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // "Floe recommended" over its place on the slider; the thumb's travel is inset by its radius.
            val travel = maxWidth - 20.dp
            val at = 10.dp + travel * (recommended / last.toFloat())
            Column(
                Modifier.offset(x = (at - 60.dp).coerceIn(0.dp, maxWidth - 120.dp)).width(120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Floe recommended", style = MaterialTheme.typography.labelMedium, color = scheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        Slider(
            value = position,
            onValueChange = { position = it },
            onValueChangeFinished = {
                val mb = CACHE_SIZES[position.roundToInt().coerceIn(0, last)]
                position = position.roundToInt().toFloat()
                if (mb != cacheMb) {
                    changed = true
                    settings.setCacheMb(mb)
                }
            },
            valueRange = 0f..last.toFloat(),
            steps = last - 1,
            colors = SliderDefaults.colors(
                thumbColor = scheme.onSurface,
                activeTrackColor = scheme.onSurface,
                inactiveTrackColor = freeColour,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(cacheLabel(CACHE_SIZES.first()), style = MaterialTheme.typography.labelMedium, color = grey)
            Spacer(Modifier.weight(1f))
            Text(
                if (shown == CACHE_ALL) "As much as fits, leaving 1 GB free" else cacheLabel(shown),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text(cacheLabel(CACHE_SIZES.last()), style = MaterialTheme.typography.labelMedium, color = grey)
        }
    }

    Action(
        "Clear cache",
        "Free up space by clearing the songs, covers and pages Floe keeps. Your downloads stay",
        "Clear",
    ) { ask = "cache" }

    when (ask) {
        "downloads" -> Ask("Remove all downloads?", "Your downloaded music will need the network to play again.", "Remove", { ask = null }) {
            lists.keys.toList().forEach { app.downloads.remove(it) }
            app.say("Downloads removed")
            scope.launch { kotlinx.coroutines.delay(800); stamp++ }
        }
        "cache" -> Ask("Clear cache?", "Songs you've played, and saved covers, will come from the server again.", "Clear", { ask = null }) {
            app.covers.forget()
            app.clearResponses()
            scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { app.musicCache.keys.toList().forEach { app.musicCache.removeResource(it) } }
                    runCatching { context.imageLoader.diskCache?.clear() }
                    runCatching { app.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                }
                app.say("Cache cleared")
                stamp++
            }
        }
    }
}

@Composable
private fun Legend(colour: Color, name: String, bytes: Long?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(colour))
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(bytes?.let(::bytesLabel) ?: "…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A setting with its words on the left and a Spotify-style pill button on the right. */
@Composable
private fun Action(title: String, body: String, button: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        PillButton(button, onClick, enabled = enabled)
    }
}

@Composable
private fun Ask(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

internal fun bytesLabel(bytes: Long): String {
    val mb = bytes / 1_000_000.0
    return when {
        mb < 1 -> "%.1f MB".format(mb)
        mb < 1000 -> "${mb.roundToInt()} MB"
        else -> "%.1f GB".format(mb / 1000)
    }
}
