package com.floe.app.api

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Where a Monochrome playback session comes from: the website's check, or the user's session server. */
interface MonochromeSessions {
    /** A valid session, renewed when needed ([force]: always a new one); null when none can be had. */
    suspend fun get(force: Boolean = false): String?

    /** Forgets the session (after Monochrome answers 401). */
    fun invalidate()
}

/**
 * A session from the user's own session server, for Monochrome's official API.
 *
 * Monochrome's API keys may not be kept in apps: its usage policy asks that the key stays on
 * your own server, which exchanges it at `POST https://conductor.monochrome.st/session` and
 * hands out only the session. Floe asks that server: `POST <address>` (with
 * `Authorization: Bearer <password>` when one is set), and takes back the same
 * `{"session": "...", "expires": <unix seconds>}` that Monochrome's `/session` gives (see
 * floe-monochrome/session-server). A session lasts up to 12 hours; a new one is asked for half
 * an hour before it runs out, or when Monochrome answers 401.
 */
class MonochromeKeySession(context: Context, private val server: () -> Pair<String, String>?) : MonochromeSessions {
    private val prefs = context.applicationContext.getSharedPreferences("monochrome-session", Context.MODE_PRIVATE)
    private val gate = Mutex()

    @Volatile private var cached: String? = prefs.getString("api_session", null)
    @Volatile private var expiresAt: Long = prefs.getLong("api_expires", 0L)
    @Volatile private var lastFailureAt = 0L

    /** Why the last request failed, for Settings to show. */
    @Volatile var problem: String? = null
        private set

    private fun current(): String? {
        val s = cached ?: return null
        return if (s.isNotBlank() && expiresAt - REFRESH_MARGIN_SEC > System.currentTimeMillis() / 1000) s else null
    }

    override suspend fun get(force: Boolean): String? {
        if (!force) current()?.let { return it }
        return gate.withLock {
            if (!force) current()?.let { return@withLock it }
            val now = System.currentTimeMillis()
            if (!force && now - lastFailureAt in 0 until FAILURE_COOLDOWN_MS) return@withLock null
            val (url, token) = server() ?: run {
                problem = "No session server is set"
                return@withLock null
            }
            val fresh = ask(url, token)
            if (fresh == null) {
                lastFailureAt = now
                return@withLock null
            }
            cached = fresh.first
            expiresAt = fresh.second
            prefs.edit().putString("api_session", fresh.first).putLong("api_expires", fresh.second).apply()
            lastFailureAt = 0L
            problem = null
            fresh.first
        }
    }

    override fun invalidate() {
        cached = null
        expiresAt = 0L
        prefs.edit().remove("api_session").remove("api_expires").apply()
    }

    /** Asks the session server for a session now, for Settings' "Test"; null when it worked, else what went wrong. */
    suspend fun test(): String? {
        invalidate()
        return if (get(force = true) != null) null else problem ?: "No session came back"
    }

    private suspend fun ask(address: String, token: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val conn = runCatching { URL(address).openConnection() as HttpURLConnection }.getOrElse {
            problem = "That address isn't a web address"
            return@withContext null
        }
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        try {
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val said = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                    ?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }?.ifBlank { null }
                problem = when (code) {
                    401 -> "The session server didn't accept the password"
                    403 -> "Monochrome didn't accept the API key (${said ?: "it may be wrong, expired or revoked"})"
                    429 -> "Monochrome asked to wait before making another session"
                    else -> "The session server answered $code${said?.let { ": $it" }.orEmpty()}"
                }
                return@withContext null
            }
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val session = o.optString("session")
            if (session.isBlank()) {
                problem = "The session server's answer had no session in it"
                return@withContext null
            }
            val expires = when (val e = o.opt("expires")) {
                is Number -> e.toLong()
                is String -> e.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
            session to (if (expires > 0) expires else System.currentTimeMillis() / 1000 + FALLBACK_TTL_SEC)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = "Couldn't reach the session server (${e.message ?: e.javaClass.simpleName})"
            null
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val REFRESH_MARGIN_SEC = 30 * 60L
        private const val FALLBACK_TTL_SEC = 60 * 60L
        private const val FAILURE_COOLDOWN_MS = 30_000L
    }
}
