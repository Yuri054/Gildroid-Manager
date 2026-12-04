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

    init {
        scope.launch {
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

    /** Writes the whole journal, photos included, as a backup. Returns how many entries it holds. */
    suspend fun export(out: java.io.OutputStream): Int = withContext(writer) {
        val entries = db.all()
        Backup.writeZip(entries, out, photos::file)
        entries.size
    }

    /** Reads a backup made by [export] (or a plain JSON one) and adds its entries. */
    suspend fun import(input: java.io.InputStream): Int = withContext(writer) {
        val added = import(Backup.readAny(input, photos::restore))
        photos.cleanUp(db.allPhotos())
        added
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
