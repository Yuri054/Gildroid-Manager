package com.gildroid.manager.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray

/** An app that Gildroid Manager can install and keep up to date. */
@Immutable
data class CatalogApp(
    val id: String,
    val name: String,
    val summary: String,
    val description: String,
    /** GitHub "owner/name" whose releases carry the APK. */
    val repo: String,
    val packageName: String,
    /** Icon background colour (ARGB), used until the app is installed. */
    val accent: Long,
) {
    val repoUrl: String get() = "https://github.com/$repo"
    val releasesUrl: String get() = "$repoUrl/releases"
    val latestReleaseApi: String get() = "https://api.github.com/repos/$repo/releases/latest"
}

object Catalog {
    const val SELF_ID = "gildroid-manager"

    /**
     * Published from this repository's default branch, so new Gildroid apps show up
     * without updating the manager. The built-in list below is used until it loads.
     */
    const val REMOTE_URL = "https://raw.githubusercontent.com/Yuri054/Gildroid-Manager/main/catalog.json"

    val self = CatalogApp(
        id = SELF_ID,
        name = "Gildroid Manager",
        summary = "Installs and updates Gildroid apps",
        description = "This app. It downloads Gildroid apps from their GitHub releases, " +
            "installs them, and keeps them up to date.",
        repo = "Yuri054/Gildroid-Manager",
        packageName = "io.github.yuri054.gildroid",
        accent = 0xFFB8892BL,
    )

    val builtIn: List<CatalogApp> = listOf(
        CatalogApp(
            id = "word-nerd",
            name = "Word Nerd",
            summary = "A dictionary of obscure & enchanting words",
            description = "Collect delightful, rarely used words like petrichor, apricity and " +
                "mundivagant. A new word every day, a browsable A–Z lexicon with themes, " +
                "pronunciations, etymologies and example sentences, and a daily word notification.",
            repo = "Yuri054/Word-Nerd",
            packageName = "io.github.yuri054.wordnerd",
            accent = 0xFF4FA3A5L,
        ),
        CatalogApp(
            id = "buchmory",
            name = "Buchmory",
            summary = "Track your reading progress and history",
            description = "Log reading sessions, keep notes and quotes, and see yearly statistics " +
                "and a reading calendar. Find books online or by barcode, and back up or import " +
                "your library from Bookmory.",
            repo = "Yuri054/Buchmory",
            packageName = "com.buchmory.app",
            accent = 0xFF5B4B8AL,
        ),
        self,
    )

    /**
     * Parses catalog.json: an array of objects with id, name, summary, description,
     * repo, package and an optional accent ("#RRGGBB"). Entries missing a required
     * field are skipped. The manager itself is always included, last.
     */
    fun parse(json: String): List<CatalogApp> {
        val array = JSONArray(json)
        val apps = ArrayList<CatalogApp>(array.length() + 1)
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            val repo = o.optString("repo").trim()
            val pkg = o.optString("package").trim()
            if (id.isEmpty() || name.isEmpty() || pkg.isEmpty() || repo.count { it == '/' } != 1) continue
            if (id == SELF_ID || !seen.add(id)) continue
            apps += CatalogApp(
                id = id,
                name = name,
                summary = o.optString("summary").trim(),
                description = o.optString("description").trim(),
                repo = repo,
                packageName = pkg,
                accent = parseColor(o.optString("accent")) ?: builtIn.firstOrNull { it.id == id }?.accent ?: DEFAULT_ACCENT,
            )
        }
        apps += self
        return apps
    }

    private const val DEFAULT_ACCENT = 0xFF6F6A5EL

    internal fun parseColor(value: String): Long? {
        val hex = value.trim().removePrefix("#")
        if (hex.length != 6 && hex.length != 8) return null
        val n = hex.toLongOrNull(16) ?: return null
        return if (hex.length == 6) 0xFF000000L or n else n
    }
}
