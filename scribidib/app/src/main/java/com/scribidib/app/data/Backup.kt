package com.scribidib.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The journal as a file you can keep anywhere, and read back in: a zip holding
 * journal.json (the entries and the notes) and the photos. Plain journal.json files, from version 1.0 or
 * written by hand, can be read too.
 */
/** What a backup holds. */
data class BackupData(val entries: List<Entry>, val notes: List<Note>)

object Backup {
    private const val FORMAT = "scribidib-journal"
    private const val JSON_NAME = "journal.json"
    private const val PHOTO_DIR = "photos/"

    /** Writes [entries], [notes] and the entries' photos (found with [photoFile]) as a zip. */
    fun writeZip(entries: List<Entry>, out: OutputStream, notes: List<Note> = emptyList(), photoFile: (String) -> File) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(write(entries, notes).toByteArray())
            zip.closeEntry()
            for (name in entries.flatMap { it.photos }.distinct()) {
                val f = photoFile(name)
                if (!f.isFile) continue
                // Photos are already JPEG; storing them saves time without costing space.
                zip.putNextEntry(
                    ZipEntry(PHOTO_DIR + name).apply {
                        method = ZipEntry.STORED
                        size = f.length()
                        compressedSize = f.length()
                        crc = crc32(f)
                    },
                )
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a zip from [writeZip] or a plain JSON backup. Photos are handed to
     * [savePhoto] as they're read. Throws IllegalArgumentException for other files.
     */
    fun readAny(input: InputStream, savePhoto: (name: String, data: InputStream) -> Unit): List<Entry> =
        readAll(input, savePhoto).entries

    /** Like [readAny], with the notes too. */
    fun readAll(input: InputStream, savePhoto: (name: String, data: InputStream) -> Unit): BackupData {
        val stream = BufferedInputStream(input)
        stream.mark(4)
        val magic = ByteArray(2).also { stream.read(it) }
        stream.reset()
        if (magic[0] != 'P'.code.toByte() || magic[1] != 'K'.code.toByte()) {
            val json = stream.readBytes().decodeToString()
            return BackupData(read(json), readNotes(json))
        }
        var data: BackupData? = null
        ZipInputStream(stream).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                when {
                    e.isDirectory -> Unit
                    e.name == JSON_NAME -> {
                        val json = zip.readBytes().decodeToString()
                        data = BackupData(read(json), readNotes(json))
                    }
                    e.name.startsWith(PHOTO_DIR) -> {
                        val name = e.name.removePrefix(PHOTO_DIR)
                        if (Photos.isValidName(name)) savePhoto(name, zip)
                    }
                }
            }
        }
        return requireNotNull(data) { "This file isn't a Scribidib backup." }
    }

    private fun crc32(f: File): Long {
        val crc = java.util.zip.CRC32()
        val buffer = ByteArray(64 * 1024)
        f.inputStream().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                crc.update(buffer, 0, n)
            }
        }
        return crc.value
    }

    fun write(entries: List<Entry>, notes: List<Note> = emptyList()): String {
        val array = JSONArray()
        for (e in entries) {
            array.put(
                JSONObject().apply {
                    put("date", e.day.toString())
                    if (e.prompt != null) put("prompt", e.prompt)
                    put("text", e.body)
                    if (e.mood != null) put("mood", e.mood.value)
                    put("tags", JSONArray(e.tags))
                    if (e.photos.isNotEmpty()) put("photos", JSONArray(e.photos))
                    e.word?.let {
                        put(
                            "word",
                            JSONObject()
                                .put("word", it.word)
                                .put("partOfSpeech", it.partOfSpeech)
                                .put("definition", it.definition)
                                .put("saved", it.saved),
                        )
                    }
                    put("created", e.createdAt)
                    put("updated", e.updatedAt)
                },
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 3)
            .put("entries", array)
            .put(
                "notes",
                JSONArray().apply {
                    for (n in notes) {
                        put(
                            JSONObject()
                                .put("id", n.id)
                                .put("title", n.title)
                                .put("text", n.body)
                                .put("pinned", n.pinned)
                                .apply { if (n.ink.isNotEmpty()) put("ink", n.ink) }
                                .put("created", n.createdAt)
                                .put("updated", n.updatedAt),
                        )
                    }
                },
            )
            .toString(2)
    }

    /** The notes in a backup; none in one from before notes existed. */
    fun readNotes(json: String): List<Note> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        if (root.optString("format") != FORMAT) return emptyList()
        val array = root.optJSONArray("notes") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optLong("id", -1L).takeIf { it > 0 } ?: continue
                add(
                    Note(
                        id = id,
                        title = o.optString("title"),
                        body = o.optString("text"),
                        pinned = o.optBoolean("pinned"),
                        createdAt = o.optLong("created", id),
                        updatedAt = o.optLong("updated", id),
                        ink = o.optString("ink"),
                    ),
                )
            }
        }.filterNot { it.isEmpty }
    }

    /** Throws IllegalArgumentException if [json] isn't a Scribidib backup. */
    fun read(json: String): List<Entry> {
        val root = runCatching { JSONObject(json) }.getOrNull()
        require(root != null && root.optString("format") == FORMAT) { "This file isn't a Scribidib backup." }
        val array = root.optJSONArray("entries") ?: JSONArray()
        val now = System.currentTimeMillis()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val day = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull() ?: continue
                val tags = o.optJSONArray("tags")
                val photos = o.optJSONArray("photos")
                val word = o.optJSONObject("word")?.let {
                    WordToUse(it.optString("word"), it.optString("partOfSpeech"), it.optString("definition"), it.optBoolean("saved"))
                }?.takeIf { it.word.isNotBlank() }
                add(
                    Entry(
                        day = day,
                        prompt = if (o.has("prompt") && !o.isNull("prompt")) o.getString("prompt") else null,
                        body = o.optString("text"),
                        mood = Mood.of(if (o.has("mood")) o.optInt("mood") else null),
                        tags = normalizeTags(List(tags?.length() ?: 0) { tags!!.optString(it) }),
                        createdAt = o.optLong("created", now),
                        updatedAt = o.optLong("updated", now),
                        photos = List(photos?.length() ?: 0) { photos!!.optString(it) }.filter(Photos::isValidName),
                        word = word,
                    ),
                )
            }
        }
    }
}
