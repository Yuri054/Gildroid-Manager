package com.floe.app.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Genres Floe has set for albums, for a library whose tags don't say well (a developer option).
 *
 * Completely reversible by design: nothing goes to the server or into your files (the Subsonic
 * API can't change tags anyway). They live only in their own file on the phone, and are put in
 * place as albums and songs are read, only while the option is on. Everything that keeps a song
 * (the play log, downloads, the queue) keeps the genre its tag gives, and the play log is shown
 * with these only while they're on. Turned off, every genre is the tag's again; removed, the
 * file is gone.
 */
object FloeGenres {
    /** An album as the server listed it, with its tag's genre and the one Floe set (null: none found). */
    class Entry(
        val id: String,
        val name: String,
        val artist: String,
        val artistId: String?,
        val coverArt: String?,
        val year: Int?,
        val songCount: Int,
        val tag: String?,
        val floe: String?,
        /** "found": from what Last.fm or Deezer say; "guess": Gemini's own idea. */
        val source: String,
    ) {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("artist", artist)
            .putOpt("artistId", artistId).putOpt("coverArt", coverArt).putOpt("year", year).put("songCount", songCount)
            .putOpt("tag", tag).putOpt("floe", floe).put("source", source)

        fun album() = Album(id, name, artist, artistId, coverArt, songCount, 0, year, shown, tagGenre = tag)

        val shown: String? get() = floe ?: tag

        companion object {
            fun from(o: JSONObject) = Entry(
                o.getString("id"), o.optString("name"), o.optString("artist"), o.str("artistId"), o.str("coverArt"),
                o.int("year"), o.optInt("songCount"), o.str("tag"), o.str("floe"), o.optString("source", "found"),
            )
        }
    }

    private val entries = ConcurrentHashMap<String, Entry>()
    @Volatile private var file: File? = null
    @Volatile var on: Boolean = false
        private set

    private val _version = MutableStateFlow(0)
    /** Goes up with each change (turned on or off, tagged, removed), so what shows genres can look again. */
    val version: StateFlow<Int> = _version

    fun load(f: File, on: Boolean) {
        file = f
        this.on = on
        runCatching {
            if (!f.isFile) return
            val list = JSONObject(f.readText()).optJSONArray("albums") ?: return
            for (i in 0 until list.length()) list.optJSONObject(i)?.let { o -> runCatching { Entry.from(o) }.getOrNull()?.let { entries[it.id] = it } }
        }
    }

    fun setOn(value: Boolean) { on = value; _version.value++ }

    val count: Int get() = entries.size
    val tagged: Int get() = entries.values.count { it.floe != null }
    fun has(id: String) = entries.containsKey(id)
    fun all(): List<Entry> = entries.values.toList()

    fun put(list: List<Entry>) {
        list.forEach { entries[it.id] = it }
        save()
    }

    /** Sets [album]'s genre by hand (null or blank: back to its tag's). */
    fun set(album: Album, genre: String?) {
        val e = entries[album.id]
        entries[album.id] = Entry(
            album.id, e?.name ?: album.name, e?.artist ?: album.artist, e?.artistId ?: album.artistId, e?.coverArt ?: album.coverArt,
            e?.year ?: album.year, e?.songCount ?: album.songCount, e?.tag ?: album.tagGenre, genre?.trim()?.ifEmpty { null }, "you",
        )
        save()
    }

    /** Whether [id] has a genre Floe shows in place of its tag's. */
    fun set(id: String): Boolean = entries[id]?.floe != null

    /** Forgets every genre Floe set, and deletes the file they were kept in. */
    fun removeAll() {
        entries.clear()
        file?.let { f -> runCatching { f.delete(); File(f.parentFile, f.name + ".tmp").delete() } }
        _version.value++
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            val arr = org.json.JSONArray()
            entries.values.forEach { arr.put(it.toJson()) }
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(JSONObject().put("albums", arr).toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        _version.value++
    }

    /** The genre to show for album [albumId], whose tag says [tag]: Floe's while it's on and has one. */
    fun of(albumId: String?, tag: String?): String? {
        if (!on || albumId == null) return tag
        return entries[albumId]?.floe ?: tag
    }

    /**
     * The genre for a listen to album [albumId] whose song had no genre tag: the album's own tag as
     * the server lists it, or Floe's while it's on. Null when the album isn't known.
     */
    fun forUntagged(albumId: String?): String? {
        val e = entries[albumId ?: return null] ?: return null
        return if (on) e.floe ?: e.tag else e.tag
    }

    /** Whether Floe's genres are in use: on, and some set. */
    val active: Boolean get() = on && entries.values.any { it.floe != null }

    /** The genres as Floe shows them, over the albums it knows, with how many albums and songs. */
    fun genres(): List<Genre> = entries.values.filter { it.shown != null }
        .groupBy { it.shown!!.trim().lowercase() }
        .map { (_, list) -> Genre(com.floe.app.data.SongGenres.best(list.map { it.shown!!.trim() }), list.sumOf { it.songCount }, list.size) }

    /** The albums Floe shows as [genre], A to Z. */
    fun albums(genre: String): List<Album> = entries.values
        .filter { it.shown?.trim()?.equals(genre.trim(), ignoreCase = true) == true }
        .sortedBy { it.name.lowercase() }
        .map { it.album() }
}
