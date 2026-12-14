package com.floe.app.data

import com.floe.app.api.Song

/** Genres as songs' tags give them, for Liked songs' genre pills. */
object SongGenres {
    /** A song's genres, as its tag lists them ("Rock; Folk" is both). */
    fun of(song: Song): List<String> =
        song.genre?.split(';', '/', ',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()

    /**
     * The genres among [songs], the most songs first (then A to Z), at most [count]. "Metal"
     * and "metal" are one, named as most of its songs spell it.
     */
    fun top(songs: List<Song>, count: Int = 12): List<String> =
        songs.flatMap { of(it).distinctBy(String::lowercase) }
            .groupBy { it.lowercase() }
            .values.sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first().lowercase() })
            .take(count)
            .map { spellings -> spellings.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key }

    /** Whether [song] is [genre] (in any capitals). */
    fun has(song: Song, genre: String): Boolean = of(song).any { it.equals(genre, ignoreCase = true) }
}
