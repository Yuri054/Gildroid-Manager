package com.floe.app

import com.floe.app.api.Album
import com.floe.app.api.Artist
import com.floe.app.api.Monochrome
import com.floe.app.api.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonochromeTest {
    private val tracks = """{"tracks":[
        {"trackId":123456789012345678,"title":"One More Time","artistNames":["Daft Punk"],"artistIds":["27"],
         "releaseId":"10398629","artwork":"f2/6a/abc","duration":320000,"trackNumber":1},
        {"id":"999","title":"No Artist","releaseId":"10398629","artwork":"https://cdn.example/cover.jpg","duration":180000}
    ]}"""

    private val releases = """{"releases":[
        {"releaseId":"10398629","title":"Discovery","artistNames":["Daft Punk"],"artistIds":["27"],
         "artwork":"https://cdn.example/cover.jpg","releaseDate":"2001-02-26","trackCount":14}
    ]}"""

    private val artists = """{"artists":[
        {"artistId":"27","name":"Daft Punk","avatar":"https://cdn.example/daft.jpg","albumCount":4}
    ]}"""

    private val release = """{"releaseId":"10398629","title":"Discovery","artists":[{"artistId":"27","name":"Daft Punk"}],
        "artwork":"https://cdn.example/cover.jpg","releaseDate":"2001-02-26","trackCount":2,
        "tracks":[
            {"trackId":"1","title":"One More Time","duration":320000,"trackNumber":1,"artists":[{"artistId":"27","name":"Daft Punk"}]},
            {"trackId":"2","title":"Aerodynamic","duration":200000,"trackNumber":2,"artists":[{"artistId":"27","name":"Daft Punk"}]}
        ]}"""

    private val artist = """{"artistId":"27","name":"Daft Punk","avatar":"https://cdn.example/daft.jpg",
        "releases":[{"releaseId":"10398629","title":"Discovery","artistNames":["Daft Punk"],"releaseDate":"2001-02-26","trackCount":14}],
        "tracks":[{"trackId":"1","title":"One More Time","duration":320000,"artistNames":["Daft Punk"]}]}"""

    @Test fun artworkListsAndMissingArtworkAreHandled() {
        val body = """{"tracks":[
            {"trackId":"x","title":"Wrapped","releaseId":"9","artwork":[{"url":"https://cdn.example/a.jpg"}]},
            {"trackId":"y","title":"Bare","releaseId":"9"}
        ]}"""
        val found = Monochrome.searchTracks(body)
        assertEquals("https://cdn.example/a.jpg", found[0].coverArt)
        // No picture at all: use the release as the key a chosen cover can replace.
        assertEquals("mc:al:9", found[1].coverArt)
    }

    @Test fun albumAndArtistJsonRoundTrip() {
        val album = Album(
            id = "mc:al:1", name = "Discovery", artist = "Daft Punk", artistId = "mc:ar:2",
            coverArt = "https://cdn.example/cover.jpg", year = 2001, releaseDate = "2001-02-26",
            releaseTypes = listOf("album"), tagGenre = "Electronic; House",
        )
        val back = Album.from(album.toJson())
        assertEquals("2001-02-26", back.releaseDate)
        assertEquals("Electronic; House", back.tagGenre)
        assertEquals("album", back.releaseTypes.single())
        assertEquals("https://cdn.example/cover.jpg", back.coverArt)
        val artist = Artist(id = "mc:ar:2", name = "Daft Punk", albumCount = 4, coverArt = "https://cdn.example/daft.jpg")
        val artistBack = Artist.from(artist.toJson())
        assertEquals("Daft Punk", artistBack.name)
        assertEquals("https://cdn.example/daft.jpg", artistBack.coverArt)
    }

    @Test fun idsCarryTheirKindAndStreamsUseTheRawId() {
        assertTrue(Monochrome.isId("mc:t:1"))
        assertTrue(Monochrome.isTrack("mc:t:1"))
        assertTrue(Monochrome.isAlbum("mc:al:2"))
        assertTrue(Monochrome.isArtist("mc:ar:3"))
        assertFalse(Monochrome.isTrack("mc:al:2"))
        assertFalse(Monochrome.isId("server-id"))
        assertEquals("mc:t:1", Monochrome.TRACK_PREFIX + Monochrome.rawTrack("mc:t:1"))
        assertEquals(
            "https://conductor.monochrome.st/v2/play/1?q=lossless&s=tok",
            Monochrome.playApiUrl("mc:t:1", "lossless", "tok"),
        )
        assertEquals(
            "https://conductor.monochrome.st/v2/play/1?q=lossless&s=tok",
            Monochrome.playApiUrl("1", "lossless", "tok"),
        )
        assertEquals("lossless", Monochrome.qualityFor(0))
        assertEquals("high", Monochrome.qualityFor(192))
        assertEquals("low", Monochrome.qualityFor(128))
    }

    @Test fun theSessionGoesOnMonochromeUrlsOnly() {
        assertEquals(
            "https://conductor.monochrome.st/audio/1?s=tok",
            Monochrome.withSession("https://conductor.monochrome.st/audio/1", "tok"),
        )
        assertEquals(
            "https://conductor.monochrome.st/audio/1?a=1&s=tok#frag",
            Monochrome.withSession("https://conductor.monochrome.st/audio/1?a=1&s=old#frag", "tok"),
        )
        assertEquals(
            "https://cdn.example/audio/1?x=1",
            Monochrome.withSession("https://cdn.example/audio/1?x=1", "tok"),
        )
        assertTrue(Monochrome.isStreamUrl("https://conductor.monochrome.st/audio/1?s=tok"))
        assertTrue(Monochrome.isStreamUrl("https://tracks.monochrome.st/track/1?s=tok"))
        assertFalse(Monochrome.isStreamUrl("https://cdn.example/audio/1"))
    }

    @Test fun tracksBecomePlayableSongs() {
        val found = Monochrome.searchTracks(tracks)
        assertEquals(2, found.size)
        val song = found[0]
        assertEquals("mc:t:123456789012345678", song.id)
        assertEquals("One More Time", song.title)
        assertEquals("Daft Punk", song.artist)
        assertEquals("mc:ar:27", song.artistId)
        assertEquals("mc:al:10398629", song.albumId)
        assertEquals(320, song.duration)
        assertEquals(1, song.track)
        // A TIDAL image id becomes a TIDAL image address.
        assertEquals("https://resources.tidal.com/images/f2/6a/abc/640x640.jpg", song.coverArt)
        // No artist is still playable; a full cover address stays as it is.
        assertEquals("Unknown Artist", found[1].artist)
        assertEquals("https://cdn.example/cover.jpg", found[1].coverArt)
        assertEquals(180, found[1].duration)
    }

    @Test fun albumsAndArtistsReadTheirDatesCountsAndArt() {
        val album = Monochrome.searchReleases(releases).single()
        assertEquals("mc:al:10398629", album.id)
        assertEquals("Discovery", album.name)
        assertEquals("Daft Punk", album.artist)
        assertEquals("mc:ar:27", album.artistId)
        assertEquals("2001-02-26", album.releaseDate)
        assertEquals(2001, album.year)
        assertEquals(14, album.songCount)
        val artist = Monochrome.searchArtists(artists).single()
        assertEquals("mc:ar:27", artist.id)
        assertEquals("Daft Punk", artist.name)
        assertEquals(4, artist.albumCount)
        assertEquals("https://cdn.example/daft.jpg", artist.coverArt)
    }

    @Test fun aReleaseBringsItsSongsAndPutsThemInIt() {
        val detail = Monochrome.parseRelease(release, "10398629")!!
        assertEquals("mc:al:10398629", detail.album.id)
        assertEquals(2, detail.songs.size)
        assertEquals(listOf("One More Time", "Aerodynamic"), detail.songs.map { it.title })
        assertTrue(detail.songs.all { it.albumId == detail.album.id && it.album == "Discovery" })
        assertEquals("mc:ar:27", detail.album.artistId)
    }

    @Test fun anArtistBringsReleasesAndTopSongs() {
        val found = Monochrome.parseArtist(artist, "27")!!
        assertEquals("Daft Punk", found.detail.artist.name)
        assertEquals(listOf("mc:al:10398629"), found.detail.albums.map { it.id })
        assertEquals(listOf("One More Time"), found.topSongs.map { it.title })
    }

    @Test fun whatIsOnTheServerIsNotShownAgain() {
        val library = Monochrome.ServerLibrary(
            songs = listOf(
                Song("s1", "One More Time", "Daft Punk", album = "Discovery"),
                Song("s2", "Get Lucky", "Daft Punk feat. Pharrell Williams", album = "Random Access Memories"),
            ),
            albums = listOf(Album("a1", "Discovery", "Daft Punk")),
            artists = listOf(Artist("r1", "Daft Punk")),
        )
        // Monochrome's copies, with their own ids, match by title and artist.
        val mono = Song("mc:t:1", "One More Time", "Daft Punk")
        val remix = Song("mc:t:2", "One More Time (Remaster)", "Daft Punk")
        val other = Song("mc:t:3", "One More Time", "Some Other Band")
        assertTrue(library.hasSong(mono))
        assertTrue(library.hasSong(remix))
        assertFalse(library.hasSong(other))
        assertTrue(library.hasAlbum(Album("mc:al:1", "Discovery", "Daft Punk")))
        assertFalse(library.hasAlbum(Album("mc:al:2", "Homework", "Daft Punk")))
        assertTrue(library.hasArtist(Artist("mc:ar:1", "Daft Punk")))
        assertFalse(library.hasArtist(Artist("mc:ar:2", "Justice")))
        // A featured credit is the same artist; a short name isn't found inside a longer one.
        assertTrue(library.hasSong(Song("mc:t:4", "Get Lucky", "Daft Punk feat. Pharrell Williams")))
        assertFalse(library.hasArtist(Artist("mc:ar:3", "Daft")))
        // The server's own entries are what the index was built from, never Monochrome ids.
        val empty = Monochrome.ServerLibrary(songs = listOf(mono))
        assertFalse(empty.hasSong(mono))
        assertNull(Monochrome.parseRelease("""{"title":""}"""))
    }

    @Test fun theApiPlayAddressIsReadBack() {
        assertEquals("123" to "high", Monochrome.unresolvedOf(Monochrome.unresolvedStreamUrl("mc:t:123", 320)))
        assertEquals("123" to "lossless", Monochrome.unresolvedOf(Monochrome.unresolvedStreamUrl("mc:t:123", 0)))
        assertNull(Monochrome.unresolvedOf(Monochrome.playApiUrl("mc:t:123", "lossless", "tok")))
        assertNull(Monochrome.unresolvedOf("https://cdn.example/v2/play/123?q=low"))
        assertEquals(
            "https://conductor.monochrome.st/v2/play/1?q=low&s=tok&failed=r1",
            Monochrome.playApiUrl("mc:t:1", "low", "tok", failed = "r1"),
        )
    }

    @Test fun anApiArtistHasSinglesAndABiography() {
        val body = """{"artistId":"27","name":"Daft Punk",
            "biography":"French duo with [wimpLink artistId=\"1\"]Thomas[/wimpLink].<br/>Formed in 1993.",
            "albums":[{"releaseId":"1","title":"Discovery","releaseType":"ALBUM"}],
            "singles":[{"releaseId":"2","title":"One More Time","releaseType":"SINGLE"}],
            "compilations":[{"releaseId":"3","title":"Musique","releaseType":"COMPILATION"}]}"""
        val r = Monochrome.parseArtist(body)!!
        assertEquals(listOf("Discovery", "One More Time", "Musique"), r.detail.albums.map { it.name })
        assertEquals("French duo with Thomas.\nFormed in 1993.", r.bio)
    }
}
