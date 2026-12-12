package com.scribidib.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/**
 * The journal, in SQLite. Entries are keyed by day (epoch day). A full-text index
 * (FTS4) over the text, prompt and tags makes search instant however long the
 * journal gets. Notes sit beside the entries, in their own table.
 */
class JournalDb(context: Context) : SQLiteOpenHelper(context, "journal.db", null, 4) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE entries (
                day INTEGER PRIMARY KEY,
                prompt TEXT,
                body TEXT NOT NULL,
                mood INTEGER,
                tags TEXT NOT NULL DEFAULT '',
                words INTEGER NOT NULL DEFAULT 0,
                created INTEGER NOT NULL,
                updated INTEGER NOT NULL,
                photos TEXT NOT NULL DEFAULT '',
                word TEXT
            )""",
        )
        createNotes(db)
        // unicode61 folds accents and non-English case; fall back if a device lacks it.
        try {
            db.execSQL("CREATE VIRTUAL TABLE entries_fts USING fts4(body, prompt, tags, tokenize=unicode61)")
        } catch (_: SQLiteException) {
            db.execSQL("CREATE VIRTUAL TABLE entries_fts USING fts4(body, prompt, tags)")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE entries ADD COLUMN photos TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE entries ADD COLUMN word TEXT")
        }
        if (oldVersion < 3) createNotes(db)
        // Handwriting on notes. A notes table made by createNotes at version 4 already has it.
        if (oldVersion in 3..3) db.execSQL("ALTER TABLE notes ADD COLUMN ink TEXT NOT NULL DEFAULT ''")
    }

    private fun createNotes(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS notes (
                id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0,
                created INTEGER NOT NULL,
                updated INTEGER NOT NULL,
                ink TEXT NOT NULL DEFAULT ''
            )""",
        )
    }

    fun notes(): List<Note> =
        readableDatabase.rawQuery("SELECT id, title, body, pinned, created, updated, ink FROM notes", null).use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    add(Note(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3) != 0, c.getLong(4), c.getLong(5), c.getString(6).orEmpty()))
                }
            }.sortedWith(Note.order)
        }

    /** Saves [note], or deletes it if it's empty. */
    fun putNote(note: Note) {
        if (note.isEmpty) {
            deleteNote(note.id)
            return
        }
        writableDatabase.insertWithOnConflict(
            "notes", null,
            ContentValues().apply {
                put("id", note.id)
                put("title", note.title)
                put("body", note.body)
                put("pinned", if (note.pinned) 1 else 0)
                put("created", note.createdAt)
                put("updated", note.updatedAt)
                put("ink", note.ink)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteNote(id: Long) {
        writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
    }

    fun get(day: LocalDate): Entry? =
        readableDatabase.rawQuery(
            "SELECT day, prompt, body, mood, tags, created, updated, photos, word FROM entries WHERE day = ?",
            arrayOf(day.toEpochDay().toString()),
        ).use { c -> if (c.moveToFirst()) c.toEntry() else null }

    fun all(): List<Entry> =
        readableDatabase.rawQuery(
            "SELECT day, prompt, body, mood, tags, created, updated, photos, word FROM entries ORDER BY day",
            null,
        ).use { c -> buildList { while (c.moveToNext()) add(c.toEntry()) } }

    /** Newest first. The preview is the start of the text, so long entries stay cheap. */
    fun summaries(): List<EntrySummary> =
        readableDatabase.rawQuery(
            "SELECT day, prompt, substr(body, 1, $PREVIEW_CHARS), mood, tags, words, photos FROM entries ORDER BY day DESC",
            null,
        ).use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    add(
                        EntrySummary(
                            day = LocalDate.ofEpochDay(c.getLong(0)),
                            prompt = c.getStringOrNull(1),
                            preview = c.getString(2).orEmpty(),
                            mood = Mood.of(c.getIntOrNull(3)),
                            tags = splitTags(c.getString(4)),
                            words = c.getInt(5),
                            photos = splitTags(c.getString(6)),
                        ),
                    )
                }
            }
        }

    /** Saves [entry], or deletes the day's entry if it is empty. */
    fun put(entry: Entry) {
        val db = writableDatabase
        val day = entry.day.toEpochDay()
        db.beginTransaction()
        try {
            db.delete("entries_fts", "docid = ?", arrayOf(day.toString()))
            if (entry.isEmpty) {
                db.delete("entries", "day = ?", arrayOf(day.toString()))
            } else {
                val tags = entry.tags.joinToString(TAG_SEPARATOR)
                db.insertWithOnConflict(
                    "entries", null,
                    ContentValues().apply {
                        put("day", day)
                        put("prompt", entry.prompt)
                        put("body", entry.body)
                        put("mood", entry.mood?.value)
                        put("tags", tags)
                        put("words", entry.words)
                        put("created", entry.createdAt)
                        put("updated", entry.updatedAt)
                        put("photos", entry.photos.joinToString(TAG_SEPARATOR))
                        put("word", entry.word?.encode())
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
                db.insert(
                    "entries_fts", null,
                    ContentValues().apply {
                        put("docid", day)
                        put("body", entry.body)
                        put("prompt", entry.prompt.orEmpty())
                        put("tags", entry.tags.joinToString(" "))
                    },
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Every photo file name any entry refers to. */
    fun allPhotos(): Set<String> =
        readableDatabase.rawQuery("SELECT photos FROM entries WHERE photos != ''", null)
            .use { c -> buildSet { while (c.moveToNext()) addAll(splitTags(c.getString(0))) } }

    /** Days whose text, prompt or tags contain every word of [query] (as word prefixes). */
    fun search(query: String): Set<LocalDate> {
        val match = ftsQuery(query) ?: return emptySet()
        return readableDatabase.rawQuery(
            "SELECT docid FROM entries_fts WHERE entries_fts MATCH ?",
            arrayOf(match),
        ).use { c -> buildSet { while (c.moveToNext()) add(LocalDate.ofEpochDay(c.getLong(0))) } }
    }

    private fun Cursor.toEntry() = Entry(
        day = LocalDate.ofEpochDay(getLong(0)),
        prompt = getStringOrNull(1),
        body = getString(2).orEmpty(),
        mood = Mood.of(getIntOrNull(3)),
        tags = splitTags(getString(4)),
        createdAt = getLong(5),
        updatedAt = getLong(6),
        photos = splitTags(getString(7)),
        word = WordToUse.decode(getStringOrNull(8)),
    )

    private fun Cursor.getStringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)
    private fun Cursor.getIntOrNull(i: Int): Int? = if (isNull(i)) null else getInt(i)

    companion object {
        private const val PREVIEW_CHARS = 280
        private const val TAG_SEPARATOR = "\u001F"

        private fun splitTags(value: String?): List<String> =
            value?.split(TAG_SEPARATOR)?.filter { it.isNotEmpty() }.orEmpty()

        /** Turns typed words into an FTS query: every word must match as a prefix. */
        fun ftsQuery(query: String): String? {
            // Split the way the index does (an apostrophe separates too), and lower-case
            // so words like "or" and "not" aren't read as operators.
            val words = query.lowercase().split(Regex("""[^\p{L}\p{N}]+"""))
                .filter { it.isNotEmpty() }
            if (words.isEmpty()) return null
            return words.joinToString(" ") { "$it*" }
        }
    }
}
