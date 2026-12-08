package com.scribidib.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * The journal's single source of truth. Summaries of every entry are kept in memory
 * for the lists and calendar; full entries are read only when one is opened.
 * Writes run one at a time, in order, off the main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Journal(context: Context) {
    private val db = JournalDb(context)
    val photos = Photos(context)
    private val writer = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + writer)

    private val _summaries = MutableStateFlow<List<EntrySummary>?>(null)
    /** Every entry, newest first; null until loaded. */
    val summaries: StateFlow<List<EntrySummary>?> = _summaries.asStateFlow()

    private val _notes = MutableStateFlow<List<Note>?>(null)
    /** Every note, pinned first, then the most recently edited; null until loaded. */
    val notes: StateFlow<List<Note>?> = _notes.asStateFlow()

    init {
        scope.launch {
            _notes.value = db.notes()
            _summaries.value = db.summaries()
            photos.cleanUp(db.allPhotos())
        }
    }

    suspend fun get(day: LocalDate): Entry? = withContext(writer) { db.get(day) }

    suspend fun all(): List<Entry> = withContext(writer) { db.all() }

    suspend fun search(query: String): Set<LocalDate> = withContext(Dispatchers.IO) { db.search(query) }

    /** Saves in the background; an empty entry deletes the day. Safe to call often. */
    fun save(entry: Entry) {
        scope.launch { write(entry) }
    }

    /** Saves a note in the background; an empty note is deleted. Safe to call often. */
    fun saveNote(note: Note) {
        scope.launch {
            db.putNote(note)
            _notes.update { list ->
                val rest = list.orEmpty().filter { it.id != note.id }
                (if (note.isEmpty) rest else rest + note).sortedWith(Note.order)
            }
        }
    }

    fun deleteNote(id: Long) {
        scope.launch {
            db.deleteNote(id)
            _notes.update { list -> list.orEmpty().filter { it.id != id } }
        }
    }

    /** An id for a new note: now, or just after the newest id if that's later. */
    fun newNoteId(): Long = maxOf(System.currentTimeMillis(), (_notes.value.orEmpty().maxOfOrNull { it.id } ?: 0L) + 1)

    /** How many entries and notes a backup held, or were added from one. */
    data class Counts(val entries: Int, val notes: Int)

    /** Writes the whole journal, notes and photos included, as a backup. */
    suspend fun export(out: java.io.OutputStream): Counts = withContext(writer) {
        val entries = db.all()
        val notes = db.notes()
        Backup.writeZip(entries, out, notes, photos::file)
        Counts(entries.size, notes.size)
    }

    /** Reads a backup made by [export] (or a plain JSON one) and adds its entries and notes. */
    suspend fun import(input: java.io.InputStream): Counts = withContext(writer) {
        val data = Backup.readAll(input, photos::restore)
        val entries = import(data.entries)
        var notes = 0
        val existing = db.notes().associateBy { it.id }
        for (note in data.notes) {
            val have = existing[note.id]
            if (have == null || note.updatedAt > have.updatedAt) {
                db.putNote(note)
                notes++
            }
        }
        _notes.value = db.notes()
        photos.cleanUp(db.allPhotos())
        Counts(entries, notes)
    }

    /** Removes a photo's file, once the entry no longer refers to it. */
    fun deletePhoto(name: String) {
        scope.launch { photos.delete(name) }
    }

    /** Adds entries from a backup. A day already in the journal keeps whichever version was edited last. */
    suspend fun import(entries: List<Entry>): Int = withContext(writer) {
        var added = 0
        for (entry in entries) {
            val existing = db.get(entry.day)
            if (existing == null || entry.updatedAt > existing.updatedAt) {
                db.put(entry)
                added++
            }
        }
        _summaries.value = db.summaries()
        added
    }

    private fun write(entry: Entry) {
        db.put(entry)
        val summary = if (entry.isEmpty) null else EntrySummary(
            day = entry.day,
            prompt = entry.prompt,
            preview = entry.body.take(280),
            mood = entry.mood,
            tags = entry.tags,
            words = entry.words,
            photos = entry.photos,
        )
        _summaries.update { list ->
            val rest = list.orEmpty().filter { it.day != entry.day }
            if (summary == null) rest else (rest + summary).sortedByDescending { it.day }
        }
    }
}
