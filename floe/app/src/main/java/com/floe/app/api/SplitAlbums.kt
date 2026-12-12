package com.floe.app.api

/**
 * An album the server lists twice: when its songs' tags disagree (a release date, a MusicBrainz
 * id), Navidrome makes an album of each. Same name, same artist, same kind of release: one album.
 */
object SplitAlbums {
    private fun key(a: Album) = listOf(a.name.trim().lowercase(), a.artist.trim().lowercase(), a.releaseTypes.sorted().joinToString(",")).joinToString("\u0000")

    /** The albums with each split one made whole: the part with the most songs, counting them all. */
    fun merge(albums: List<Album>): List<Album> {
        val groups = albums.groupBy(::key)
        if (groups.size == albums.size) return albums
        val done = HashSet<String>()
        return albums.mapNotNull { a ->
            val k = key(a)
            if (!done.add(k)) return@mapNotNull null
            val parts = groups.getValue(k)
            if (parts.size == 1) a
            else parts.maxBy { it.songCount }.copy(
                songCount = parts.sumOf { it.songCount },
                duration = parts.sumOf { it.duration },
                starred = parts.any { it.starred },
                year = parts.mapNotNull { it.year }.minOrNull(),
            )
        }
    }

    /** The other parts of [album] among [albums] (the artist's). */
    fun others(album: Album, albums: List<Album>): List<Album> = albums.filter { it.id != album.id && key(it) == key(album) }

    /** The songs of all the parts, in disc and track order, each song once. */
    fun songs(parts: List<List<Song>>): List<Song> {
        val seen = ArrayList<Song>()
        parts.flatten().forEach { s ->
            if (seen.none { it.id == s.id || (it.title.equals(s.title, ignoreCase = true) && kotlin.math.abs(it.duration - s.duration) <= 2) }) seen += s
        }
        return seen.withIndex().sortedWith(compareBy({ it.value.disc ?: 1 }, { it.value.track ?: Int.MAX_VALUE }, { it.index })).map { it.value }
    }
}
