package com.floe.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.floe.app.FloeApp
import com.floe.app.api.Lyrics
import com.floe.app.api.LyricsSources
import com.floe.app.api.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A song found by its words, with the line they're in. */
data class LyricHit(val song: Song, val line: String)

/** How far collecting lyrics has got: [done] of [total] songs looked at, [found] with lyrics. */
data class LyricsProgress(val running: Boolean, val done: Int, val total: Int, val found: Int)

/**
 * Lyrics kept on the phone so songs can be found by their words: every song whose lyrics Floe
 * fetches goes in, and [collect] goes through the whole library for them. A full-text index
 * (SQLite FTS4) makes looking up a phrase quick even with thousands of songs.
 */
class LyricsIndex(private val app: FloeApp) {
    private val db = object : SQLiteOpenHelper(app, "lyrics-index.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE VIRTUAL TABLE words USING fts4(id, song, body, notindexed=id, notindexed=song, tokenize=unicode61)")
            db.execSQL("CREATE TABLE seen(id TEXT PRIMARY KEY)")
        }
        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit
    }

    private val _progress = MutableStateFlow(LyricsProgress(false, 0, 0, 0))
    val progress: StateFlow<LyricsProgress> = _progress.asStateFlow()
    private val _count = MutableStateFlow(-1)
    /** How many songs' lyrics can be searched (-1 until counted). */
    val count: StateFlow<Int> = _count.asStateFlow()
    private var job: Job? = null

    init { app.scope.launch(Dispatchers.IO) { recount() } }

    private fun recount() {
        _count.value = runCatching { db.readableDatabase.rawQuery("SELECT count(*) FROM words", null).use { it.moveToFirst(); it.getInt(0) } }.getOrDefault(0)
    }

    /** Files [song]'s [lyrics] (or that it has none, so it isn't looked for again). */
    suspend fun put(song: Song, lyrics: Lyrics?) = withContext(Dispatchers.IO) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            w.delete("words", "id = ?", arrayOf(song.id))
            val body = lyrics?.takeUnless { it.instrumental }?.lines?.map { it.text.trim() }?.filter { it.isNotEmpty() }?.joinToString("\n").orEmpty()
            if (body.isNotEmpty()) {
                w.insert("words", null, ContentValues().apply { put("id", song.id); put("song", song.toJson().toString()); put("body", body) })
            }
            w.insertWithOnConflict("seen", null, ContentValues().apply { put("id", song.id) }, SQLiteDatabase.CONFLICT_IGNORE)
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        recount()
    }

    private fun seen(): Set<String> =
        db.readableDatabase.rawQuery("SELECT id FROM seen", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }

    /**
     * Songs whose lyrics have [query] in them: the exact phrase first, then songs with all of
     * its words (the last one as a beginning, so a half-typed word still finds them).
     */
    suspend fun search(query: String, limit: Int = 30): List<LyricHit> = withContext(Dispatchers.IO) {
        val words = Regex("""[\p{L}\p{N}]+""").findAll(query.lowercase()).map { it.value }.toList()
        if (words.isEmpty() || words.joinToString("").length < 3) return@withContext emptyList()
        val phrase = "\"" + words.joinToString(" ") + "\""
        val all = words.dropLast(1).joinToString(" ") + " " + words.last() + "*"
        val hits = LinkedHashMap<String, LyricHit>()
        for (match in listOf(phrase, all.trim())) {
            if (hits.size >= limit) break
            runCatching {
                db.readableDatabase.rawQuery("SELECT id, song, body FROM words WHERE body MATCH ? LIMIT ?", arrayOf(match, "$limit")).use { c ->
                    while (c.moveToNext() && hits.size < limit) {
                        val id = c.getString(0)
                        if (id in hits) continue
                        val song = runCatching { Song.from(JSONObject(c.getString(1))) }.getOrNull() ?: continue
                        hits[id] = LyricHit(song, bestLine(c.getString(2), words))
                    }
                }
            }
        }
        hits.values.toList()
    }

    /** The line with the most of [words] in it, for showing under the song. */
    private fun bestLine(body: String, words: List<String>): String =
        body.lines().maxByOrNull { line ->
            val l = Regex("""[^\p{L}\p{N}]+""").replace(line.lowercase(), " ")
            (if (l.contains(words.joinToString(" "))) 100 else 0) + words.count { l.contains(it) }
        }.orEmpty()

    /**
     * Goes through every song on the server for its lyrics, skipping ones already looked at:
     * the server's first, then LRCLIB if finding lyrics online is on. Runs until done or [stop].
     */
    fun collect() {
        if (job?.isActive == true) return
        job = app.scope.launch(Dispatchers.IO) {
            val api = app.api ?: return@launch
            try {
                val seen = seen().toMutableSet()
                _progress.value = LyricsProgress(true, 0, 0, _count.value.coerceAtLeast(0))
                // Every song, a page at a time; an empty search lists them all.
                val songs = buildList {
                    var offset = 0
                    while (true) {
                        val page = api.searchSongs("", 500, offset)
                        addAll(page)
                        if (page.size < 500) break
                        offset += page.size
                    }
                }.distinctBy { it.id }
                val todo = songs.filter { it.id !in seen }
                var done = songs.size - todo.size
                _progress.value = LyricsProgress(true, done, songs.size, _count.value)
                val online = app.settings.lyricsOnline.value
                for (batch in todo.chunked(4)) {
                    coroutineScope {
                        batch.map { song ->
                            async {
                                val lyrics = runCatching { LyricsSources.fromServer(api, song) }.getOrNull()
                                    ?: if (online) runCatching { LyricsSources.fromLrclib(song) }.getOrNull() else null
                                put(song, lyrics)
                            }
                        }.awaitAll()
                    }
                    done += batch.size
                    _progress.value = LyricsProgress(true, done, songs.size, _count.value)
                    // Gentle on LRCLIB, which is someone else's free service.
                    if (online) delay(250)
                }
                _progress.value = LyricsProgress(false, done, songs.size, _count.value)
            } catch (e: CancellationException) {
                _progress.value = _progress.value.copy(running = false)
                throw e
            } catch (e: Exception) {
                _progress.value = _progress.value.copy(running = false)
                app.say(e.message ?: "Couldn't collect lyrics.")
            }
        }
    }

    fun stop() { job?.cancel() }

    /** Forgets every song's lyrics, and which songs were looked at. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        stop()
        db.writableDatabase.apply { delete("words", null, null); delete("seen", null, null) }
        _progress.value = LyricsProgress(false, 0, 0, 0)
        recount()
    }
}
