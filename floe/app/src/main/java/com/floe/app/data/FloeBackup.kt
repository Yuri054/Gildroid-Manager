package com.floe.app.data

import android.content.Context
import android.content.Intent
import com.floe.app.BuildConfig
import com.floe.app.FloeApp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Everything you've set up in Floe, as one file: every setting, your listening history, and
 * what you've made or picked yourself (themes, playlist covers, background videos, picked
 * artwork, your profile picture, the saved queue). Floe and Floe Monochrome write and read the
 * same format, so a backup from one restores in the other: you can move between them with it.
 *
 * Not in it: what can be fetched again (covers, songs kept as they played, server answers,
 * lyrics, credits). Downloaded lists are: after a restore their songs are copied from the
 * other Floe app when it has them (see [SharedDownloadsProvider]), or download again.
 *
 * The file is a zip: manifest.json, prefs/<name>.json (one per settings file, values typed),
 * plays.json ([PlayBackup]'s format) and files/… (from the app's files folder).
 */
object FloeBackup {
    const val FORMAT = "floe-backup"
    const val VERSION = 1

    data class Summary(val settings: Int, val files: Int, val listens: Int, val from: String = "")

    /** Settings files that belong to this phone and this app, never copied. */
    private val SKIP_PREFS = setOf("widget", "monochrome-session", "sync", "hand-over")
    private val SKIP_PREF_PREFIXES = listOf("androidx.", "WebView", "com.google.", "_")

    /** Keys a restore leaves as they are here: this install's identity, what's really on the phone, and its launcher icon (each app has its own). */
    private val KEEP_LOCAL = mapOf(
        "connect" to setOf("id"),
        "downloads" to setOf("songs", "opus_checked"),
        "floe" to setOf("opus_purged", "app_icon"),
    )

    /**
     * Keys kept here when the backup doesn't mention them: Floe Monochrome's own settings, so a
     * backup from Floe doesn't turn Monochrome off. (Floe keeps them too, unused, so they come
     * back when you move back to Floe Monochrome.)
     */
    private val KEEP_IF_MISSING = mapOf(
        "floe" to setOf(
            "monochrome", "monochrome_cache", "developer",
            "monochrome_access", "monochrome_session_url", "monochrome_session_token",
        ),
    )

    /** In the files folder: what's fetched again or belongs to this install. covers/ is only partly kept (see [keptCover]). */
    private val SKIP_FILES = setOf(
        "music", "downloads", "credits", "monochrome", "podcasts", "sync", "last_crash.txt", "covers-saved.txt",
        SharedCache.ID_FILE, "restore",
    )

    private fun skipFile(name: String) =
        name in SKIP_FILES || name.startsWith("responses") || name.endsWith(".tmp")

    /** Covers you designed for playlists sit beside the cover cache; only they are kept. */
    private fun keptCover(name: String) = name.startsWith("playlist-")

    private val safeName = Regex("""[A-Za-z0-9_.\- ]+""")

    fun fileName(context: Context): String =
        "${context.getString(com.floe.app.R.string.app_name)} backup ${java.time.LocalDate.now()}.zip"

    // ---- Writing ----

    fun export(app: FloeApp, out: OutputStream): Summary {
        var prefsCount = 0
        var filesCount = 0
        val plays = runCatching { app.plays.all() }.getOrDefault(emptyList())
        ZipOutputStream(out.buffered()).use { zip ->
            val manifest = JSONObject()
                .put("format", FORMAT).put("version", VERSION)
                .put("app", app.packageName).put("appName", app.getString(com.floe.app.R.string.app_name))
                .put("appVersion", BuildConfig.VERSION_NAME).put("exportedAt", System.currentTimeMillis())
            zip.putText("manifest.json", manifest.toString(2))

            for (name in prefsNames(app)) {
                val all = app.getSharedPreferences(name, Context.MODE_PRIVATE).all
                if (all.isEmpty()) continue
                zip.putText("prefs/$name.json", prefsToJson(all).toString())
                prefsCount++
            }

            zip.putText("plays.json", PlayBackup.write(plays))

            app.filesDir.listFiles()?.sortedBy { it.name }?.forEach { top ->
                when {
                    top.name == "covers" -> top.listFiles { f -> f.isFile && keptCover(f.name) }?.forEach {
                        zip.putFile("files/covers/${it.name}", it); filesCount++
                    }
                    skipFile(top.name) -> Unit
                    else -> top.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { f ->
                        zip.putFile("files/" + f.relativeTo(app.filesDir).invariantSeparatorsPath, f); filesCount++
                    }
                }
            }
        }
        return Summary(prefsCount, filesCount, plays.size)
    }

    private fun prefsNames(context: Context): List<String> {
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }.orEmpty()
            .map { it.name.removeSuffix(".xml") }
            .filter { it !in SKIP_PREFS && SKIP_PREF_PREFIXES.none(it::startsWith) && it.matches(safeName) }
            .sorted()
    }

    internal fun prefsToJson(all: Map<String, *>): JSONObject {
        val o = JSONObject()
        for ((k, v) in all) {
            val typed = when (v) {
                is String -> JSONObject().put("t", "s").put("v", v)
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toString())
                is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.filterIsInstance<String>().sorted()))
                else -> null
            } ?: continue
            o.put(k, typed)
        }
        return o
    }

    private fun ZipOutputStream.putText(name: String, text: String) {
        putNextEntry(ZipEntry(name)); write(text.toByteArray()); closeEntry()
    }

    private fun ZipOutputStream.putFile(name: String, f: File) {
        putNextEntry(ZipEntry(name).apply { time = f.lastModified() })
        f.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    // ---- Reading ----

    /**
     * Restores [input] over what's here: the backup's settings replace these (but for the few
     * kept in [KEEP_LOCAL] and [KEEP_IF_MISSING]), its files replace these, and its listens are
     * added to the history. Throws [IllegalArgumentException], saying what's wrong, for a file
     * that isn't a backup, before changing anything. Call [restart] afterwards.
     */
    fun import(app: FloeApp, input: InputStream): Summary {
        val staging = File(app.filesDir, "restore")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            unpack(input, staging)
            val manifest = runCatching { JSONObject(File(staging, "manifest.json").readText()) }.getOrNull()
            if (manifest == null || manifest.optString("format") != FORMAT) throw IllegalArgumentException("That file isn't a Floe backup.")
            if (manifest.optInt("version") > VERSION) throw IllegalArgumentException("That backup is from a newer Floe. Update this app to restore it.")
            val from = manifest.optString("appName")

            // Settings.
            var prefsCount = 0
            File(staging, "prefs").listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { f ->
                val name = f.name.removeSuffix(".json")
                if (name in SKIP_PREFS || SKIP_PREF_PREFIXES.any(name::startsWith) || !name.matches(safeName)) return@forEach
                val backup = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return@forEach
                restorePrefs(app.getSharedPreferences(name, Context.MODE_PRIVATE), name, backup)
                prefsCount++
            }
            // Monochrome is only reached through Developer options: keep them showing while it's on.
            app.getSharedPreferences("floe", Context.MODE_PRIVATE).let { p ->
                if (p.getBoolean("monochrome", false) && !p.getBoolean("developer", false)) p.edit().putBoolean("developer", true).commit()
            }

            // Listening history: added to, never taken from.
            val listens = File(staging, "plays.json").takeIf { it.isFile }
                ?.let { runCatching { app.plays.restore(PlayBackup.read(it.readText())) }.getOrDefault(0) } ?: 0

            // Files.
            var filesCount = 0
            File(staging, "files").listFiles()?.forEach { top ->
                if (top.name == "covers") {
                    val covers = File(app.filesDir, "covers").apply { mkdirs() }
                    covers.listFiles { f -> keptCover(f.name) }?.forEach { it.delete() }
                    top.listFiles { f -> f.isFile && keptCover(f.name) }?.forEach { it.copyTo(File(covers, it.name), overwrite = true); filesCount++ }
                    return@forEach
                }
                if (skipFile(top.name)) return@forEach
                val dest = File(app.filesDir, top.name)
                dest.deleteRecursively()
                top.copyRecursively(dest, overwrite = true)
                filesCount += top.walkTopDown().count { it.isFile }
            }
            return Summary(prefsCount, filesCount, listens, from)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun unpack(input: InputStream, into: File) {
        val root = into.canonicalFile
        var any = false
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    any = true
                    if (e.isDirectory) continue
                    val f = File(root, e.name).canonicalFile
                    // Nothing may land outside the folder it's unpacked into.
                    if (!f.path.startsWith(root.path + File.separator)) continue
                    f.parentFile?.mkdirs()
                    f.outputStream().use { zip.copyTo(it) }
                    e.time.takeIf { it > 0 }?.let(f::setLastModified)
                }
            }
        } catch (e: java.io.IOException) {
            throw IllegalArgumentException("That file isn't a Floe backup.")
        }
        if (!any) throw IllegalArgumentException("That file isn't a Floe backup.")
    }

    internal fun restorePrefs(prefs: android.content.SharedPreferences, name: String, backup: JSONObject) {
        val keepLocal = KEEP_LOCAL[name].orEmpty()
        val keepIfMissing = KEEP_IF_MISSING[name].orEmpty()
        val edit = prefs.edit()
        for (k in prefs.all.keys) {
            if (k in keepLocal) continue
            if (k in keepIfMissing && !backup.has(k)) continue
            if (!backup.has(k)) edit.remove(k)
        }
        for (k in backup.keys()) {
            if (k in keepLocal) continue
            val o = backup.optJSONObject(k) ?: continue
            when (o.optString("t")) {
                "s" -> edit.putString(k, o.optString("v"))
                "b" -> edit.putBoolean(k, o.optBoolean("v"))
                "i" -> edit.putInt(k, o.optInt("v"))
                "l" -> edit.putLong(k, o.optLong("v"))
                "f" -> o.optString("v").toFloatOrNull()?.let { edit.putFloat(k, it) }
                "ss" -> o.optJSONArray("v")?.let { a -> edit.putStringSet(k, (0 until a.length()).mapTo(HashSet()) { a.optString(it) }) }
            }
        }
        edit.commit()
    }

    /** Starts the app afresh, so everything reads the restored settings. */
    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}
