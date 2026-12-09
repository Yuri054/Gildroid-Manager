package com.mule.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Your riffs: their files in the app's private riffs folder, and their details in SQLite. */
class Riffs(context: Context) {
    val folder: File = File(context.filesDir, "riffs").apply { mkdirs() }
    private val db = RiffDb(context)

    private val _all = MutableStateFlow<List<Riff>?>(null)
    /** Every riff, or null until they've been loaded. */
    val all: StateFlow<List<Riff>?> = _all.asStateFlow()

    private val _practice = MutableStateFlow<Map<LocalDate, Long>>(emptyMap())
    val practice: StateFlow<Map<LocalDate, Long>> = _practice.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        synchronized(db) {
            _all.value = db.all()
            _practice.value = db.practice()
        }
    }

    fun get(id: Long): Riff? = _all.value?.firstOrNull { it.id == id }

    fun file(riff: Riff) = File(folder, riff.file)

    /** A new, unused file for a recording. */
    fun newFile(extension: String): File {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        var f = File(folder, "riff-$stamp.$extension")
        var n = 2
        while (f.exists()) f = File(folder, "riff-$stamp-${n++}.$extension")
        return f
    }

    /** "Riff 4", or "Video riff 2": the next unused number. */
    fun nextTitle(video: Boolean): String {
        val base = if (video) "Video riff" else "Riff"
        val taken = _all.value.orEmpty().map { it.title }.toSet()
        var n = _all.value.orEmpty().count { it.isVideo == video } + 1
        while ("$base $n" in taken) n++
        return "$base $n"
    }

    suspend fun add(riff: Riff): Long = withContext(Dispatchers.IO) {
        synchronized(db) {
            val id = db.insert(riff)
            _all.value = _all.value.orEmpty() + riff.copy(id = id)
            id
        }
    }

    suspend fun update(riff: Riff) = withContext(Dispatchers.IO) {
        synchronized(db) {
            db.update(riff)
            _all.value = _all.value.orEmpty().map { if (it.id == riff.id) riff else it }
        }
    }

    suspend fun delete(riff: Riff) = withContext(Dispatchers.IO) {
        synchronized(db) {
            db.delete(riff.id)
            file(riff).delete()
            _all.value = _all.value.orEmpty().filter { it.id != riff.id }
        }
    }

    /** Adds [seconds] of practice to today. */
    suspend fun practised(seconds: Long) {
        if (seconds <= 0) return
        withContext(Dispatchers.IO) {
            synchronized(db) {
                val today = LocalDate.now()
                db.addPractice(today, seconds)
                _practice.value = _practice.value + (today to (_practice.value[today] ?: 0L) + seconds)
            }
        }
    }

    /** For backups: everything in the database. */
    fun snapshot(): Pair<List<Riff>, Map<LocalDate, Long>> = synchronized(db) { db.all() to db.practice() }

    /** For restores: replaces everything in the database. */
    fun replaceAll(riffs: List<Riff>, practice: Map<LocalDate, Long>) = synchronized(db) { db.replaceAll(riffs, practice) }

    companion object {
        /** Reads the practice log without the rest, for the progress provider. */
        fun practiceLog(context: Context): Map<LocalDate, Long> = RiffDb(context).use { it.practice() }
    }
}
