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
}
