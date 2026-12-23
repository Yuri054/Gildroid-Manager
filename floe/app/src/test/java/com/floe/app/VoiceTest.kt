package com.floe.app

import com.floe.app.player.Listen
import com.floe.app.player.VoiceAsk
import com.floe.app.player.VoiceAsk.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    private fun check(said: String, kind: Kind, name: String = "", by: String = "", shuffle: Boolean = false) {
        val a = VoiceAsk.of(said)
        assertEquals(said, listOf(kind, name, by, shuffle), listOf(a.kind, a.name, a.by, a.shuffle))
    }

    @Test fun readsWhatWasSaid() {
        check("", Kind.ANYTHING)
        check("play", Kind.ANYTHING)
        check("play some music on Floe", Kind.ANYTHING)
        check("Hey Google, play music on flow", Kind.ANYTHING)
        check("shuffle my music", Kind.ANYTHING, shuffle = true)
        check("shuffle", Kind.ANYTHING, shuffle = true)
        check("play my liked songs", Kind.LIKED)
        check("shuffle my favourites on floe", Kind.LIKED, shuffle = true)
        check("yellow by coldplay", Kind.BEST, "yellow", "coldplay")
        check("Coldplay", Kind.BEST, "Coldplay")
        check("play some Coldplay", Kind.BEST, "Coldplay")
        check("songs by Iron Maiden", Kind.ARTIST, "Iron Maiden")
        check("play the album Powerslave by Iron Maiden", Kind.ALBUM, "Powerslave", "Iron Maiden")
        check("the Powerslave album", Kind.ALBUM, "Powerslave")
        check("play my gym playlist", Kind.PLAYLIST, "gym")
        check("shuffle the playlist Road Trip on Floe", Kind.PLAYLIST, "Road Trip", shuffle = true)
        check("the song Yellow by Coldplay", Kind.SONG, "Yellow", "Coldplay")
        check("play some jazz music", Kind.GENRE, "jazz")
        check("Coldplay radio", Kind.RADIO, "Coldplay")
        check("play something like Coldplay", Kind.RADIO, "Coldplay")
        check("the radio station Groove Salad", Kind.STATION, "Groove Salad")
        check("play the latest episode of Radiolab", Kind.PODCAST, "Radiolab")
        check("the podcast Hard Fork", Kind.PODCAST, "Hard Fork")
        check("play the Hard Fork podcast", Kind.PODCAST, "Hard Fork")
    }

    @Test fun keepsAllTheWordsForNamesThatLookLikePatterns() {
        assertEquals("Stand by Me", VoiceAsk.of("Stand by Me").words)
        assertEquals("play with fire", VoiceAsk.of("play with fire on Floe").words)
        assertEquals("Roxy Music", VoiceAsk.of("Roxy Music").words)
        check("Go with the Flow", Kind.BEST, "Go with the Flow")
    }

    @Test fun takesAssistantsWordForTheKind() {
        val song = VoiceAsk.of("stand by me ben e king", "vnd.android.cursor.item/audio", title = "Stand by Me", artist = "Ben E. King")
        assertEquals(listOf(Kind.SONG, "Stand by Me", "Ben E. King"), listOf(song.kind, song.name, song.by))
        assertEquals(Kind.ARTIST, VoiceAsk.of("coldplay", "vnd.android.cursor.item/artist", artist = "Coldplay").kind)
        assertEquals(Kind.LIKED, VoiceAsk.of("", "vnd.android.cursor.item/playlist", playlist = "liked songs").kind)
        // Named as a kind but without the name: the words decide.
        assertEquals("yellow", VoiceAsk.of("yellow by coldplay", "vnd.android.cursor.item/audio").name)
        assertEquals(Kind.ANYTHING, VoiceAsk.of("", "vnd.android.cursor.item/*").kind)
    }

    @Test fun knowsWhenGoogleOpenedIt() {
        assertTrue(Listen.isGoogle("android-app://com.google.android.googlequicksearchbox"))
        assertTrue(Listen.isGoogle("android-app://com.google.android.apps.bard/"))
        assertFalse(Listen.isGoogle("android-app://com.sec.android.app.launcher"))
        assertFalse(Listen.isGoogle(null))
    }

    @Test fun triesAgainWhileGoogleHoldsTheMicrophone() {
        val busy = 8; val silence = 6; val network = 2
        assertTrue(Listen.shouldRetry(busy, 0, byGoogle = false, spoke = false))
        assertFalse(Listen.shouldRetry(busy, 5, byGoogle = true, spoke = false))
        assertTrue(Listen.shouldRetry(silence, 0, byGoogle = true, spoke = false))
        assertFalse(Listen.shouldRetry(silence, 0, byGoogle = false, spoke = false))
        assertFalse(Listen.shouldRetry(silence, 0, byGoogle = true, spoke = true))
        assertFalse(Listen.shouldRetry(network, 0, byGoogle = true, spoke = false))
    }

    @Test fun fitsNamesToSpeech() {
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("AC/DC", "acdc"))
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("Beyoncé", "beyonce"))
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("The Beatles", "beatles"))
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("Don’t Stop", "dont stop"))
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("Yellow - 2011 Remaster", "yellow"))
        assertEquals(VoiceAsk.SAME, VoiceAsk.fit("(What's the Story) Morning Glory?", "what's the story morning glory"))
        assertEquals(VoiceAsk.STARTS, VoiceAsk.fit("Yellow Submarine", "yellow"))
        assertEquals(VoiceAsk.HAS, VoiceAsk.fit("Big Yellow Taxi", "yellow"))
        assertEquals(0, VoiceAsk.fit("Yellowcard", "yellow"))
        assertTrue(VoiceAsk.fit("Anything", "") == 0)
    }
}
