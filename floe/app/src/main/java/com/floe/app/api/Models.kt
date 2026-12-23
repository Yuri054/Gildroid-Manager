package com.floe.app.api

import org.json.JSONArray
import org.json.JSONObject

/** A song's loudness: how many dB would bring it, or its whole album, to ReplayGain's usual level (-18 LUFS). */
data class ReplayGain(val track: Float?, val album: Float?) {
    fun toJson(): JSONObject = JSONObject().apply {
        track?.let { put("trackGain", it.toDouble()) }
        album?.let { put("albumGain", it.toDouble()) }
    }

    companion object {
        /** [o] as OpenSubsonic sends it (`{"trackGain": -9.5, "albumGain": -6, …}`); null when it says nothing. */
        fun from(o: JSONObject?): ReplayGain? {
            fun gain(key: String) = o?.optDouble(key)?.toFloat()?.takeIf { it.isFinite() }
            val track = gain("trackGain")
            val album = gain("albumGain")
            return if (track == null && album == null) null else ReplayGain(track, album)
        }
    }
}

/** A song (a Subsonic "child"). [duration] is in seconds. */
data class Song(
    val id: String,
    val title: String,
    val artist: String = "",
    val artistId: String? = null,
    val album: String = "",
    val albumId: String? = null,
    val coverArt: String? = null,
    val duration: Int = 0,
    val track: Int? = null,
    val disc: Int? = null,
    val year: Int? = null,
    val starred: Boolean = false,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val genre: String? = null,
    /** When it was added to the server (ISO 8601, so it sorts as text). */
    val created: String = "",
    /** How many times you've played it, where the server counts. */
    val playCount: Int = 0,
    /** The file's size in bytes, where the server says. */
    val size: Long = 0,
    /** When you liked it (ISO 8601, so it sorts as text), where the server or the phone says. */
    val starredAt: String = "",
    /** The genre as the song's tag gives it, whatever Floe shows (see [FloeGenres]); what's kept on the phone. */
    val tagGenre: String? = genre,
    /**
     * Who else made it, where the server says (OpenSubsonic `contributors`, from the file's tags):
     * each a role ("composer", "producer", "performer"), its detail ("guitar") and a name. For credits.
     */
    val contributors: List<Contributor> = emptyList(),
    /** How loud it is, from the file's ReplayGain tags, where the server says; for volume levelling. */
    val replayGain: ReplayGain? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("artist", artist); put("album", album)
        artistId?.let { put("artistId", it) }
        albumId?.let { put("albumId", it) }
        coverArt?.let { put("coverArt", it) }
        put("duration", duration)
        track?.let { put("track", it) }
        disc?.let { put("discNumber", it) }
        year?.let { put("year", it) }
        if (starred) put("starred", starredAt.ifEmpty { "yes" })
        suffix?.let { put("suffix", it) }
        bitRate?.let { put("bitRate", it) }
        tagGenre?.let { put("genre", it) }
        if (created.isNotEmpty()) put("created", created)
        if (playCount > 0) put("playCount", playCount)
        replayGain?.let { put("replayGain", it.toJson()) }
    }

    companion object {
        fun from(o: JSONObject) = Song(
            id = o.getString("id"),
            title = Renames.song(o.getString("id"), NameTags.clean(o.optString("title").ifEmpty { o.optString("name") }.ifEmpty { "Untitled" })),
            artist = o.optString("artist"),
            artistId = o.str("artistId"),
            album = Renames.album(o.str("albumId"), NameTags.clean(o.optString("album"))),
            albumId = o.str("albumId") ?: o.str("parent"),
            // The album's cover when it's known: the same picture, fetched and kept once.
            coverArt = AlbumCovers.of(o.str("albumId")) ?: o.str("coverArt"),
            duration = o.optInt("duration"),
            track = o.int("track"),
            disc = o.int("discNumber"),
            year = o.int("year"),
            starred = o.has("starred"),
            suffix = o.str("suffix"),
            bitRate = o.int("bitRate"),
            genre = FloeGenres.of(o.str("albumId") ?: o.str("parent"), o.str("genre")),
            tagGenre = o.str("genre"),
            created = o.optString("created"),
            playCount = o.optInt("playCount"),
            size = o.optLong("size"),
            starredAt = o.optString("starred").takeIf { it.firstOrNull()?.isDigit() == true }.orEmpty(),
            contributors = o.optJSONArray("contributors")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val c = a.optJSONObject(i) ?: return@mapNotNull null
                    val name = c.optJSONObject("artist")?.optString("name").orEmpty()
                    if (name.isBlank()) null else Contributor(c.optString("role"), c.optString("subRole"), name, c.optJSONObject("artist")?.str("id"))
                }
            }.orEmpty(),
            replayGain = ReplayGain.from(o.optJSONObject("replayGain")),
        )
    }
}

/** One of a [Song]'s [Song.contributors]. */
data class Contributor(val role: String, val subRole: String, val name: String, val artistId: String? = null)

data class Album(
    val id: String,
    val name: String,
    val artist: String = "",
    val artistId: String? = null,
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val starred: Boolean = false,
    /** When it was added to the server, and when you starred it (ISO 8601, so they sort as text). */
    val created: String = "",
    val starredAt: String = "",
    /** The release date as far as the server knows it ("2008", "2008-09" or "2008-09-12"; OpenSubsonic). */
    val releaseDate: String? = null,
    /** What kind of release the server says it is ("album", "single", "ep", "compilation"...; OpenSubsonic), lower case. */
    val releaseTypes: List<String> = emptyList(),
    /** Whether the server marks it a compilation (OpenSubsonic). */
    val compilation: Boolean = false,
    /** The genre as the album's tags give it, whatever Floe shows (see [FloeGenres]). */
    val tagGenre: String? = genre,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("artist", artist)
        artistId?.let { put("artistId", it) }
        coverArt?.let { put("coverArt", it) }
        put("songCount", songCount); put("duration", duration)
        year?.let { put("year", it) }
        tagGenre?.let { put("genre", it) }
        if (starred) put("starred", starredAt.ifEmpty { "yes" })
        if (created.isNotEmpty()) put("created", created)
        releaseDate?.let { put("releaseDate", it) }
        if (releaseTypes.isNotEmpty()) put("releaseTypes", org.json.JSONArray(releaseTypes))
        if (compilation) put("isCompilation", true)
    }

    companion object {
        fun from(o: JSONObject): Album = Album(
            id = o.getString("id"),
            name = Renames.album(o.getString("id"), NameTags.clean(o.optString("name").ifEmpty { o.optString("title") }.ifEmpty { o.optString("album") }.ifEmpty { "Untitled" })),
            artist = o.optString("artist"),
            artistId = o.str("artistId"),
            coverArt = o.str("coverArt"),
            songCount = o.optInt("songCount"),
            duration = o.optInt("duration"),
            year = o.int("year"),
            genre = FloeGenres.of(o.getString("id"), o.str("genre")),
            tagGenre = o.str("genre"),
            starred = o.has("starred"),
            created = o.optString("created"),
            starredAt = o.optString("starred"),
            releaseDate = releaseDateOf(o) ?: o.str("releaseDate"),
            releaseTypes = o.optJSONArray("releaseTypes")?.let { arr -> List(arr.length()) { arr.optString(it).trim().lowercase() }.filter { it.isNotEmpty() } }.orEmpty(),
            compilation = o.optBoolean("isCompilation"),
        ).also { AlbumCovers.note(it.id, it.coverArt) }
    }
}

data class Artist(
    val id: String,
    val name: String,
    val albumCount: Int = 0,
    val coverArt: String? = null,
    val starred: Boolean = false,
    val starredAt: String = "",
    /** Their MusicBrainz id, where the server says (OpenSubsonic, from the files' tags). */
    val musicBrainzId: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("albumCount", albumCount)
        coverArt?.let { put("coverArt", it) }
        if (starred) put("starred", starredAt.ifEmpty { "yes" })
    }

    companion object {
        fun from(o: JSONObject) = Artist(
            id = o.getString("id"),
            name = o.optString("name").ifEmpty { "Unknown artist" },
            albumCount = o.optInt("albumCount"),
            coverArt = o.str("coverArt"),
            starred = o.has("starred"),
            starredAt = o.optString("starred"),
            musicBrainzId = o.str("musicBrainzId"),
        )
    }
}

data class Playlist(
    val id: String,
    val name: String,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val owner: String = "",
    val comment: String = "",
    /** When it last changed (ISO 8601). */
    val changed: String = "",
    /** Whether other people on the server can see it. */
    val public: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("songCount", songCount); put("duration", duration)
        coverArt?.let { put("coverArt", it) }
        put("owner", owner); put("comment", comment); put("changed", changed); put("public", public)
    }

    companion object {
        fun from(o: JSONObject) = Playlist(
            id = o.getString("id"),
            name = o.optString("name").ifEmpty { "Untitled" },
            songCount = o.optInt("songCount"),
            duration = o.optInt("duration"),
            coverArt = o.str("coverArt"),
            owner = o.optString("owner"),
            comment = o.optString("comment"),
            changed = o.optString("changed").ifEmpty { o.optString("created") },
            public = o.optBoolean("public"),
        )
    }
}

data class Genre(val name: String, val songCount: Int = 0, val albumCount: Int = 0) {
    companion object {
        fun from(o: JSONObject) = Genre(
            name = o.optString("value").ifEmpty { o.optString("name") },
            songCount = o.optInt("songCount"),
            albumCount = o.optInt("albumCount"),
        )
    }
}

class ArtistDetail(val artist: Artist, val albums: List<Album>)
class AlbumDetail(val album: Album, val songs: List<Song>)
class ArtistInfo(val biography: String?, val lastFmUrl: String?, val musicBrainzId: String?, val similar: List<Artist>)
class PlaylistDetail(val playlist: Playlist, val songs: List<Song>)
class SearchResults(val artists: List<Artist>, val albums: List<Album>, val songs: List<Song>) {
    val isEmpty get() = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()
}
class Starred(val artists: List<Artist>, val albums: List<Album>, val songs: List<Song>)

/** The ways the server can list albums (getAlbumList2's "type"). */
enum class AlbumList(val type: String, val label: String) {
    NEWEST("newest", "Recently added"),
    RECENT("recent", "Recently played"),
    FREQUENT("frequent", "Most played"),
    STARRED("starred", "Liked"),
    RANDOM("random", "Discover"),
    BY_NAME("alphabeticalByName", "A to Z"),
    BY_ARTIST("alphabeticalByArtist", "By artist"),
    BY_GENRE("byGenre", "Genre"),
}

internal fun JSONObject.str(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null

internal fun JSONObject.int(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key).takeIf { it != 0 || optString(key) == "0" } else null

/**
 * The objects under [key], whether the server sent an array or (as some older servers
 * do for a single item) a lone object.
 */
internal fun JSONObject?.list(key: String): List<JSONObject> {
    if (this == null) return emptyList()
    return when (val v = opt(key)) {
        is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
        is JSONObject -> listOf(v)
        else -> emptyList()
    }
}

/**
 * An album's release date as the server gives it: the original release's (OpenSubsonic
 * `originalReleaseDate`) before this edition's, and only if it's in the year the server lists, so a
 * remaster tagged with its own date (...And Justice for All, 1988, tagged 2018-11-02) shows the
 * original's year, and its day is looked up instead ([com.floe.app.data.ReleaseDates]).
 */
private fun releaseDateOf(o: JSONObject): String? {
    fun date(d: JSONObject?): String? {
        d ?: return null
        val y = d.optInt("year")
        val m = d.optInt("month")
        val day = d.optInt("day")
        return when {
            y <= 0 -> null
            m !in 1..12 -> "$y"
            day !in 1..31 -> "%d-%02d".format(y, m)
            else -> "%d-%02d-%02d".format(y, m, day)
        }
    }
    val year = o.optInt("year")
    return listOfNotNull(date(o.optJSONObject("originalReleaseDate")), date(o.optJSONObject("releaseDate")))
        .firstOrNull { year <= 0 || it.startsWith("$year") }
}
