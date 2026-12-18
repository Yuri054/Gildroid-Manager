package com.floe.app.ai

import com.floe.app.FloeApp
import com.floe.app.api.Gemini
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import com.floe.app.data.Period
import com.floe.app.data.Stats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock

/** Fetches the library (kept a while), asks Gemini for a mix, and keeps the last one. */
class VibeMaker(private val app: FloeApp) {
    private var library: List<Song>? = null
    private var libraryFor: String? = null
    private var libraryAt = 0L
    private val libraryLock = kotlinx.coroutines.sync.Mutex()

    private val _last = MutableStateFlow<VibeMix?>(null)
    /** The last mix made, so it's still there after leaving the screen. */
    val last: StateFlow<VibeMix?> = _last.asStateFlow()

    fun forget() { _last.value = null; library = null }

    /** Every song on the server (up to [MAX_SONGS]); [progress] hears how many so far. */
    suspend fun library(api: Subsonic, progress: (Int) -> Unit = {}): List<Song> =
        libraryLock.withLock { readLibrary(api, progress) }

    private suspend fun readLibrary(api: Subsonic, progress: (Int) -> Unit): List<Song> {
        val who = api.server.url + "\n" + api.server.user
        library?.let { if (libraryFor == who && System.currentTimeMillis() - libraryAt < KEEP_MS) return it }
        val songs = LinkedHashMap<String, Song>()
        var offset = 0
        while (songs.size < MAX_SONGS) {
            val page = api.searchSongs("", PAGE, offset)
            page.forEach { songs[it.id] = it }
            progress(songs.size)
            if (page.size < PAGE) break
            offset += PAGE
        }
        // Servers that don't list everything for an empty search: a wide random sample instead.
        if (songs.isEmpty()) {
            repeat(8) {
                api.randomSongs(500).forEach { songs[it.id] = it }
                progress(songs.size)
            }
        }
        // Mark the starred ones, which a plain search may not.
        runCatching { api.starred().songs }.getOrNull()?.forEach { s -> songs[s.id] = (songs[s.id] ?: s).copy(starred = true) }
        return songs.values.toList().also {
            library = it
            libraryFor = who
            libraryAt = System.currentTimeMillis()
        }
    }

    /**
     * Asks Gemini for a mix to [vibe]; or, [fromListening], to what you play most (with [vibe],
     * which may then be blank, as something extra).
     */
    suspend fun make(vibe: String, count: Int, fromListening: Boolean = false, progress: (String) -> Unit): VibeMix {
        val api = app.api ?: error("Not signed in.")
        val key = app.settings.geminiKey.value.ifBlank { error("Add a Gemini API key in Settings first.") }
        val stats = if (fromListening) {
            progress("Reading your listening stats…")
            val hidden = app.library.hidden.value
            val plays = withContext(Dispatchers.IO) { app.plays.all() }.filter { it.albumId == null || it.albumId !in hidden }
            Stats.of(plays, Period.ALL)
        } else {
            null
        }
        val taste = stats?.let(Vibe::taste)
        if (fromListening && taste == null) {
            error("Floe needs a few more listens first (${Vibe.MIN_TASTE_PLAYS} or so) to know what you like.")
        }
        progress("Looking through your library…")
        val all = library(api) { progress("Looking through your library… $it songs") }
        if (all.isEmpty()) error("Your server has no songs yet.")
        val catalogue = Vibe.catalogue(all, first = stats?.topSongs?.take(200)?.map { it.key }?.toSet().orEmpty())
        progress(
            if (catalogue.songs.size < catalogue.total) "Asking Gemini, with ${catalogue.songs.size} of your ${catalogue.total} songs…"
            else "Asking Gemini, with all ${catalogue.total} of your songs…",
        )
        val prompt = if (taste != null) Vibe.tastePrompt(vibe, count, taste, catalogue) else Vibe.prompt(vibe, count, catalogue)
        val request = Gemini.request(Vibe.system, prompt, Vibe.schema)
        val text = Gemini.generate(key, app.settings.geminiModel.value, request)
        val asked = if (taste != null) vibe.ifBlank { FROM_LISTENING } else vibe
        return Vibe.parse(asked, text, catalogue, count).also { _last.value = it }
    }

    companion object {
        /** What a mix from your listening is asked as, when nothing was typed. */
        const val FROM_LISTENING = "Made from your listening"

        private const val PAGE = 500
        private const val MAX_SONGS = 30_000
        private const val KEEP_MS = 6 * 60 * 60 * 1000L
    }
}
