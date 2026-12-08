package com.gildroid.home.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.Settings

/** Words in a music app's name or package, for suggesting apps the phone doesn't mark as music players. */
private val MUSIC_WORDS = listOf("music", "musik", "musique", "player", "spotify", "symfon", "tidal", "deezer", "podcast", "audio")

/**
 * Chooses what the music button under the Gildroid apps opens: the phone's
 * default music app, any app (music players suggested first), or nothing.
 */
@Composable
fun MusicDialog(apps: List<LaunchableApp>, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val repo = LocalApps.current
    val players by produceState(emptySet<String>(), apps) { value = repo.musicPackages() }
    val default by produceState<LaunchableApp?>(null, apps) { value = repo.defaultMusic(apps) }
    AppPickerDialog(
        title = "Music app",
        explanation = "The music button under the Gildroid apps opens this. Long-press it to change it.",
        apps = apps,
        selected = selected,
        suggestedTitle = "Music apps",
        suggested = { own ->
            own.filter { a -> a.packageName in players || MUSIC_WORDS.any { it in a.searchKey || it in a.packageName.lowercase() } }
        },
        options = listOf(
            PickerOption(Settings.MUSIC_DEFAULT, "Default music app", default?.label, Icons.Outlined.MusicNote),
            PickerOption(Settings.MUSIC_OFF, "None", "No music button", Icons.Outlined.Block),
        ),
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

/** How the music setting reads in settings. */
fun musicSummary(choice: String, apps: List<LaunchableApp>): String = when (choice) {
    Settings.MUSIC_OFF -> "None"
    Settings.MUSIC_DEFAULT -> "Default music app"
    else -> apps.firstOrNull { it.key == choice }?.label ?: "Default music app (the chosen one is gone)"
}
