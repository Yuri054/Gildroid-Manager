package com.lingwah.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Cards and the log of every answer, in SQLite. */
class LingwahDb(context: Context) : SQLiteOpenHelper(context, "lingwah.db", null, 2) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE cards (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                course TEXT NOT NULL,
                note TEXT NOT NULL,
                reverse INTEGER NOT NULL,
                state INTEGER NOT NULL DEFAULT 0,
                due INTEGER NOT NULL DEFAULT 0,
                interval INTEGER NOT NULL DEFAULT 0,
                ease INTEGER NOT NULL DEFAULT ${Scheduler.START_EASE},
                step INTEGER NOT NULL DEFAULT 0,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                suspended INTEGER NOT NULL DEFAULT 0,
                UNIQUE (course, note, reverse)
            )""",
        )
        db.execSQL(
            """CREATE TABLE revlog (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                card INTEGER NOT NULL,
                course TEXT NOT NULL,
                note TEXT NOT NULL,
                rating INTEGER NOT NULL,
                state_before INTEGER NOT NULL,
                interval INTEGER NOT NULL,
                took INTEGER NOT NULL
            )""",
        )
        db.execSQL("CREATE INDEX revlog_time ON revlog (time)")
        createXp(db)
    }

    /** XP earned: lessons, reviews and practice. */
    private fun createXp(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE xp (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                course TEXT NOT NULL,
                amount INTEGER NOT NULL
            )""",
        )
        db.execSQL("CREATE INDEX xp_time ON xp (time)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createXp(db)
    }

    fun addXp(course: String, amount: Int, time: Long) {
        writableDatabase.insert(
            "xp", null,
            ContentValues().apply {
                put("time", time)
                put("course", course)
                put("amount", amount)
            },
        )
    }

    /** XP earned since [since], all courses. */
    fun xpSince(since: Long): Int =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(amount), 0) FROM xp WHERE time >= ?", arrayOf(since.toString()))
            .use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun xpTimes(): List<Long> =
        readableDatabase.rawQuery("SELECT time FROM xp ORDER BY time", null)
            .use { c -> buildList(c.count) { while (c.moveToNext()) add(c.getLong(0)) } }

    /** Adds a new card for each note and direction that doesn't have one yet. */
    fun addMissing(course: String, notes: List<String>, reverse: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement("INSERT OR IGNORE INTO cards (course, note, reverse) VALUES (?, ?, ?)")
            for (note in notes) {
                stmt.bindString(1, course)
                stmt.bindString(2, note)
                stmt.bindLong(3, if (reverse) 1 else 0)
                stmt.executeInsert()
                stmt.clearBindings()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun cards(course: String): List<Card> =
        readableDatabase.rawQuery("SELECT $CARD_COLUMNS FROM cards WHERE course = ?", arrayOf(course))
            .use { c -> buildList(c.count) { while (c.moveToNext()) add(c.toCard()) } }

    fun card(id: Long): Card? =
        readableDatabase.rawQuery("SELECT $CARD_COLUMNS FROM cards WHERE id = ?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) c.toCard() else null }

    fun update(card: Card) {
        writableDatabase.update("cards", card.values(), "id = ?", arrayOf(card.id.toString()))
    }

    /** Saves an answer: the card's new state and a log entry. Returns the log entry's id. */
    fun answer(before: Card, after: Card, rating: Rating, time: Long, took: Long): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("cards", after.values(), "id = ?", arrayOf(after.id.toString()))
            val id = db.insert(
                "revlog", null,
                ContentValues().apply {
                    put("time", time)
                    put("card", before.id)
                    put("course", before.course)
                    put("note", before.noteKey)
                    put("rating", rating.ordinal)
                    put("state_before", before.state.ordinal)
                    put("interval", after.interval)
                    put("took", took)
                },
            )
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    /** Puts a card back as it was and forgets the answer, for undo. */
    fun undo(before: Card, logId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("cards", before.values(), "id = ?", arrayOf(before.id.toString()))
            db.delete("revlog", "id = ?", arrayOf(logId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun log(since: Long, course: String? = null): List<LogEntry> {
        val where = if (course == null) "time >= ?" else "time >= ? AND course = ?"
        val args = if (course == null) arrayOf(since.toString()) else arrayOf(since.toString(), course)
        return readableDatabase.rawQuery(
            "SELECT time, course, note, rating, state_before FROM revlog WHERE $where ORDER BY time",
            args,
        ).use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    add(LogEntry(c.getLong(0), c.getString(1), c.getString(2), Rating.entries[c.getInt(3)], CardState.entries[c.getInt(4)]))
                }
            }
        }
    }

    /** Every day anything was studied, as epoch millis of one answer that day; for streaks. */
    fun studyTimes(): List<Long> =
        readableDatabase.rawQuery("SELECT time FROM revlog ORDER BY time", null)
            .use { c -> buildList(c.count) { while (c.moveToNext()) add(c.getLong(0)) } }

    /** Starts a course over: every card new again, its history removed. */
    fun reset(course: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("cards", "course = ?", arrayOf(course))
            db.delete("revlog", "course = ?", arrayOf(course))
            db.delete("xp", "course = ?", arrayOf(course))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun Card.values() = ContentValues().apply {
        put("state", state.ordinal)
        put("due", due)
        put("interval", interval)
        put("ease", ease)
        put("step", step)
        put("reps", reps)
        put("lapses", lapses)
        put("suspended", if (suspended) 1 else 0)
    }

    private fun Cursor.toCard() = Card(
        id = getLong(0),
        course = getString(1),
        noteKey = getString(2),
        reverse = getInt(3) != 0,
        state = CardState.entries[getInt(4)],
        due = getLong(5),
        interval = getInt(6),
        ease = getInt(7),
        step = getInt(8),
        reps = getInt(9),
        lapses = getInt(10),
        suspended = getInt(11) != 0,
    )

    private companion object {
        const val CARD_COLUMNS = "id, course, note, reverse, state, due, interval, ease, step, reps, lapses, suspended"
    }
}

data class LogEntry(val time: Long, val course: String, val noteKey: String, val rating: Rating, val stateBefore: CardState)
