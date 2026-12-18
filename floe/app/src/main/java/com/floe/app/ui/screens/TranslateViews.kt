@file:OptIn(ExperimentalMaterial3Api::class)

package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.api.Lyrics
import com.floe.app.api.Song
import com.floe.app.data.LyricsTranslation
import com.floe.app.ui.components.LocalFloe

/**
 * A song's lyrics translation: whether to offer it ([offered]: the lyrics aren't in the language
 * they'd be translated into, and there's a Gemini key), the language chosen ([target], empty for
 * off) and, once in, one line of translation for each line of the lyrics ([lines]).
 */
internal class LyricsTranslationState(val offered: Boolean, val target: String, val lines: List<String>?)

@Composable
internal fun rememberTranslation(song: Song, lyrics: Lyrics?): LyricsTranslationState {
    val app = LocalFloe.current
    val key by app.settings.geminiKey.collectAsState()
    val target by app.settings.lyricsLanguage.collectAsState()
    val words = remember(lyrics) { lyrics?.lines?.map { it.text }.orEmpty() }
    var source by remember(song.id, words) { mutableStateOf<String?>(null) }
    var known by remember(song.id, words) { mutableStateOf(false) }
    LaunchedEffect(song.id, words) {
        if (words.any { it.isNotBlank() }) source = app.translations.languageOf(song.id, words)
        known = true
    }
    // Lyrics already in the language they'd go into need nothing; where the phone can't tell
    // (before Android 10), it's offered all the same.
    val into = target.ifEmpty { LyricsTranslation.phone }
    val offered = key.isNotBlank() && known && words.any { it.isNotBlank() } && source != into
    var lines by remember(song.id, words, target) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(song.id, words, target, offered) {
        lines = null
        if (!offered || target.isEmpty()) return@LaunchedEffect
        lines = runCatching { app.translations.translate(song.id, words, target) }
            .onFailure { app.say(it.message ?: "Couldn't translate the lyrics") }
            .getOrNull()
    }
    return LyricsTranslationState(offered, target, lines)
}

/**
 * Spotify's translate pill, bottom left over the seek bar (the user's screenshot of 2026-12-16):
 * white, the 文A glyph and the language, or "Translate" while it's off.
 */
@Composable
internal fun TranslatePill(target: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(36.dp).clip(CircleShape).background(Color.White).clickable(onClick = onClick).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Translate, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (target.isEmpty()) "Translate" else LyricsTranslation.nameOf(target), color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * "Translate lyrics", as Spotify's sheet: Off, the phone's language, the ones chosen before,
 * then the rest under "More languages"; the chosen one ticked in green.
 */
@Composable
internal fun TranslateSheet(onDismiss: () -> Unit) {
    val app = LocalFloe.current
    val target by app.settings.lyricsLanguage.collectAsState()
    val recent by app.settings.lyricsLanguages.collectAsState()
    var more by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        com.floe.app.ui.components.SheetUnderNavBar()
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            Text("Translate lyrics", fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
            HorizontalDivider()
            fun pick(tag: String) { app.settings.setLyricsLanguage(tag); onDismiss() }
            LanguageRow("Off", target.isEmpty()) { pick("") }
            val first = (listOf(LyricsTranslation.phone) + recent).distinct()
            first.forEach { tag -> LanguageRow(LyricsTranslation.nameOf(tag), target == tag) { pick(tag) } }
            if (!more) {
                LanguageRow("More languages", false, dim = true) { more = true }
            } else {
                LyricsTranslation.OFFERED.filter { it !in first }.sortedBy { LyricsTranslation.nameOf(it) }
                    .forEach { tag -> LanguageRow(LyricsTranslation.nameOf(tag), target == tag) { pick(tag) } }
            }
        }
    }
}

@Composable
private fun LanguageRow(label: String, chosen: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 28.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, fontSize = 17.sp, modifier = Modifier.weight(1f),
            color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (chosen) Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary)
    }
}
