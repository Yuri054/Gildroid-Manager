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
    /**
     * Prefix of this app's release tags, for apps that share a repository with
     * others (e.g. "scribidib-" for tags like scribidib-v1.0). Empty for plain vX.Y tags.
     */
    val tagPrefix: String = "",
) {
    val repoUrl: String get() = "https://github.com/$repo"
    val releasesUrl: String
        get() = if (tagPrefix.isEmpty()) "$repoUrl/releases" else "$repoUrl/releases?q=$tagPrefix&expanded=true"
    val releasesApi: String get() = "https://api.github.com/repos/$repo/releases?per_page=100"
}

object Catalog {
    const val SELF_ID = "gildroid-manager"

    /**
     * Published from this repository's main branch, so new Gildroid apps show up
     * without updating the manager. The built-in list below is used until it loads.
     * (catalog.json is the format read by versions 1.0 and 1.1, which don't know
     * about tag prefixes; it must only list apps with a repository of their own.)
     */
    const val REMOTE_URL = "https://raw.githubusercontent.com/Yuri054/Gildroid-Manager/main/catalog-v2.json"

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
        CatalogApp(
            id = "scribidib",
            name = "Scribidib",
            summary = "A daily journal with a prompt for every day",
            description = "Write a little every day. Each day brings a fresh prompt to get you " +
                "started, or write freely. Add your mood and tags, see the days you wrote on a " +
                "calendar, keep a streak going, search everything you've written, and lock it " +
                "with your fingerprint.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.scribidib",
            accent = 0xFF2E6B4FL,
            tagPrefix = "scribidib-",
        ),
        CatalogApp(
            id = "lingwah",
            name = "Lingwah",
            summary = "Learn German and French with flashcards, the Anki way",
            description = "Learn the most useful German and French words with spaced repetition. " +
                "Say how well you knew each word and Lingwah brings it back just before you'd " +
                "forget it. Hear every word spoken, see genders at a glance, practise both ways, " +
                "and keep a daily streak.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.lingwah",
            accent = 0xFF3F4AA8L,
            tagPrefix = "lingwah-",
        ),
        CatalogApp(
            id = "gildroid-home",
            name = "Gildroid Home",
            summary = "A home screen built around the Gildroid apps",
            description = "A fast, Material You home screen with your Gildroid apps together, Word " +
                "Nerd's word of the day under the clock, a dock for your favourites, and an app " +
                "drawer that follows your finger, with instant search and app shortcuts.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.gildroidhome",
            accent = 0xFFC2603AL,
            tagPrefix = "home-",
        ),
        CatalogApp(
            id = "ordelees",
            name = "Ordelees",
            summary = "A simple calorie tracker with goals and a weight log",
            description = "Count calories and macros with a diary of your meals. Search over 13,000 common " +
                "foods built in, or millions of products online by name or barcode, and add your own " +
                "foods in seconds. Set a goal from your height, weight and activity, track your " +
                "weight on a smoothed trend, and bring in your runs and rides from Strava.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.ordelees",
            accent = 0xFFB23A5BL,
            tagPrefix = "ordelees-",
        ),
        CatalogApp(
            id = "mule",
            name = "Mule",
            summary = "A guitar companion: tuner, riffs, pitch finder and metronome",
            description = "Tune with a big, steady dial in standard, drop, open or your own tunings. " +
                "Record riffs as sound or video, tag and sort them, and note their key, tempo and " +
                "tuning. Sing or play a note to find its pitch, and keep time with a metronome with " +
                "tap tempo and a daily practice streak.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.mule",
            accent = 0xFF8C4A1FL,
            tagPrefix = "mule-",
        ),
        CatalogApp(
            id = "floe",
            name = "Floe",
            summary = "A music player for your Navidrome or Subsonic server",
            description = "Play your own music library from Navidrome or any Subsonic server. Home, " +
                "Search and Your Library tabs, pages in each cover's colours, genres to browse, " +
                "background playback with a sleep timer and queue, songs kept on the phone for " +
                "offline play, and vibe mixes: describe a mood and Gemini picks songs from your " +
                "library, with your own API key.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.floe",
            accent = 0xFF23698CL,
            tagPrefix = "floe-",
        ),
        CatalogApp(
            id = "floe-monochrome",
            name = "Floe Monochrome",
            summary = "Floe with Monochrome streaming, beside the normal Floe",
            description = "Floe, as a separate app you can install beside it, with its own data. " +
                "It adds a developer option to stream music that isn't on your Navidrome or " +
                "Subsonic server through Monochrome's music API, with Monochrome albums and " +
                "artists in search, saved, downloaded and added to playlists like the rest of " +
                "your library.",
            repo = "Yuri054/Gildroid-Manager",
            packageName = "io.github.yuri054.floe.monochrome",
            accent = 0xFF3C3C3CL,
            tagPrefix = "floe-monochrome-",
        ),
        self,
    )

    /**
     * Parses catalog.json: an array of objects with id, name, summary, description,
     * repo, package, an optional accent ("#RRGGBB") and an optional tagPrefix. Entries missing a required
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
                tagPrefix = o.optString("tagPrefix").trim(),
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
