package com.floe.app.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Names you've given albums and songs in Floe. The Subsonic API can't change a file's tags, so
 * they're kept here and put in place as albums and songs are read from the server.
 */
object Renames {
    private class Name(val original: String, val given: String?)

    private val albums = ConcurrentHashMap<String, Name>()
    private val songs = ConcurrentHashMap<String, Name>()
    @Volatile private var file: File? = null

    private val _version = MutableStateFlow(0)
    /** Goes up with each change, so what shows a name can look again. */
    val version: StateFlow<Int> = _version

    fun load(f: File) {
        file = f
        runCatching {
            if (!f.isFile) return
            val o = JSONObject(f.readText())
            fun read(key: String, into: MutableMap<String, Name>) {
                val m = o.optJSONObject(key) ?: return
                m.keys().forEach { id ->
                    val e = m.optJSONObject(id) ?: return@forEach
                    into[id] = Name(e.optString("original"), e.optString("name").ifEmpty { null })
                }
            }
            read("albums", albums)
            read("songs", songs)
        }
    }

    private fun save() {
        val f = file ?: return
        fun write(m: Map<String, Name>) = JSONObject().apply {
            m.forEach { (id, n) -> if (n.given != null) put(id, JSONObject().put("original", n.original).put("name", n.given)) }
        }
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(JSONObject().put("albums", write(albums)).put("songs", write(songs)).toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        _version.value++
    }

    /** The album's name as shown: yours if you gave it one, else [fromServer]. */
    fun album(id: String?, fromServer: String): String = id?.let { albums[it] }?.let { it.given ?: it.original } ?: fromServer
    fun song(id: String, fromServer: String): String = songs[id]?.let { it.given ?: it.original } ?: fromServer

    fun albumRenamed(id: String): Boolean = albums[id]?.given != null
    fun songRenamed(id: String): Boolean = songs[id]?.given != null

    /** Names the album [name]; blank or the server's own name goes back to the server's. */
    fun renameAlbum(id: String, shown: String, name: String) = rename(albums, id, shown, name)
    fun renameSong(id: String, shown: String, name: String) = rename(songs, id, shown, name)

    private fun rename(m: MutableMap<String, Name>, id: String, shown: String, name: String) {
        val original = m[id]?.original ?: shown
        val n = name.trim()
        // Kept with no name of yours, so what was already read shows the server's again at once.
        m[id] = Name(original, n.takeIf { it.isNotEmpty() && it != original })
        save()
    }
}
