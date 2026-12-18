package com.gildroid.manager

import com.gildroid.manager.data.Releases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    private val json = """
        {
          "tag_name": "v1.7",
          "name": "Word Nerd 1.7",
          "body": "## What's new\n- History",
          "html_url": "https://github.com/Yuri054/Word-Nerd/releases/tag/v1.7",
          "published_at": "2026-12-01T10:00:00Z",
          "assets": [
            { "name": "notes.txt", "size": 10, "browser_download_url": "https://example.com/notes.txt" },
            { "name": "WordNerd-1.7.apk", "size": 1675052, "browser_download_url": "https://example.com/WordNerd-1.7.apk" }
          ]
        }
    """.trimIndent()

    @Test fun parsesRelease() {
        val r = Releases.parse(json)
        assertEquals("1.7", r.version)
        assertEquals("Word Nerd 1.7", r.title)
        assertEquals("https://example.com/WordNerd-1.7.apk", r.apkUrl)
        assertEquals(1675052L, r.apkSize)
        assertEquals("2026-12-01T10:00:00Z", r.publishedAt)
        assertTrue(r.notes.startsWith("## What's new"))
    }

    @Test fun releaseWithoutApk() {
        val r = Releases.parse("""{"tag_name":"1.0","assets":[],"published_at":null}""")
        assertNull(r.apkUrl)
        assertEquals("1.0", r.version)
        assertEquals("1.0", r.title)
        assertEquals("", r.publishedAt)
    }

    @Test fun comparesVersionsNumerically() {
        assertTrue(Releases.isNewer("1.10", "1.9"))
        assertTrue(Releases.isNewer("v2.0", "1.9.9"))
        assertTrue(Releases.isNewer("1.4.1", "1.4"))
        assertFalse(Releases.isNewer("1.4", "1.4.0"))
        assertFalse(Releases.isNewer("1.3", "1.4"))
        assertFalse(Releases.isNewer("", "1.0"))
    }

    @Test fun releaseIsNewerThanDevBuild() {
        assertTrue(Releases.isNewer("1.0", "1.0-dev"))
        assertFalse(Releases.isNewer("1.0-beta", "1.0-dev"))
        assertTrue(Releases.isNewer("1.3", "1.0-dev"))
    }

    private val list = """
        [
          {"tag_name":"scribidib-v1.1","draft":true,"prerelease":false,"assets":[]},
          {"tag_name":"v1.2","draft":false,"prerelease":false,"assets":[{"name":"GildroidManager-1.2.apk","size":3,"browser_download_url":"https://e/m12.apk"}]},
          {"tag_name":"scribidib-v1.0","draft":false,"prerelease":false,"assets":[{"name":"Scribidib-1.0.apk","size":2,"browser_download_url":"https://e/s10.apk"}]},
          {"tag_name":"v1.3-beta","draft":false,"prerelease":true,"assets":[]},
          {"tag_name":"v1.10","draft":false,"prerelease":false,"assets":[{"name":"GildroidManager-1.10.apk","size":4,"browser_download_url":"https://e/m110.apk"}]},
          {"tag_name":"nightly","draft":false,"prerelease":false,"assets":[]}
        ]
    """.trimIndent()

    @Test fun picksNewestReleaseWithPlainTags() {
        val r = Releases.pickLatest(list, "")!!
        assertEquals("1.10", r.version)
        assertEquals("https://e/m110.apk", r.apkUrl)
    }

    @Test fun picksNewestReleaseWithPrefix() {
        val r = Releases.pickLatest(list, "scribidib-")!!
        assertEquals("1.0", r.version)
        assertEquals("https://e/s10.apk", r.apkUrl)
    }

    @Test fun historyIsNewestFirstAndSkipsDraftsAndOtherApps() {
        assertEquals(listOf("1.10", "1.2"), Releases.pickAll(list, "").map { it.version })
        assertEquals(listOf("1.0"), Releases.pickAll(list, "scribidib-").map { it.version })
        assertEquals(emptyList<String>(), Releases.pickAll(list, "other-").map { it.version })
    }

    @Test fun floeAndFloeMonochromeKeepTheirOwnReleases() {
        val json = """[
            {"tag_name": "floe-monochrome-v1.8.3", "assets": []},
            {"tag_name": "floe-v1.6.16", "assets": []}
        ]"""
        assertEquals(listOf("1.6.16"), Releases.pickAll(json, "floe-").map { it.version })
        assertEquals(listOf("1.8.3"), Releases.pickAll(json, "floe-monochrome-").map { it.version })
    }

    @Test fun noMatchingRelease() {
        assertNull(Releases.pickLatest(list, "other-"))
        assertNull(Releases.pickLatest("[]", ""))
    }
}
