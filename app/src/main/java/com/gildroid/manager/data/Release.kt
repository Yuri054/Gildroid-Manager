package com.gildroid.manager.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/** The latest GitHub release of an app. */
@Immutable
data class Release(
    val version: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    /** Null if the release has no APK attached. */
    val apkUrl: String?,
    val apkSize: Long,
    /** ISO-8601, e.g. 2026-12-02T20:43:39Z; may be empty. */
    val publishedAt: String,
)

object Releases {
    /** Parses GitHub's `releases/latest` response. */
    fun parse(json: String): Release {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        return parse(o, tag.trim().removePrefix("v").removePrefix("V"))
    }

    /**
     * Picks the newest published release whose tag is [prefix] followed by a version
     * (e.g. "scribidib-v1.2" for prefix "scribidib-"), from GitHub's `releases` list.
     * With an empty prefix, only plain tags such as "v1.2" count, so apps sharing a
     * repository never pick up each other's releases. Null if there is none.
     */
    fun pickLatest(json: String, prefix: String): Release? = pickAll(json, prefix).firstOrNull()

    /**
     * Every published release of the app in GitHub's `releases` list (tags as for
     * [pickLatest]), newest version first: the app's version history.
     */
    fun pickAll(json: String, prefix: String): List<Release> {
        val array = JSONArray(json)
        val all = ArrayList<Release>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) continue
            val tag = o.optString("tag_name").trim()
            if (!tag.startsWith(prefix)) continue
            val rest = tag.substring(prefix.length)
            if (!versionTag.matches(rest)) continue
            all += parse(o, rest.removePrefix("v").removePrefix("V"))
        }
        return all.sortedWith { a, b -> if (isNewer(a.version, b.version)) -1 else if (isNewer(b.version, a.version)) 1 else 0 }
            .distinctBy { it.version }
    }

    private val versionTag = Regex("""[vV]?\d+(\.\d+)*(-[\w.]+)?""")

    private fun parse(o: JSONObject, version: String): Release {
        val tag = o.getString("tag_name")
        var apkUrl: String? = null
        var apkSize = 0L
        val assets = o.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url").ifBlank { null }
                    apkSize = a.optLong("size")
                    break
                }
            }
        }
        return Release(
            version = version,
            title = o.optString("name").ifBlank { tag },
            notes = o.optString("body").trim(),
            pageUrl = o.optString("html_url"),
            apkUrl = apkUrl,
            apkSize = apkSize,
            publishedAt = o.optString("published_at").takeIf { it != "null" }.orEmpty(),
        )
    }

    /**
     * True if [candidate] (e.g. "1.10") is a later version than [current] (e.g. "1.9").
     * Missing parts count as 0, so 1.4 == 1.4.0; a release is newer than a "-dev"
     * build with the same numbers.
     */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = numbers(candidate)
        val b = numbers(current)
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return current.contains('-') && !candidate.contains('-')
    }

    private fun numbers(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore(' ')
            .split('.').mapNotNull { it.trim().toIntOrNull() }
}
