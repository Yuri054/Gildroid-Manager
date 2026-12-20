package com.floe.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Every time a song was on, kept on the phone for the Stats page and Floe Rewind. Only
 * Floe writes it, only you see it; Clear listening history in Settings empties it, and
 * Settings can back it up to a file ([PlayBackup]) and restore it. Signing
 * out leaves it, so signing in again (to fix the address, say) doesn't lose your history.
 */
class PlayLog(context: Context) : SQLiteOpenHelper(context, "plays.db", null, 2) {
    private val dir = context.filesDir

    private fun stamp(name: String): Long = runCatching { java.io.File(dir, name).readText().trim().toLong() }.getOrDefault(0L)
    private fun setStamp(name: String, ms: Long) { runCatching { java.io.File(dir, name).writeText(ms.toString()) } }

    /** When the history was last cleared (here, or in the other Floe app: see [SharedPlays]); 0 if never. Kept in a file, so the sharing process reads it fresh. */
    val clearedAt: Long get() = stamp("plays-cleared-at")
    /** When a backup last brought listens in; 0 if never. */
    val restoredAt: Long get() = stamp("plays-restored-at")

    private val _changes = MutableStateFlow(0)
    /** Goes up whenever something is written, so screens can look again. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE plays (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                song_id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, artist_id TEXT,
                album TEXT NOT NULL, album_id TEXT, cover_art TEXT, genre TEXT,
                duration_s INTEGER NOT NULL, started_at INTEGER NOT NULL,
                listened_ms INTEGER NOT NULL, counted INTEGER NOT NULL, context TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX plays_started ON plays(started_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 2: who chose each song ([Play.context]).
        if (oldVersion < 2) db.execSQL("ALTER TABLE plays ADD COLUMN context TEXT")
    }

    private fun values(p: Play) = ContentValues().apply {
        put("song_id", p.songId); put("title", p.title); put("artist", p.artist); put("artist_id", p.artistId)
        put("album", p.album); put("album_id", p.albumId); put("cover_art", p.coverArt); put("genre", p.tagGenre)
        put("duration_s", p.durationSec); put("started_at", p.startedAt)
        put("listened_ms", p.listenedMs); put("counted", if (p.counted) 1 else 0); put("context", p.context)
    }

    /** Writes [play]: as a new row, or over row [row] (a listen still going on); returns its row. */
    /** Whether the last change only brought a listen still going on up to date (every half minute while playing). */
    @Volatile var lastWasUpdate = false
        private set

    @Synchronized
    fun save(play: Play, row: Long? = null): Long {
        val db = writableDatabase
        val updated = row != null && db.update("plays", values(play), "id = ?", arrayOf(row.toString())) > 0
        val id = if (updated) row!! else db.insert("plays", null, values(play))
        lastWasUpdate = updated
        _changes.value++
        return id
    }

    @Synchronized
    fun all(): List<Play> {
        val out = ArrayList<Play>()
        readableDatabase.rawQuery(
            "SELECT song_id, title, artist, artist_id, album, album_id, cover_art, genre, duration_s, started_at, listened_ms, counted, context FROM plays ORDER BY started_at",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += Play(
                    c.getString(0), c.getString(1), c.getString(2), c.getStringOrNull(3),
                    c.getString(4), c.getStringOrNull(5), c.getStringOrNull(6), c.getStringOrNull(7),
                    c.getInt(8), c.getLong(9), c.getLong(10), c.getInt(11) == 1,
                    context = c.getStringOrNull(12),
                )
            }
        }
        return out
    }

    /** The songs on since [ms] (wall clock), for radio to leave out. */
    @Synchronized
    fun songsSince(ms: Long): Set<String> {
        val out = HashSet<String>()
        readableDatabase.rawQuery("SELECT DISTINCT song_id FROM plays WHERE started_at >= ?", arrayOf(ms.toString())).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** The listens started at or after [ms], oldest first, for the other Floe app ([SharedPlays]). */
    @Synchronized
    fun since(ms: Long): List<Play> {
        val out = ArrayList<Play>()
        readableDatabase.rawQuery(
            "SELECT song_id, title, artist, artist_id, album, album_id, cover_art, genre, duration_s, started_at, listened_ms, counted, context FROM plays WHERE started_at >= ? ORDER BY started_at",
            arrayOf(ms.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out += Play(
                    c.getString(0), c.getString(1), c.getString(2), c.getStringOrNull(3),
                    c.getString(4), c.getStringOrNull(5), c.getStringOrNull(6), c.getStringOrNull(7),
                    c.getInt(8), c.getLong(9), c.getLong(10), c.getInt(11) == 1,
                    context = c.getStringOrNull(12),
                )
            }
        }
        return out
    }

    /**
     * Brings in [plays] from the other Floe app: each one not here yet (the same song started at
     * the same moment) is added, and one here that was heard for longer there is brought up to
     * date. Returns how many changed.
     */
    @Synchronized
    fun merge(plays: List<Play>): Int {
        if (plays.isEmpty()) return 0
        val db = writableDatabase
        var changed = 0
        db.beginTransaction()
        try {
            for (p in plays) {
                db.rawQuery("SELECT id, listened_ms, counted FROM plays WHERE started_at = ? AND song_id = ?", arrayOf(p.startedAt.toString(), p.songId)).use { c ->
                    if (!c.moveToFirst()) {
                        db.insert("plays", null, values(p)); changed++
                    } else if (p.listenedMs > c.getLong(1) || (p.counted && c.getInt(2) == 0)) {
                        db.update("plays", ContentValues().apply {
                            put("listened_ms", maxOf(p.listenedMs, c.getLong(1)))
                            put("counted", if (p.counted || c.getInt(2) == 1) 1 else 0)
                        }, "id = ?", arrayOf(c.getLong(0).toString()))
                        changed++
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed > 0) { lastWasUpdate = false; _changes.value++ }
        return changed
    }

    /** Forgets the listens started before [ms], as the other Floe app's Clear listening history did then. */
    @Synchronized
    fun clearBefore(ms: Long) {
        writableDatabase.delete("plays", "started_at < ?", arrayOf(ms.toString()))
        setStamp("plays-cleared-at", ms)
        lastWasUpdate = false
        _changes.value++
    }

    /** Adds the listens in a backup that aren't here yet; returns how many. */
    @Synchronized
    fun restore(backup: List<Play>): Int {
        val add = PlayBackup.newOnes(all(), backup)
        if (add.isEmpty()) return 0
        val db = writableDatabase
        db.beginTransaction()
        try {
            add.forEach { db.insert("plays", null, values(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        setStamp("plays-restored-at", System.currentTimeMillis())
        lastWasUpdate = false
        _changes.value++
        return add.size
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("plays", null, null)
        setStamp("plays-cleared-at", System.currentTimeMillis())
        lastWasUpdate = false
        _changes.value++
    }

    private fun android.database.Cursor.getStringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)
}
