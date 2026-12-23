package com.floe.app.data

import com.floe.app.FloeApp
import com.floe.app.api.LyricLine
import com.floe.app.api.Lyrics
import com.floe.app.api.LyricsSources
import com.floe.app.api.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Finds a song's lyrics: the server's first, then LRCLIB if that's allowed. Answers are kept in
 * memory and on the phone, so a song looked up once (with lyrics or without) is known at once
 * after; a song found to have none is asked about again after a week, in case they've been added,
 * or after a few minutes if LRCLIB or the server couldn't be reached.
 */
class LyricsRepo(private val app: FloeApp) {
    private val found = object : LinkedHashMap<String, Lyrics?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lyrics?>?) = size > 200
    }
    /** Lookups under way, so the player and the look-ahead for the next song share one. */
    private val running = HashMap<String, Deferred<Lyrics?>>()
    private val dir by lazy { File(app.cacheDir, "lyrics").apply { mkdirs() } }

    private fun key(song: Song, online: Boolean) = "${song.id}|$online"

    /** What's already known about [song]'s lyrics, without looking: null when nothing is yet. */
    fun known(song: Song): Known? {
        // An audiobook's chapter has no lyrics to look for.
        if (com.floe.app.api.Audiobooks.isSpoken(song.id)) return Known(null)
        val key = key(song, app.settings.lyricsOnline.value)
        synchronized(found) { if (found.containsKey(key)) return Known(found[key]) }
        return null
    }

    class Known(val lyrics: Lyrics?)

    /** Null when no source has them. */
    suspend fun of(song: Song): Lyrics? {
        if (com.floe.app.api.Audiobooks.isSpoken(song.id)) return null
        val online = app.settings.lyricsOnline.value
        val key = key(song, online)
        val ask: Deferred<Lyrics?>
        var mine = false
        synchronized(found) {
            if (found.containsKey(key)) return found[key]
            ask = running[key] ?: CompletableDeferred<Lyrics?>().also { running[key] = it; mine = true }
        }
        if (!mine) return ask.await()
        val done = ask as CompletableDeferred<Lyrics?>
        val missed = java.util.concurrent.atomic.AtomicBoolean(false)
        val lyrics: Lyrics? = try {
            (fromDisk(key) ?: run {
                val l = find(app.api, song, online) { missed.set(true) }
                if (com.floe.app.api.Reach.offline.value) missed.set(true)
                toDisk(key, l, missed.get())
                // Whatever's found becomes searchable by its words.
                if (l != null) runCatching { app.lyricsIndex.put(song, l) }
                Known(l)
            }).lyrics
        } catch (e: Throwable) {
            synchronized(found) { running.remove(key) }
            done.completeExceptionally(e)
            throw e
        }
        synchronized(found) { if (lyrics != null || !missed.get()) found[key] = lyrics; running.remove(key) }
        done.complete(lyrics)
        return lyrics
    }

    /** Looks up [song]'s lyrics ahead of time, so they're there when it starts. */
    fun prefetch(song: Song) {
        if (known(song) != null) return
        app.scope.launch { runCatching { of(song) } }
    }

    fun forget() {
        synchronized(found) { found.clear() }
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun fileOf(key: String) = File(dir, Integer.toHexString(key.hashCode()) + "-" + key.length + ".json")

    private suspend fun fromDisk(key: String): Known? = withContext(Dispatchers.IO) {
        runCatching {
            val f = fileOf(key)
            if (!f.isFile) SharedCache.fill("c/lyrics/${f.name}", f)
            if (!f.isFile) return@runCatching null
            val o = JSONObject(f.readText())
            if (o.optString("key") != key) return@runCatching null
            if (o.optBoolean("none")) {
                // Nothing last time: look again once a week has gone by, sooner if it couldn't be
                // asked properly, and at once if it was looked for in an older, narrower way.
                val keep = if (o.optBoolean("missed")) MISSED_FOR_MS else NONE_FOR_MS
                if (o.optInt("way") < WAY || System.currentTimeMillis() - o.optLong("at") > keep) null else Known(null)
            } else {
                val lines = o.getJSONArray("lines").let { a ->
                    (0 until a.length()).map { i -> a.getJSONObject(i).let { l -> LyricLine(if (l.has("t")) l.getLong("t") else null, l.optString("w")) } }
                }
                Lyrics(lines, o.optString("source"), o.optBoolean("instrumental")).takeUnless { it.blank }?.let(::Known)
            }
        }.getOrNull()
    }

    private suspend fun toDisk(key: String, lyrics: Lyrics?, missed: Boolean) = withContext(Dispatchers.IO) {
        runCatching {
            val o = JSONObject().put("key", key).put("at", System.currentTimeMillis())
            if (lyrics == null) o.put("none", true).put("way", WAY).put("missed", missed) else {
                o.put("source", lyrics.source).put("instrumental", lyrics.instrumental)
                o.put("lines", JSONArray().apply { lyrics.lines.forEach { l -> put(JSONObject().apply { l.startMs?.let { put("t", it) }; put("w", l.text) }) } })
            }
            fileOf(key).writeText(o.toString())
        }
    }

    companion object {
        private const val NONE_FOR_MS = 7L * 24 * 60 * 60 * 1000
        private const val MISSED_FOR_MS = 5L * 60 * 1000
        /** Goes up when lyrics are looked for in a better way, so songs that had none are asked about again. */
        private const val WAY = 2

        /**
         * The server's lyrics if they're timed; else LRCLIB's, which are timed for most songs;
         * else whatever words there are, the server's first. The server and LRCLIB are asked at
         * the same time, so a song with no lyrics anywhere is known in the time of the slowest
         * answer, not of all of them one after another. [onMissed] is told if LRCLIB couldn't be asked.
         */
        suspend fun find(api: com.floe.app.api.Subsonic?, song: Song, online: Boolean, onMissed: () -> Unit = {}): Lyrics? = coroutineScope {
            // Monochrome's songs aren't on the server; go straight to the online lyrics.
            val server = async { if (api != null && !com.floe.app.api.Monochrome.isId(song.id)) runCatching { LyricsSources.fromServer(api, song) }.getOrNull()?.takeUnless { it.blank } else null }
            if (!online) return@coroutineScope server.await()
            val lrclib = async { runCatching { LyricsSources.fromLrclib(song, onMissed) }.getOrNull()?.takeUnless { it.blank } }
            val s = server.await()
            if (s != null && s.synced) { lrclib.cancel(); return@coroutineScope s }
            val l = lrclib.await()
            if (l != null && (l.synced || l.instrumental)) return@coroutineScope l
            s ?: l ?: runCatching { LyricsSources.fromLyricsOvh(song) }.getOrNull()
        }
    }
}
