package com.scribidib.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** The journal as a JSON file you can keep anywhere, and read back in. */
object Backup {
    private const val FORMAT = "scribidib-journal"

    fun write(entries: List<Entry>): String {
        val array = JSONArray()
        for (e in entries) {
            array.put(
                JSONObject().apply {
                    put("date", e.day.toString())
                    if (e.prompt != null) put("prompt", e.prompt)
                    put("text", e.body)
                    if (e.mood != null) put("mood", e.mood.value)
                    put("tags", JSONArray(e.tags))
                    put("created", e.createdAt)
                    put("updated", e.updatedAt)
                },
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("entries", array)
            .toString(2)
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
                add(
                    Entry(
                        day = day,
                        prompt = if (o.has("prompt") && !o.isNull("prompt")) o.getString("prompt") else null,
                        body = o.optString("text"),
                        mood = Mood.of(if (o.has("mood")) o.optInt("mood") else null),
                        tags = normalizeTags(List(tags?.length() ?: 0) { tags!!.optString(it) }),
                        createdAt = o.optLong("created", now),
                        updatedAt = o.optLong("updated", now),
                    ),
                )
            }
        }
    }
}
