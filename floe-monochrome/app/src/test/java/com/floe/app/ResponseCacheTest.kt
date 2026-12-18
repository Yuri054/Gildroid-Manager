package com.floe.app

import com.floe.app.api.FromPhoneOnly
import com.floe.app.api.NotKept
import com.floe.app.api.ResponseCache
import com.floe.app.api.Server
import com.floe.app.api.Subsonic
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class ResponseCacheTest {
    private val body = """{"subsonic-response":{"status":"ok","version":"1.16.1","albumList2":{"album":[{"id":"a1","name":"Blue","coverArt":"al-a1"}]}}}"""

    @Test fun keepsByCallAndParameters() {
        val cache = ResponseCache(Files.createTempDirectory("kept").toFile())
        val p = listOf("type" to "newest", "size" to 20)
        cache.write("getAlbumList2", p, body)
        assertEquals(body, cache.read("getAlbumList2", p))
        assertNull(cache.read("getAlbumList2", listOf("type" to "random", "size" to 20)))
        cache.clear()
        assertNull(cache.read("getAlbumList2", p))
    }

    @Test fun answersFromThePhoneOnlyWhenAsked() = runBlocking {
        val cache = ResponseCache(Files.createTempDirectory("kept").toFile())
        // An address nothing answers at: only the kept answer can be used.
        val api = Subsonic(Server("http://127.0.0.1:9", "u", "s", "t"), cache)
        cache.write("getAlbumList2", listOf("type" to "newest", "size" to 20, "offset" to 0, "genre" to null), body)
        val albums = withContext(FromPhoneOnly) { api.albumList(com.floe.app.api.AlbumList.NEWEST, 20) }
        assertEquals(listOf("Blue"), albums.map { it.name })
        val missing = runCatching { withContext(FromPhoneOnly) { api.albumList(com.floe.app.api.AlbumList.RANDOM, 20) } }
        assertEquals(NotKept::class.java, missing.exceptionOrNull()?.javaClass)
    }
}
