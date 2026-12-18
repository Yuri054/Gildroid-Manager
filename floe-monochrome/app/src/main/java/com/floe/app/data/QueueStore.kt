package com.floe.app.data

import com.floe.app.api.Song
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What was playing, so the queue comes back where you left it after Floe is closed. */
class SavedQueue(val songs: List<Song>, val index: Int, val positionMs: Long)

class QueueStore(private val file: File) {
    fun save(queue: SavedQueue) {
        runCatching {
            val json = JSONObject()
                .put("index", queue.index)
                .put("position", queue.positionMs)
                .put("songs", JSONArray().apply { queue.songs.forEach { put(it.toJson()) } })
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.toString())
            tmp.renameTo(file)
        }
    }

    fun load(): SavedQueue? = runCatching {
        if (!file.isFile) return null
        val json = JSONObject(file.readText())
        val arr = json.getJSONArray("songs")
        val songs = (0 until arr.length()).map { Song.from(arr.getJSONObject(it)) }
        if (songs.isEmpty()) return null
        SavedQueue(songs, json.optInt("index").coerceIn(0, songs.lastIndex), json.optLong("position").coerceAtLeast(0))
    }.getOrNull()

    fun clear() { file.delete() }
}
