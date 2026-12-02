package com.gildroid.manager.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** GitHub refused the request because the hourly limit for this network is used up. */
class RateLimitedException(val resetAtMillis: Long) : IOException("GitHub rate limit reached")

/**
 * Small HTTP GET client with an on-disk cache. Each response is stored with its ETag
 * and revalidated with If-None-Match: an unchanged resource costs a 304 with no
 * body, which GitHub doesn't count against its 60-requests-an-hour limit.
 */
class HttpCache(private val dir: File, private val userAgent: String) {

    /** The last response stored for [url], without going online. */
    fun cached(url: String): String? = bodyFile(url).takeIf { it.isFile }?.let {
        runCatching { it.readText() }.getOrNull()
    }

    /** Fetches [url], or returns null on 404. Throws [IOException] on other failures. */
    suspend fun get(url: String, accept: String = "application/vnd.github+json"): String? =
        withContext(Dispatchers.IO) {
            val body = bodyFile(url)
            val tag = etagFile(url)
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                useCaches = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", userAgent)
                if (body.isFile && tag.isFile) {
                    runCatching { tag.readText() }.getOrNull()?.let { setRequestProperty("If-None-Match", it) }
                }
            }
            try {
                when (val code = conn.responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        dir.mkdirs()
                        writeAtomically(body, text)
                        val etag = conn.getHeaderField("ETag")
                        if (etag != null) writeAtomically(tag, etag) else tag.delete()
                        text
                    }
                    HttpURLConnection.HTTP_NOT_MODIFIED -> body.readText()
                    HttpURLConnection.HTTP_NOT_FOUND -> {
                        body.delete(); tag.delete()
                        null
                    }
                    HttpURLConnection.HTTP_FORBIDDEN, 429 -> {
                        val remaining = conn.getHeaderField("X-RateLimit-Remaining")
                        if (remaining == "0" || code == 429) {
                            val reset = conn.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
                            throw RateLimitedException(reset?.times(1000) ?: (System.currentTimeMillis() + 3_600_000))
                        }
                        throw IOException("HTTP $code")
                    }
                    else -> throw IOException("HTTP $code")
                }
            } finally {
                conn.disconnect()
            }
        }

    private fun key(url: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
        return buildString(digest.size * 2) { digest.forEach { append("%02x".format(it)) } }
    }

    private fun bodyFile(url: String) = File(dir, key(url) + ".json")
    private fun etagFile(url: String) = File(dir, key(url) + ".etag")

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}
