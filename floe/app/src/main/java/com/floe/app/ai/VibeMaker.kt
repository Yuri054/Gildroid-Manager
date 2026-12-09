package com.floe.app.ai

import com.floe.app.FloeApp
import com.floe.app.api.Gemini
import com.floe.app.api.Song
import com.floe.app.api.Subsonic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Fetches the library (kept a while), asks Gemini for a mix, and keeps the last one. */
class VibeMaker(private val app: FloeApp) {
    private var library: List<Song>? = null
    private var libraryFor: String? = null
    private var libraryAt = 0L

    private val _last = MutableStateFlow<VibeMix?>(null)
    /** The last mix made, so it's still there after leaving the screen. */
    val last: StateFlow<VibeMix?> = _last.asStateFlow()

    fun forget() { _last.value = null; library = null }

    /** Every song on the server (up to [MAX_SONGS]); [progress] hears how many so far. */
    suspend fun library(api: Subsonic, progress: (Int) -> Unit = {}): List<Song> {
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

    suspend fun make(vibe: String, count: Int, progress: (String) -> Unit): VibeMix {
        val api = app.api ?: error("Not signed in.")
        val key = app.settings.geminiKey.value.ifBlank { error("Add a Gemini API key in Settings first.") }
        progress("Looking through your library…")
        val all = library(api) { progress("Looking through your library… $it songs") }
        if (all.isEmpty()) error("Your server has no songs yet.")
        val catalogue = Vibe.catalogue(all)
        progress(
            if (catalogue.songs.size < catalogue.total) "Asking Gemini, with ${catalogue.songs.size} of your ${catalogue.total} songs…"
            else "Asking Gemini, with all ${catalogue.total} of your songs…",
        )
        val request = Gemini.request(Vibe.system, Vibe.prompt(vibe, count, catalogue), Vibe.schema)
        val text = Gemini.generate(key, app.settings.geminiModel.value, request)
        return Vibe.parse(vibe, text, catalogue, count).also { _last.value = it }
    }

    private companion object {
        const val PAGE = 500
        const val MAX_SONGS = 30_000
        const val KEEP_MS = 6 * 60 * 60 * 1000L
    }
}
