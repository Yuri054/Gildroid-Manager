package com.floe.app

import com.floe.app.data.SongGenres
import org.junit.Assert.assertEquals
import org.junit.Test

class GenreNamesTest {
    @Test
    fun smallLetterGenresGetCapitals() {
        assertEquals("Dungeon Synth", SongGenres.pretty("dungeon synth"))
        assertEquals("Rock and Roll", SongGenres.pretty("rock and roll"))
        assertEquals("Old School Dungeon Synth", SongGenres.pretty("old school dungeon synth"))
        assertEquals("Lo-Fi", SongGenres.pretty("lo-fi"))
        assertEquals("The Blues", SongGenres.pretty("the blues"))
    }

    @Test
    fun genresWithCapitalsStayAsTheyAre() {
        assertEquals("IDM", SongGenres.pretty("IDM"))
        assertEquals("Heavy Metal", SongGenres.pretty("Heavy Metal"))
    }

    @Test
    fun theServersOwnCapitalsWin() {
        assertEquals("Dungeon Synth", SongGenres.best(listOf("dungeon synth", "Dungeon Synth")))
        assertEquals("New Age", SongGenres.best(listOf("new age")))
    }
}
