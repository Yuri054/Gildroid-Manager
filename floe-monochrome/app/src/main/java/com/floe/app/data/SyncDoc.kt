package com.floe.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * What your devices agree on: things by name ("hidden/<album>", "show/<podcast>"), each with its
 * value and when it was last changed. A thing taken away stays as an entry with no value, so the
 * other devices hear of it. Of two versions of one thing the later wins, so devices can change
 * different things without losing either. No Android in here, so it can be tested.
 */
class SyncDoc(val entries: Map<String, Entry> = emptyMap()) {
    /** [value] is null once the thing's gone. [at] is ms since 1970. */
    data class Entry(val value: String?, val at: Long)

    /** A thing as it is on this phone; [at] is when it was changed, where the phone knows. */
    data class Item(val value: String, val at: Long? = null)

    fun toJson(): String {
        val items = JSONObject()
        entries.forEach { (k, e) -> items.put(k, JSONObject().put("t", e.at).apply { e.value?.let { put("v", it) } }) }
        return JSONObject().put("version", VERSION).put("items", items).toString()
    }

    /**
     * This with what changed on the phone since the last sync: [here] is everything on it now,
     * [seen] what was on it then. Things new to a phone that has never synced count as [OLD], so
     * joining your other devices doesn't undo what they've agreed.
     */
    fun changedBy(here: Map<String, Item>, seen: Map<String, String>, now: Long, first: Boolean): SyncDoc {
        val out = LinkedHashMap(entries)
        for ((k, item) in here) if (seen[k] != item.value) out[k] = Entry(item.value, item.at ?: if (first) OLD else now)
        for (k in seen.keys) if (k !in here && entries[k]?.value != null) out[k] = Entry(null, now)
        return SyncDoc(out)
    }

    /** This and [other] together. When both changed a thing at the same moment, [other]'s stands. */
    fun with(other: SyncDoc): SyncDoc {
        val out = LinkedHashMap(entries)
        for ((k, theirs) in other.entries) {
            val ours = out[k]
            if (ours == null || theirs.at >= ours.at) out[k] = theirs
        }
        return SyncDoc(out)
    }

    /**
     * This, for a device syncing for the first time, with [lists] (things that are one JSON list
     * each) joined: what [theirs] has first, then what's only [here]. Taking theirs alone would
     * lose what you'd pinned on this device.
     */
    fun joined(theirs: List<SyncDoc>, here: Map<String, Item>, lists: List<String>, now: Long): SyncDoc {
        val out = LinkedHashMap(entries)
        for (k in lists) {
            val there = entries[k]?.value?.takeIf { theirs.any { d -> k in d.entries } } ?: continue
            val mine = here[k]?.value ?: continue
            val both = (items(there) + items(mine)).distinct()
            if (both.size > items(there).size) out[k] = Entry(JSONArray(both).toString(), now)
        }
        return SyncDoc(out)
    }

    private fun items(list: String) = JSONArray(list).let { a -> (0 until a.length()).map { a.getString(it) } }

    /**
     * Without things gone for longer than [FORGET_MS] (every device will have heard by then), and
     * without episodes nobody's touched for over a year.
     */
    fun tidied(now: Long): SyncDoc = SyncDoc(
        entries.filter { (k, e) -> if (k.startsWith("episode/")) now - e.at < FORGET_EPISODES_MS else e.value != null || now - e.at < FORGET_MS },
    )

    companion object {
        const val VERSION = 1
        /** When something was changed, when that isn't known: before anything that is. */
        const val OLD = 1L
        private const val FORGET_MS = 180L * 24 * 60 * 60_000
        private const val FORGET_EPISODES_MS = 400L * 24 * 60 * 60_000

        fun from(json: String): SyncDoc {
            val o = JSONObject(json)
            if (o.optInt("version") > VERSION) throw IllegalStateException("Your other device has a newer Floe. Update this one to sync.")
            val items = o.optJSONObject("items") ?: return SyncDoc()
            return SyncDoc(items.keys().asSequence().associateWith { k ->
                val e = items.getJSONObject(k)
                Entry(if (e.isNull("v")) null else e.getString("v"), e.optLong("t"))
            })
        }
    }
}
