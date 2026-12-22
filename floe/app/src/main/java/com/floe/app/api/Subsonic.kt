package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** The server said no: [code] is the Subsonic error code (40 is a wrong username or password). */
class SubsonicException(val code: Int, message: String) : IOException(message)

/**
 * Whether the server could be reached when last asked. While it can't, screens keep showing what
 * the phone kept, with the songs that aren't downloaded greyed out.
 */
object Reach {
    private val _offline = kotlinx.coroutines.flow.MutableStateFlow(false)
    val offline: kotlinx.coroutines.flow.StateFlow<Boolean> = _offline
    fun lost() { _offline.value = true }
    fun found() { _offline.value = false }
}

/** Talks to a Subsonic-compatible server (Navidrome, Gonic, Airsonic, Subsonic…). */
open class Subsonic(val server: Server, private val kept: ResponseCache? = null) {
    /** Told after any change to a playlist's songs, or a playlist made or deleted. */
    var onPlaylistsChanged: (() -> Unit)? = null


    /** Calls [method] and returns the "subsonic-response" object, or throws with a message fit to show. */
    open suspend fun call(method: String, vararg params: Pair<String, Any?>): JSONObject =
        call(method, params.toList())

    open suspend fun call(method: String, params: List<Pair<String, Any?>>): JSONObject = withContext(Dispatchers.IO) {
        val keep = kept != null && method in ResponseCache.KEPT
        if (coroutineContext[FromPhoneOnly.Key] != null) {
            return@withContext parse((if (keep) kept?.read(method, params) else null) ?: throw NotKept())
        }
        val body = try {
            get(server.endpoint(method, params))
        } catch (e: UnknownHostException) {
            Reach.lost()
            throw IOException("Can't find the server. Check the address and your connection.", e)
        } catch (e: ConnectException) {
            Reach.lost()
            throw IOException("The server isn't answering. Is it running, and is the port right?", e)
        } catch (e: SocketTimeoutException) {
            Reach.lost()
            throw IOException("The server took too long to answer.", e)
        } catch (e: SSLException) {
            throw IOException("A secure connection couldn't be made: ${e.message}", e)
        }
        Reach.found()
        parse(body).also { if (keep) kept?.write(method, params, body) }
    }

    /**
     * Calls [method] with its parameters in the body, which every server takes, for ones too long
     * for an address: a queue, or a note. [client] signs it with another name than "Floe".
     */
    suspend fun post(method: String, params: List<Pair<String, Any?>>, client: String? = null): JSONObject = withContext(Dispatchers.IO) {
        fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
        val body = (server.authQuery().let { q -> if (client == null) q else q.replace("&c=${Server.CLIENT}", "&c=" + enc(client)) } + "&f=json" +
            params.filter { it.second != null }.joinToString("") { (k, v) -> "&$k=" + enc(v.toString()) }).toByteArray()
        val conn = URL("${server.url}/rest/$method").openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(body.size)
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.setRequestProperty("Accept", "application/json")
        try {
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException(if (code == 413) "The server won't take that much at once." else "The server answered with error $code.")
            parse(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun get(address: String): String {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            // It answered, whatever it said: it can be reached.
            Reach.found()
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                throw IOException("No music server at that address (it answered 404). Check the address.")
            }
            if (code !in 200..299) {
                throw IOException("The server answered with error $code.")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    open suspend fun ping() { call("ping") }

    open suspend fun albumList(type: AlbumList, size: Int = 30, offset: Int = 0, genre: String? = null): List<Album> =
        call("getAlbumList2", "type" to type.type, "size" to size, "offset" to offset, "genre" to genre)
            .optJSONObject("albumList2").list("album").map(Album::from)

    open suspend fun genres(): List<Genre> =
        call("getGenres").optJSONObject("genres").list("genre").map(Genre::from).filter { it.name.isNotBlank() }

    open suspend fun songsByGenre(genre: String, count: Int = 200): List<Song> =
        call("getSongsByGenre", "genre" to genre, "count" to count).optJSONObject("songsByGenre").list("song").map(Song::from)

    /** An artist's best-known songs, where the server knows them (Navidrome does, through Last.fm). */
    open suspend fun topSongs(artistName: String, count: Int = 10): List<Song> =
        call("getTopSongs", "artist" to artistName, "count" to count).optJSONObject("topSongs").list("song").map(Song::from)

    /**
     * Songs like the song, album or artist [id] names (getSimilarSongs): Navidrome answers from
     * Last.fm when its Last.fm agent is on, and with nothing otherwise.
     */
    open suspend fun similarSongs(id: String, count: Int = 50): List<Song> =
        call("getSimilarSongs", "id" to id, "count" to count).optJSONObject("similarSongs").list("song").map(Song::from)

    /** Songs like the artist [id]'s, from them and artists like them (getSimilarSongs2). */
    open suspend fun similarSongs2(id: String, count: Int = 50): List<Song> =
        call("getSimilarSongs2", "id" to id, "count" to count).optJSONObject("similarSongs2").list("song").map(Song::from)

    /** What the server knows about an artist from the internet: a biography, links and similar artists. */
    open suspend fun artistInfo(id: String, count: Int = 12): ArtistInfo {
        val o = call("getArtistInfo2", "id" to id, "count" to count).optJSONObject("artistInfo2")
        val similar = o.list("similarArtist").map(Artist::from).map { a -> AlbumCovers.ofArtist(a.id)?.let { a.copy(coverArt = it) } ?: a }
        return ArtistInfo(
            biography = o?.str("biography")?.let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim() }?.ifEmpty { null },
            lastFmUrl = o?.str("lastFmUrl"),
            musicBrainzId = o?.str("musicBrainzId"),
            similar = similar,
        )
    }

    /** Artists like this one, where the server knows them. */
    open suspend fun similarArtists(id: String, count: Int = 12): List<Artist> =
        call("getArtistInfo2", "id" to id, "count" to count).optJSONObject("artistInfo2").list("similarArtist").map(Artist::from)
            // With the picture the artist list names (and Save all covers saved), when it's known.
            .map { a -> AlbumCovers.ofArtist(a.id)?.let { a.copy(coverArt = it) } ?: a }

    open suspend fun artists(): List<Artist> =
        call("getArtists").optJSONObject("artists").list("index").flatMap { it.list("artist") }.map { o ->
            // The artist list says which picture each artist has; elsewhere the server may name it differently.
            AlbumCovers.noteArtist(o.getString("id"), o.str("coverArt"))
            Artist.from(o)
        }

    open suspend fun artist(id: String): ArtistDetail {
        val o = call("getArtist", "id" to id).getJSONObject("artist")
        return ArtistDetail(Artist.from(o), SplitAlbums.merge(o.list("album").map(Album::from)))
    }

    open suspend fun album(id: String): AlbumDetail {
        val o = call("getAlbum", "id" to id).getJSONObject("album")
        val album = Album.from(o)
        val songs = o.list("song").map(Song::from)
        // An album the server split in two (or more): all of its songs, on one page.
        val others = album.artistId?.let { a ->
            runCatching { SplitAlbums.others(album, call("getArtist", "id" to a).getJSONObject("artist").list("album").map(Album::from)) }.getOrNull()
        }.orEmpty()
        if (others.isEmpty()) return AlbumDetail(album, songs)
        val parts = listOf(songs) + others.map { other ->
            runCatching { call("getAlbum", "id" to other.id).getJSONObject("album").list("song").map(Song::from) }.getOrDefault(emptyList())
        }
        val all = SplitAlbums.songs(parts)
        return AlbumDetail(album.copy(songCount = all.size, duration = all.sumOf { it.duration }), all)
    }

    /** One song, by its id. */
    open suspend fun song(id: String): Song = Song.from(call("getSong", "id" to id).getJSONObject("song"))

    /** Notes [songs] the screen has, so a playlist change can tell what an id from another server is. */
    open fun know(songs: List<Song>) {}

    open suspend fun playlists(): List<Playlist> =
        call("getPlaylists").optJSONObject("playlists").list("playlist").map(Playlist::from)

    open suspend fun playlist(id: String): PlaylistDetail {
        val o = call("getPlaylist", "id" to id).getJSONObject("playlist")
        return PlaylistDetail(Playlist.from(o), o.list("entry").map(Song::from))
    }

    open suspend fun search(query: String, artists: Int = 10, albums: Int = 12, songs: Int = 40): SearchResults {
        val o = call(
            "search3", "query" to query,
            "artistCount" to artists, "albumCount" to albums, "songCount" to songs,
        ).optJSONObject("searchResult3")
        return SearchResults(o.list("artist").map(Artist::from), SplitAlbums.merge(o.list("album").map(Album::from)), o.list("song").map(Song::from))
    }

    /** Likes kept on the phone for servers that can't keep them; set on the api Floe uses. */
    var localLikes: com.floe.app.data.LocalLikes? = null

    open suspend fun starred(): Starred {
        val local = localLikes ?: return serverStarred()
        // A server that keeps no likes (Bandcamp's) has only the phone's.
        val fromServer = try {
            serverStarred()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Starred(emptyList(), emptyList(), emptyList())
        }
        return local.applyTo(fromServer)
    }

    protected suspend fun serverStarred(): Starred {
        val o = call("getStarred2").optJSONObject("starred2")
        return Starred(o.list("artist").map(Artist::from), o.list("album").map(Album::from), o.list("song").map(Song::from))
    }

    /** A page of songs matching [query]; an empty query lists every song on Navidrome and most others. */
    open suspend fun searchSongs(query: String, count: Int = 500, offset: Int = 0): List<Song> =
        call("search3", "query" to query, "songCount" to count, "songOffset" to offset, "artistCount" to 0, "albumCount" to 0)
            .optJSONObject("searchResult3").list("song").map(Song::from)

    open suspend fun randomSongs(size: Int = 100): List<Song> =
        call("getRandomSongs", "size" to size).optJSONObject("randomSongs").list("song").map(Song::from)

    /** Stars or unstars a song, album or artist. */
    open suspend fun setStarred(id: String, kind: StarKind, starred: Boolean) {
        call(if (starred) "star" else "unstar", kind.param to id)
    }

    /** "Now playing" ([submission] false) or a finished listen ([submission] true, [time] when it started). */
    open suspend fun scrobble(id: String, submission: Boolean, time: Long? = null) {
        call("scrobble", "id" to id, "submission" to submission, "time" to time)
    }

    /**
     * Has the server make a share page for [id] (a song, album or playlist) and returns its link.
     * With [publicAddress], the link opens there instead of at the address Floe signs in with.
     * Navidrome needs EnableSharing on; others may not share at all.
     */
    open suspend fun createShare(id: String, description: String?, publicAddress: String?): String {
        val share = call("createShare", "id" to id, "description" to description)
            .optJSONObject("shares")?.list("share")?.firstOrNull()
        val url = share?.str("url") ?: throw IOException("The server made no share link")
        return Server.publicLink(url, server.url, publicAddress)
    }

    open suspend fun createPlaylist(name: String, songIds: List<String>): String? {
        val params = listOf<Pair<String, Any?>>("name" to name) + songIds.map { "songId" to it }
        return call("createPlaylist", params).optJSONObject("playlist")?.str("id").also { onPlaylistsChanged?.invoke() }
    }

    /** Sets a playlist's songs to exactly [songIds], in that order. */
    open suspend fun replacePlaylist(playlistId: String, songIds: List<String>) {
        call("createPlaylist", listOf<Pair<String, Any?>>("playlistId" to playlistId) + songIds.map { "songId" to it })
        onPlaylistsChanged?.invoke()
    }

    open suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        call("updatePlaylist", listOf<Pair<String, Any?>>("playlistId" to playlistId) + songIds.map { "songIdToAdd" to it })
        onPlaylistsChanged?.invoke()
    }

    open suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>) {
        call("updatePlaylist", listOf<Pair<String, Any?>>("playlistId" to playlistId) + indexes.map { "songIndexToRemove" to it })
        onPlaylistsChanged?.invoke()
    }

    /** Renames a playlist and sets its description. */
    open suspend fun updatePlaylistDetails(playlistId: String, name: String, comment: String, public: Boolean? = null) {
        call("updatePlaylist", listOf<Pair<String, Any?>>("playlistId" to playlistId, "name" to name, "comment" to comment, "public" to public))
    }

    open suspend fun deletePlaylist(id: String) {
        call("deletePlaylist", "id" to id)
        onPlaylistsChanged?.invoke()
    }

    companion object {
        /** Unwraps a JSON reply, turning a "failed" status into a [SubsonicException]. */
        fun parse(body: String): JSONObject {
            val text = body.trim()
            // Some servers answer some calls in XML though asked for JSON (Bandcamp's has been
            // seen to), and some answer a change with nothing at all.
            if (text.isEmpty()) return JSONObject().put("status", "ok")
            val root = if (text.startsWith("<?xml") || text.startsWith("<subsonic-response")) {
                SubsonicXml.toJson(text) ?: throw IOException("That doesn't look like a Subsonic or Navidrome server.")
            } else try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw IOException("That doesn't look like a Subsonic or Navidrome server.", e)
            }
            val r = root.optJSONObject("subsonic-response")
                ?: throw IOException("That doesn't look like a Subsonic or Navidrome server.")
            if (r.optString("status") != "ok") {
                val err = r.optJSONObject("error")
                val code = err?.optInt("code") ?: 0
                throw SubsonicException(code, friendly(code, err?.optString("message").orEmpty()))
            }
            return r
        }

        private fun friendly(code: Int, message: String): String = when (code) {
            40 -> "Wrong username or password."
            41 -> "This server doesn't accept token sign-in."
            50 -> "Your account isn't allowed to do that."
            70 -> "Not found on the server. It may have been removed."
            20, 30 -> "This server's API is too old or too new for Floe: $message"
            else -> message.ifEmpty { "The server reported error $code." }
        }
    }
}

/**
 * Subsonic's XML replies, read into the same shape as its JSON ones: an element's attributes
 * become fields, its children objects (an array where there are several of one name), and
 * its text "value" (or, with nothing else in it, the field itself, as a biography is).
 */
internal object SubsonicXml {
    fun toJson(xml: String): JSONObject? = runCatching {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
        val top = doc.documentElement
        if (top.nodeName.substringAfter(':') != "subsonic-response") return null
        JSONObject().put("subsonic-response", element(top))
    }.getOrNull()

    private fun element(e: org.w3c.dom.Element): Any {
        val o = JSONObject()
        val attrs = e.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            if (a.nodeName == "xmlns" || a.nodeName.startsWith("xmlns:")) continue
            o.put(a.nodeName, a.nodeValue)
        }
        val text = StringBuilder()
        val children = LinkedHashMap<String, MutableList<Any>>()
        val nodes = e.childNodes
        for (i in 0 until nodes.length) {
            when (val n = nodes.item(i)) {
                is org.w3c.dom.Element -> children.getOrPut(n.nodeName.substringAfter(':')) { mutableListOf() }.add(element(n))
                is org.w3c.dom.Text -> text.append(n.data)
            }
        }
        val words = text.toString().trim()
        if (o.length() == 0 && children.isEmpty()) return words
        for ((name, list) in children) o.put(name, if (list.size == 1) list[0] else org.json.JSONArray(list))
        if (words.isNotEmpty()) o.put("value", words)
        return o
    }
}

enum class StarKind(val param: String) { SONG("id"), ALBUM("albumId"), ARTIST("artistId") }
