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
            .map { spellings -> best(spellings.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }) }

    /**
     * How to show a genre: as it's spelt if it has any capitals, else in capitals the way most
     * servers write them ("dungeon synth" is Dungeon Synth, "rock and roll" Rock and Roll).
     * Bandcamp's tags come all in small letters.
     */
    fun pretty(name: String): String {
        if (name.any { it.isUpperCase() }) return name
        var first = true
        return name.split(' ').joinToString(" ") { word ->
            val small = !first && word in SMALL_WORDS
            first = false
            if (small) word else word.split('-').joinToString("-") { part -> part.replaceFirstChar { it.titlecase() } }
        }
    }

    /** Of the ways [spellings] (most used first) write one genre, the one to show. */
    fun best(spellings: List<String>): String = spellings.firstOrNull { s -> s.any { it.isUpperCase() } } ?: pretty(spellings.first())

    private val SMALL_WORDS = setOf("and", "of", "the", "n", "in", "a", "or", "to", "for", "on", "with", "&")

    /** Whether [song] is [genre] (in any capitals). */
    fun has(song: Song, genre: String): Boolean = of(song).any { it.equals(genre, ignoreCase = true) }
}
