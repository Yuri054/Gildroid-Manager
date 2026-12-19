package com.floe.app.data

import android.content.Context
import android.content.SharedPreferences
import com.floe.app.api.Album
import com.floe.app.api.ArtworkSources
import com.floe.app.api.PlayCounts
import com.floe.app.api.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Songs, albums and artists you've said you're not interested in, as Spotify's "Not interested"
 * and "Don't play this artist": kept out of radio, mixes, autoplay and Monochrome's
 * recommendations. Nothing is hidden from your own library or search. Kept on the phone;
 * Settings can clear it.
 *
 * Songs and albums are kept by title and artist as well as by id, so another copy of the same
 * song (the server's and Monochrome's) is left out too.
 */
object NotInterested {
    private var prefs: SharedPreferences? = null

    private val _songs = MutableStateFlow<Set<String>>(emptySet())
    private val _albums = MutableStateFlow<Set<String>>(emptySet())
    private val _artists = MutableStateFlow<Set<String>>(emptySet())
    /** Song keys ([songKey]). */
    val songs: StateFlow<Set<String>> = _songs.asStateFlow()
    /** Album keys ([albumKey]) and ids. */
    val albums: StateFlow<Set<String>> = _albums.asStateFlow()
    /** Artists' plain names. */
    val artists: StateFlow<Set<String>> = _artists.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("not-interested", Context.MODE_PRIVATE)
        prefs = p
        _songs.value = p.getStringSet("songs", emptySet()).orEmpty().toSet()
        _albums.value = p.getStringSet("albums", emptySet()).orEmpty().toSet()
        _artists.value = p.getStringSet("artists", emptySet()).orEmpty().toSet()
    }

    /** How many things are on the list. */
    val count: Int get() = _songs.value.size + _albums.value.size + _artists.value.size

    private fun firstArtist(name: String) = ArtworkSources.plainName(name.split(", ").first())

    fun songKey(s: Song): String = PlayCounts.key(s.title) + "|" + firstArtist(s.artist)
    fun albumKey(a: Album): String = PlayCounts.key(a.name) + "|" + firstArtist(a.artist)

    fun isSong(s: Song): Boolean = songKey(s) in _songs.value || s.id in _songs.value
    fun isArtist(name: String): Boolean = name.split(", ").any { ArtworkSources.plainName(it) in _artists.value }
    fun isAlbum(a: Album): Boolean = a.id in _albums.value || albumKey(a) in _albums.value

    /** Whether [s] should stay out of what Floe picks: the song, its album or its artist. */
    fun blocks(s: Song): Boolean = isSong(s) || isArtist(s.artist) ||
        (s.albumId != null && s.albumId in _albums.value) ||
        (s.album.isNotBlank() && PlayCounts.key(s.album) + "|" + firstArtist(s.artist) in _albums.value)

    fun blocksAlbum(a: Album): Boolean = isAlbum(a) || isArtist(a.artist)

    fun setSong(s: Song, on: Boolean) = save("songs", _songs, setOf(songKey(s), s.id), on)
    fun setAlbum(a: Album, on: Boolean) = save("albums", _albums, setOf(albumKey(a), a.id), on)
    fun setArtist(name: String, on: Boolean) = save("artists", _artists, setOf(firstArtist(name)), on)

    fun clear() {
        prefs?.edit()?.clear()?.apply()
        _songs.value = emptySet(); _albums.value = emptySet(); _artists.value = emptySet()
    }

    private fun save(key: String, flow: MutableStateFlow<Set<String>>, items: Set<String>, on: Boolean) {
        val now = if (on) flow.value + items.filter { it.isNotBlank() && !it.startsWith("|") } else flow.value - items
        flow.value = now
        prefs?.edit()?.putStringSet(key, now)?.apply()
    }
}
