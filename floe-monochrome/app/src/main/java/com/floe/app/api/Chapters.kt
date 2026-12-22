@file:OptIn(UnstableApi::class)

package com.floe.app.api

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.ChapterFrame
import androidx.media3.extractor.metadata.id3.Id3Decoder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** A part of an episode, from [startMs]. */
data class EpisodeChapter(val startMs: Long, val title: String)

/**
 * An episode's chapters, from wherever its makers put them: in the feed (Podlove's), a file the
 * feed names (`podcast:chapters`), the start of the audio file (ID3), or else a list of times in
 * its notes.
 */
object Chapters {
    private val found = ConcurrentHashMap<String, List<EpisodeChapter>>()

    suspend fun of(episode: Episode): List<EpisodeChapter> {
        found[episode.audio]?.let { return it }
        var failed = false
        suspend fun attempt(block: suspend () -> List<EpisodeChapter>): List<EpisodeChapter> =
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; emptyList() }
        val list = episode.chapters.usable()
            ?: episode.chaptersUrl?.let { url -> attempt { fromJson(Podcasts.text(url)) }.usable() }
            ?: attempt { withContext(Dispatchers.IO) { fromFile(episode.audio) } }.usable()
            ?: inNotes(episode.description).usable()
            ?: emptyList()
        // One that couldn't be asked for is asked for again next time.
        if (list.isNotEmpty() || !failed) found[episode.audio] = list
        return list
    }

    /** In order, each once; null for fewer than two, which say nothing. */
    private fun List<EpisodeChapter>.usable() = filter { it.title.isNotBlank() }.distinctBy { it.startMs }.sortedBy { it.startMs }.takeIf { it.size >= 2 }

    /** Podcasting 2.0's chapters file; ones marked out of the table of contents are left out. */
    fun fromJson(text: String): List<EpisodeChapter> {
        val a = JSONObject(text).optJSONArray("chapters") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val c = a.optJSONObject(i) ?: return@mapNotNull null
            if (!c.optBoolean("toc", true)) null else EpisodeChapter((c.optDouble("startTime", 0.0) * 1000).toLong(), c.optString("title").trim())
        }
    }

    private val LINE = Regex("""^\W{0,3}(?:(\d{1,2}):)?(\d{1,2}):(\d{2})\W+(.{2,100})$""")

    /** The lines of an episode's notes that start with a time ("12:30 – The interview"), if there are a few and in order. */
    fun inNotes(notes: String): List<EpisodeChapter> {
        val list = notes.lines().mapNotNull { l ->
            LINE.find(l.trim())?.destructured?.let { (h, m, s, title) ->
                EpisodeChapter(((h.toIntOrNull() ?: 0) * 3600 + m.toInt() * 60 + s.toInt()) * 1000L, title.trim())
            }
        }
        val inOrder = list.zipWithNext().all { (a, b) -> a.startMs < b.startMs }
        return if (list.size >= 3 && inOrder) list else emptyList()
    }

    /** A time ("01:02:03.500", or plain seconds) in ms. */
    fun time(s: String): Long {
        val parts = s.trim().split(':').map { it.toDoubleOrNull() ?: return 0 }
        return (parts.fold(0.0) { all, p -> all * 60 + p } * 1000).toLong()
    }

    /** The chapters in the ID3 tag at the start of an MP3; the rest of the file isn't fetched. */
    private fun fromFile(audio: String): List<EpisodeChapter> {
        val conn = Podcasts.open(audio, "bytes=0-${MOST_TAG - 1}")
        try {
            if (conn.responseCode !in 200..299) return emptyList()
            return conn.inputStream.use { input ->
                val head = ByteArray(10)
                if (!input.fill(head, 0) || String(head, 0, 3, Charsets.ISO_8859_1) != "ID3") return@use emptyList()
                val size = head.drop(6).fold(0) { n, b -> (n shl 7) or (b.toInt() and 0x7F) }
                if (size <= 0 || size > MOST_TAG - 10) return@use emptyList()
                val tag = head.copyOf(10 + size)
                if (!input.fill(tag, 10)) return@use emptyList()
                val frames = Id3Decoder().decode(tag, tag.size) ?: return@use emptyList()
                (0 until frames.length()).mapNotNull { i ->
                    val c = frames.get(i) as? ChapterFrame ?: return@mapNotNull null
                    val title = (0 until c.subFrameCount).firstNotNullOfOrNull { n ->
                        (c.getSubFrame(n) as? TextInformationFrame)?.takeIf { it.id == "TIT2" }?.values?.firstOrNull()
                    }
                    EpisodeChapter(c.startTimeMs.toLong(), title.orEmpty().trim())
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Fills [into] from [from] on; false when there wasn't enough. */
    private fun java.io.InputStream.fill(into: ByteArray, from: Int): Boolean {
        var n = from
        while (n < into.size) { val r = read(into, n, into.size - n); if (r < 0) return false; n += r }
        return true
    }

    /** Tags with a picture for every chapter run to many megabytes; those are left. */
    private const val MOST_TAG = 2 * 1024 * 1024

    fun toJson(list: List<EpisodeChapter>) = JSONArray(list.map { JSONObject().put("ms", it.startMs).put("title", it.title) })
    fun fromKept(a: JSONArray?): List<EpisodeChapter> =
        (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONObject(i)?.let { EpisodeChapter(it.optLong("ms"), it.optString("title")) } }
}
