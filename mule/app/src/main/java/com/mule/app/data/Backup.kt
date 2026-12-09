package com.mule.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mule.app.audio.NoteTracker
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup is a .zip holding mule.json (your riffs' details, the practice log and the
 * settings) and every recording under riffs/.
 */
object Backup {
    private const val INDEX = "mule.json"
    private const val FOLDER = "riffs/"
    private const val VERSION = 1

    /** Writes everything to [uri]. Returns how many riffs it holds. */
    fun write(context: Context, riffs: Riffs, settings: Settings, uri: Uri): Int {
        val (list, practice) = riffs.snapshot()
        val json = JSONObject()
            .put("app", "mule")
            .put("version", VERSION)
            .put("riffs", JSONArray().apply { list.forEach { put(it.toJson()) } })
            .put("practice", JSONObject().apply { practice.forEach { (d, s) -> put(d.toString(), s) } })
            .put("settings", settings.toJson())
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file")
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(INDEX))
            zip.write(json.toString().toByteArray())
            zip.closeEntry()
            list.forEach { riff ->
                val f = riffs.file(riff)
                if (!f.isFile) return@forEach
                zip.putNextEntry(ZipEntry(FOLDER + riff.file))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return list.size
    }

    /**
     * Replaces everything with the backup at [uri]. The recordings are unpacked to one
     * side first, so a broken backup changes nothing. Returns how many riffs it held;
     * the app has to restart afterwards.
     */
    fun restore(context: Context, riffs: Riffs, settings: Settings, uri: Uri): Int {
        val incoming = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var index: JSONObject? = null
        try {
            val input = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file")
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    when {
                        name == INDEX -> index = JSONObject(zip.readBytes().decodeToString())
                        name.startsWith(FOLDER) && safeName(name.removePrefix(FOLDER)) ->
                            File(incoming, name.removePrefix(FOLDER)).outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            val json = index?.takeIf { it.optString("app") == "mule" } ?: error("This isn't a Mule backup")
            if (json.optInt("version") > VERSION) error("This backup is from a newer Mule; update Mule first")
            val list = json.getJSONArray("riffs").let { a -> (0 until a.length()).map { riffOf(a.getJSONObject(it)) } }
            val practice = json.optJSONObject("practice")?.let { p ->
                p.keys().asSequence().mapNotNull { k -> runCatching { LocalDate.parse(k) to p.getLong(k) }.getOrNull() }.toMap()
            }.orEmpty()

            riffs.replaceAll(list, practice)
            riffs.folder.listFiles()?.forEach { it.delete() }
            incoming.listFiles()?.forEach { f -> f.copyTo(File(riffs.folder, f.name), overwrite = true) }
            json.optJSONObject("settings")?.let(settings::restore)
            return list.size
        } finally {
            incoming.deleteRecursively()
        }
    }

    /** Starts Mule afresh, so everything reads the restored riffs and settings. */
    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }

    /** A plain file name, so a crafted backup can't write outside the riffs folder. */
    private fun safeName(name: String) = name.isNotEmpty() && !name.contains('/') && !name.contains('\\') && name != "." && name != ".."

    private fun Riff.toJson() = JSONObject()
        .put("id", id).put("title", title).put("file", file).put("duration", durationMs).put("created", created)
        .put("key", key).put("bpm", bpm ?: JSONObject.NULL).put("tuning", tuning)
        .put("tags", tags.joinToString(",")).put("starred", starred)
        .put("notes", NoteTracker.encode(notes)).put("memo", memo)

    private fun riffOf(o: JSONObject): Riff {
        val file = o.getString("file")
        require(safeName(file)) { "Bad file name in backup" }
        return Riff(
            id = o.getLong("id"),
            title = o.optString("title"),
            file = file,
            durationMs = o.optLong("duration"),
            created = o.optLong("created"),
            key = o.optString("key"),
            bpm = if (o.isNull("bpm")) null else o.optInt("bpm"),
            tuning = o.optString("tuning"),
            tags = parseTags(o.optString("tags")),
            starred = o.optBoolean("starred"),
            notes = NoteTracker.decode(o.optString("notes")),
            memo = o.optString("memo"),
        )
    }
}
