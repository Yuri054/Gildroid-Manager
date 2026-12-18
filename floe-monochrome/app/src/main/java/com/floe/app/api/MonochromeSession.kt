package com.floe.app.api

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/**
 * Monochrome's playback session, the same one its web player keeps in `playback-session`:
 * a Cloudflare Turnstile token is exchanged at `conductor.monochrome.st/session` for a
 * session token. The session goes in the `s` parameter of `/v2/play/{track}` and of the
 * audio URLs it returns.
 *
 * Turnstile is rendered in a transparent activity, as the web player renders it in its
 * hidden box: it shows a check when Cloudflare asks for one and otherwise passes with
 * nothing on screen.
 */
class MonochromeSession(context: Context) : MonochromeSessions {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("monochrome-session", Context.MODE_PRIVATE)
    private val gate = Mutex()

    @Volatile private var cached: String? = prefs.getString("session", null)
    /** Expiry as an epoch second, as Monochrome's session replies give it. */
    @Volatile private var expiresAt: Long = prefs.getLong("expires", 0L)
    @Volatile private var lastFailureAt: Long = 0L

    /** The stored session if it still has the refresh margin left, else null. */
    fun current(): String? {
        val s = cached ?: return null
        return if (s.isNotBlank() && expiresAt - REFRESH_MARGIN_SEC > nowSec()) s else null
    }

    /**
     * A valid session, renewing it when needed. Null when a new one couldn't be had (the
     * Turnstile check failed or the session exchange didn't answer). Failures are held back
     * for a little while so playing a queue doesn't open the check for every song.
     */
    override suspend fun get(force: Boolean): String? {
        if (!force) current()?.let { return it }
        return gate.withLock {
            if (!force) current()?.let { return@withLock it }
            val now = System.currentTimeMillis()
            if (!force && now - lastFailureAt in 0 until FAILURE_COOLDOWN_MS) return@withLock null
            val token = MonochromeChallenge.token(appContext) ?: run {
                lastFailureAt = now
                return@withLock null
            }
            val fresh = exchange(token)
            if (fresh == null) {
                lastFailureAt = now
                return@withLock null
            }
            cached = fresh.first
            expiresAt = fresh.second
            prefs.edit().putString("session", fresh.first).putLong("expires", fresh.second).apply()
            lastFailureAt = 0L
            fresh.first
        }
    }

    /** Forgets the stored session (after a 401 from the play endpoint). */
    override fun invalidate() {
        cached = null
        expiresAt = 0L
        prefs.edit().remove("session").remove("expires").apply()
    }

    private fun nowSec(): Long = System.currentTimeMillis() / 1000L

    private suspend fun exchange(token: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val conn = URL("${Monochrome.CONDUCTOR}/session").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", Monochrome.BROWSER_UA)
        conn.setRequestProperty("Origin", Monochrome.WEB_ORIGIN)
        conn.setRequestProperty("Referer", "${Monochrome.WEB_ORIGIN}/")
        try {
            val body = JSONObject().put("token", token).toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            val session = o.optString("session")
            if (session.isBlank()) return@withContext null
            val expires = when (val e = o.opt("expires")) {
                is Number -> e.toLong()
                is String -> e.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
            session to (if (expires > 0) expires else nowSec() + FALLBACK_TTL_SEC)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val REFRESH_MARGIN_SEC = 30 * 60L
        private const val FALLBACK_TTL_SEC = 40 * 60L
        private const val FAILURE_COOLDOWN_MS = 30_000L
    }
}

/**
 * Runs the Cloudflare Turnstile check and hands the token back to [MonochromeSession].
 * The check is an activity with a transparent background: Cloudflare's widget only draws
 * itself when it needs a tap, so an automatic pass shows nothing.
 */
object MonochromeChallenge {
    private const val TIMEOUT_MS = 120_000L
    private val pending = AtomicReference<CompletableDeferred<String?>?>(null)

    /** The token, or null if the check was dismissed, timed out or couldn't start. */
    suspend fun token(context: Context): String? {
        val waiter = CompletableDeferred<String?>()
        if (!pending.compareAndSet(null, waiter)) return null
        val intent = Intent(context, MonochromeCheckActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
        } catch (e: Exception) {
            pending.compareAndSet(waiter, null)
            return null
        }
        return try {
            withTimeoutOrNull(TIMEOUT_MS) { waiter.await() }
        } finally {
            pending.compareAndSet(waiter, null)
        }
    }

    /** Called from the WebView's JavaScript bridge when it has a token (or has failed). */
    fun deliver(token: String?) {
        pending.getAndSet(null)?.complete(token)
    }

    internal fun html(): String = """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
          html,body{margin:0;height:100%;background:transparent;overflow:hidden}
          #c{position:fixed;left:50%;top:50%;transform:translate(-50%,-50%)}
        </style>
        <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit" async defer></script>
        </head><body><div id="c"></div>
        <script>
        (function() {
          function start() {
            if (!window.turnstile) { setTimeout(start, 200); return; }
            try {
              turnstile.render('#c', {
                sitekey: '${Monochrome.TURNSTILE_SITE_KEY}',
                appearance: 'interaction-only',
                callback: function(t){ Android.onToken(t); },
                'error-callback': function(e){ Android.onError('Turnstile error: ' + e); },
                'timeout-callback': function(){ Android.onError('Turnstile timed out'); }
              });
            } catch (e) { Android.onError('Exception: ' + e.message); }
          }
          start();
        })();
        </script></body></html>
    """.trimIndent()
}
