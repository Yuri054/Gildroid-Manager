package com.floe.app

import com.floe.app.api.ArtworkSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkTest {
    @Test fun deezerAlbumsSkipsBlankCovers() {
        val body = """{"data":[
            {"title":"Blue","cover_big":"https://e-cdns-images.dzcdn.net/images/cover/abc/500x500.jpg","cover_xl":"https://e-cdns-images.dzcdn.net/images/cover/abc/1000x1000.jpg","artist":{"name":"Joni"}},
            {"title":"None","cover_xl":"https://e-cdns-images.dzcdn.net/images/cover//1000x1000.jpg"}
        ],"total":2}"""
        val out = ArtworkSources.deezerAlbums(body)
        assertEquals(1, out.size)
        assertEquals("Blue", out[0].title)
        assertEquals("Joni", out[0].subtitle)
        assertEquals(ArtworkSources.DEEZER, out[0].source)
        assert(out[0].thumb.endsWith("500x500.jpg"))
    }

    @Test fun deezerArtistsSkipsSilhouettes() {
        val body = """{"data":[
            {"name":"Joni Mitchell","picture_big":"https://x/images/artist/a1/500x500.jpg","picture_xl":"https://x/images/artist/a1/1000x1000.jpg"},
            {"name":"Nobody","picture_xl":"https://x/images/artist//1000x1000.jpg"}
        ]}"""
        val out = ArtworkSources.deezerArtists(body)
        assertEquals(listOf("Joni Mitchell"), out.map { it.title })
    }

    @Test fun itunesSizesUp() {
        val body = """{"resultCount":1,"results":[{"collectionName":"Blue","artistName":"Joni Mitchell","artworkUrl100":"https://is1-ssl.mzstatic.com/image/thumb/Music/x/100x100bb.jpg"}]}"""
        val o = ArtworkSources.itunesAlbums(body).single()
        assert(o.url.endsWith("1200x1200bb.jpg"))
        assert(o.thumb.endsWith("400x400bb.jpg"))
        assertEquals(1200, o.size)
    }

    @Test fun musicBrainzGroupsJoinCredits() {
        val body = """{"release-groups":[{"id":"g1","title":"Watch the Throne","artist-credit":[{"name":"JAY-Z","joinphrase":" & "},{"name":"Kanye West"}]}]}"""
        assertEquals(listOf(Triple("g1", "Watch the Throne", "JAY-Z & Kanye West")), ArtworkSources.musicBrainzGroups(body))
    }

    @Test fun coverArtArchivePrefersFrontAndHttps() {
        val body = """{"images":[
            {"front":false,"image":"http://coverartarchive.org/release/r/back.jpg","thumbnails":{}},
            {"front":true,"image":"http://coverartarchive.org/release/r/front.jpg","thumbnails":{"250":"http://coverartarchive.org/release/r/f-250.jpg","500":"http://coverartarchive.org/release/r/f-500.jpg","1200":"http://coverartarchive.org/release/r/f-1200.jpg"}}
        ]}"""
        val o = ArtworkSources.coverArtArchiveFront(body, "T", "A")!!
        assertEquals("https://coverartarchive.org/release/r/f-1200.jpg", o.url)
        assertEquals("https://coverartarchive.org/release/r/f-500.jpg", o.thumb)
        assertEquals(1200, o.size)
        assertNull(ArtworkSources.coverArtArchiveFront("""{"images":[]}""", "T", "A"))
    }

    @Test fun wikipediaSkipsDrawings() {
        assertEquals(listOf("Joni_Mitchell"), ArtworkSources.wikipediaPages("""{"pages":[{"id":1,"key":"Joni_Mitchell","title":"Joni Mitchell"}]}"""))
        val photo = """{"title":"Joni Mitchell","description":"Canadian musician","thumbnail":{"source":"https://upload.wikimedia.org/t.jpg"},"originalimage":{"source":"https://upload.wikimedia.org/o.jpg","width":2000,"height":2500}}"""
        val o = ArtworkSources.wikipediaImage(photo)!!
        assertEquals("https://upload.wikimedia.org/o.jpg", o.url)
        assertEquals(960, o.size)
        assertNull(ArtworkSources.wikipediaImage("""{"title":"Logo","originalimage":{"source":"https://upload.wikimedia.org/logo.svg","width":100}}"""))
        assertNull(ArtworkSources.wikipediaImage("""{"title":"No picture"}"""))
    }

    @Test fun wikimediaOriginalsBecomeCopies() {
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Joni_Mitchell_1983.jpg/960px-Joni_Mitchell_1983.jpg",
            ArtworkSources.wikimediaSized("https://upload.wikimedia.org/wikipedia/commons/a/ab/Joni_Mitchell_1983.jpg"),
        )
        val copy = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/X.jpg/330px-X.jpg"
        assertEquals(copy, ArtworkSources.wikimediaSized(copy))
        assertEquals("https://e-cdns-images.dzcdn.net/a.jpg", ArtworkSources.wikimediaSized("https://e-cdns-images.dzcdn.net/a.jpg"))
        assertEquals("https://upload.wikimedia.org/wikipedia/en/c/cd/Logo.svg", ArtworkSources.wikimediaSized("https://upload.wikimedia.org/wikipedia/en/c/cd/Logo.svg"))
        // A big photo comes as the copy; a small one as it is.
        val big = """{"title":"J","originalimage":{"source":"https://upload.wikimedia.org/wikipedia/commons/a/ab/J.jpg","width":3000}}"""
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/J.jpg/960px-J.jpg", ArtworkSources.wikipediaImage(big)!!.url)
        val small = """{"title":"J","originalimage":{"source":"https://upload.wikimedia.org/wikipedia/commons/a/ab/J.jpg","width":800}}"""
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/a/ab/J.jpg", ArtworkSources.wikipediaImage(small)!!.url)
    }

    @Test fun interleaveTakesTurns() {
        assertEquals(listOf(1, 10, 2, 20, 3), ArtworkSources.interleave(listOf(listOf(1, 2, 3), listOf(10, 20), emptyList())))
    }

    @Test fun audioDbArtistsTakesPhotoAndBackgroundsNotLogos() {
        val body = """{"artists":[{"strArtist":"Staind",
            "strArtistThumb":"https://r2.theaudiodb.com/images/media/artist/thumb/a.jpg",
            "strArtistFanart":"https://r2.theaudiodb.com/images/media/artist/fanart/b.jpg",
            "strArtistFanart2":null,"strArtistFanart3":"",
            "strArtistLogo":"https://r2.theaudiodb.com/images/media/artist/logo/c.png"}]}"""
        val out = ArtworkSources.audioDbArtists(body)
        assertEquals(listOf("Photo", "Background"), out.map { it.subtitle })
        assertEquals("Staind", out[0].title)
        assertEquals(ArtworkSources.AUDIODB, out[0].source)
    }

    @Test fun audioDbNothingFound() {
        assertEquals(emptyList<Any>(), ArtworkSources.audioDbArtists("""{"artists":null}"""))
    }

    @Test fun wikidataKeepsMusiciansAndReadsImages() {
        val search = """{"search":[
            {"id":"Q1","label":"Staind","description":"American rock band"},
            {"id":"Q2","label":"Staind","description":"Wikimedia disambiguation page"}
        ]}"""
        assertEquals(listOf("Q1"), ArtworkSources.wikidataMusicIds(search))
        assertEquals(listOf("Q9"), ArtworkSources.wikidataSearchIds("""{"query":{"search":[{"title":"Q9"}]}}"""))
        val entities = """{"entities":{
            "Q1":{"labels":{"en":{"value":"Staind"}},"descriptions":{"en":{"value":"American rock band"}},
                  "claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Staind live 2011.jpg"}}}]}},
            "Q3":{"claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Logo.svg"}}}]}}
        }}"""
        val out = ArtworkSources.wikidataImages(entities, listOf("Q1", "Q3"))
        assertEquals(1, out.size)
        assertEquals("https://commons.wikimedia.org/wiki/Special:FilePath/Staind_live_2011.jpg?width=960", out[0].url)
        assertEquals("Staind", out[0].title)
    }
}
