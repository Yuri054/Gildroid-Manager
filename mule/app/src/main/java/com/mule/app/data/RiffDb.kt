package com.mule.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.mule.app.audio.NoteTracker
import java.time.LocalDate

/** The riffs and the practice log, in SQLite. */
class RiffDb(context: Context) : SQLiteOpenHelper(context, "mule.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE riffs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                file TEXT NOT NULL,
                duration INTEGER NOT NULL DEFAULT 0,
                created INTEGER NOT NULL,
                song_key TEXT NOT NULL DEFAULT '',
                bpm INTEGER,
                tuning TEXT NOT NULL DEFAULT '',
                tags TEXT NOT NULL DEFAULT '',
                starred INTEGER NOT NULL DEFAULT 0,
                notes TEXT NOT NULL DEFAULT '',
                memo TEXT NOT NULL DEFAULT ''
            )""",
        )
        // Seconds of practice (recording, playing riffs back, the metronome, tuning) per day.
        db.execSQL("CREATE TABLE practice (day INTEGER PRIMARY KEY, seconds INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun all(): List<Riff> = readableDatabase.query("riffs", null, null, null, null, null, null).use { c ->
        buildList { while (c.moveToNext()) add(c.riff()) }
    }

    fun insert(riff: Riff): Long = writableDatabase.insert("riffs", null, values(riff))

    fun update(riff: Riff) {
        writableDatabase.update("riffs", values(riff), "id = ?", arrayOf(riff.id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("riffs", "id = ?", arrayOf(id.toString()))
    }

    fun addPractice(day: LocalDate, seconds: Long) {
        // Two statements rather than an upsert, which Android 8's SQLite doesn't have.
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO practice (day, seconds) VALUES (?, 0)", arrayOf(day.toEpochDay()))
        db.execSQL("UPDATE practice SET seconds = seconds + ? WHERE day = ?", arrayOf(seconds, day.toEpochDay()))
    }

    /** Seconds practised on each day that has any. */
    fun practice(): Map<LocalDate, Long> = readableDatabase.rawQuery("SELECT day, seconds FROM practice", null).use { c ->
        buildMap { while (c.moveToNext()) put(LocalDate.ofEpochDay(c.getLong(0)), c.getLong(1)) }
    }

    /** Replaces every riff and the practice log (for a restore), in one transaction. */
    fun replaceAll(riffs: List<Riff>, practice: Map<LocalDate, Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("riffs", null, null)
            db.delete("practice", null, null)
            riffs.forEach { db.insert("riffs", null, values(it).apply { put("id", it.id) }) }
            practice.forEach { (day, s) ->
                db.insert("practice", null, ContentValues().apply { put("day", day.toEpochDay()); put("seconds", s) })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun values(r: Riff) = ContentValues().apply {
        put("title", r.title)
        put("file", r.file)
        put("duration", r.durationMs)
        put("created", r.created)
        put("song_key", r.key)
        if (r.bpm != null) put("bpm", r.bpm) else putNull("bpm")
        put("tuning", r.tuning)
        put("tags", r.tags.joinToString(","))
        put("starred", if (r.starred) 1 else 0)
        put("notes", NoteTracker.encode(r.notes))
        put("memo", r.memo)
    }

    private fun Cursor.riff(): Riff {
        fun s(name: String) = getString(getColumnIndexOrThrow(name)).orEmpty()
        fun l(name: String) = getLong(getColumnIndexOrThrow(name))
        val bpmAt = getColumnIndexOrThrow("bpm")
        return Riff(
            id = l("id"),
            title = s("title"),
            file = s("file"),
            durationMs = l("duration"),
            created = l("created"),
            key = s("song_key"),
            bpm = if (isNull(bpmAt)) null else getInt(bpmAt),
            tuning = s("tuning"),
            tags = parseTags(s("tags")),
            starred = l("starred") != 0L,
            notes = NoteTracker.decode(s("notes")),
            memo = s("memo"),
        )
    }
}
