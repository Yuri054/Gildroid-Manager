package com.floe.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Artwork you've picked in place of the server's, kept on the phone. Screens look a
 * cover up by its coverArt id in [overrides]; each choice remembers which ids it set
 * (an album's own and its songs'), so it can be undone as one.
 */
class ArtworkStore(private val file: File) {
    private val _overrides = MutableStateFlow<Map<String, String>>(emptyMap())
    /** coverArt id to picture address. */
    val overrides: StateFlow<Map<String, String>> = _overrides.asStateFlow()
    private var owners: Map<String, List<String>> = emptyMap()

    init { load() }

    /** The picture for [coverArt], if you've picked one. */
    fun of(coverArt: String?): String? = coverArt?.let { _overrides.value[it] }

    /** Whether [owner] ("album:<id>" or "artist:<id>") has a picked picture. */
    fun has(owner: String): Boolean = owner in owners

    fun set(owner: String, coverArtIds: Collection<String>, url: String) {
        val ids = coverArtIds.filter { it.isNotBlank() }.distinct()
        val map = _overrides.value.toMutableMap()
        owners[owner]?.forEach { map.remove(it) }
        ids.forEach { map[it] = url }
        owners = owners + (owner to ids)
        _overrides.value = map
        save()
    }

    fun reset(owner: String) {
        val ids = owners[owner] ?: return
        _overrides.value = _overrides.value - ids.toSet()
        owners = owners - owner
        save()
    }

    fun clear() {
        owners = emptyMap()
        _overrides.value = emptyMap()
        file.delete()
    }

    private fun load() {
        val o = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        val map = mutableMapOf<String, String>()
        val own = mutableMapOf<String, List<String>>()
        val entries = o.optJSONArray("choices") ?: JSONArray()
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val owner = e.optString("owner")
            val url = e.optString("url")
            if (owner.isEmpty() || url.isEmpty()) continue
            val ids = e.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty().filter { it.isNotEmpty() }
            own[owner] = ids
            ids.forEach { map[it] = url }
        }
        owners = own
        _overrides.value = map
    }

    private fun save() {
        val entries = JSONArray()
        owners.forEach { (owner, ids) ->
            val url = ids.firstNotNullOfOrNull { _overrides.value[it] } ?: return@forEach
            entries.put(JSONObject().put("owner", owner).put("url", url).put("ids", JSONArray(ids)))
        }
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONObject().put("choices", entries).toString())
            tmp.renameTo(file)
        }
    }
}
