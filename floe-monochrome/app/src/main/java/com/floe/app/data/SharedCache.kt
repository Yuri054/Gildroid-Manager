package com.floe.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import java.io.File
import java.security.MessageDigest

/**
 * Floe and Floe Monochrome share what they've fetched: when one hasn't got a cover, a server
 * answer, lyrics or credits yet, it asks the other (if that's installed) before the network,
 * and keeps a copy. Each reads the other's through [SharedCacheProvider], which answers only
 * the other app, signed with the same key, and only with those caches. Downloaded songs are
 * shared the same way, through [SharedDownloadsProvider]: one app downloading a song first
 * copies it from the other's downloads, if it has it.
 */
object SharedCache {
    const val FLOE = "io.github.yuri054.floe"
    const val MONOCHROME = "io.github.yuri054.floe.monochrome"

    /** In the files folder: who's signed in (a hash), so server answers are only shared for the same server and user. */
    const val ID_FILE = "shared-cache-id"

    @Volatile private var context: Context? = null
    @Volatile private var installedAt = 0L
    @Volatile private var installed = false
    @Volatile private var theirIdAt = 0L
    @Volatile private var theirId: String? = null

    fun init(app: Context) { context = app.applicationContext }

    private fun sibling(c: Context) = if (c.packageName == MONOCHROME) FLOE else MONOCHROME
    private fun authority(c: Context) = sibling(c) + ".sharedcache"

    /** Whether the other app is there to ask, looked at again at most once a minute. */
    private fun available(c: Context): Boolean {
        val now = System.currentTimeMillis()
        if (now - installedAt > 60_000) {
            installed = runCatching { c.packageManager.resolveContentProvider(authority(c), 0) != null }.getOrDefault(false)
            installedAt = now
        }
        return installed
    }

    /** The other app's copy of [path] ("f/…" in its files folder, "c/…" in its cache folder), or null. */
    fun read(path: String): ByteArray? {
        val c = context ?: return null
        if (!available(c)) return null
        return runCatching {
            c.contentResolver.openInputStream(Uri.parse("content://${authority(c)}/$path"))?.use { it.readBytes() }
        }.getOrNull()
    }

    /** Copies the other app's [path] to [dest], if it has it; true if [dest] now holds it. */
    fun fill(path: String, dest: File, sameServer: Boolean = false): Boolean {
        if (sameServer && !sameSignIn()) return false
        val bytes = read(path) ?: return false
        return runCatching {
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(dest)) { dest.delete(); tmp.renameTo(dest) }
            dest.isFile
        }.getOrDefault(false)
    }

    /**
     * The quality the other app keeps song [id] downloaded at, or null if it hasn't got it. A
     * song from your server ([sameServer]) is only taken from it when it's signed in to the same
     * server as the same user, as song ids are the server's.
     */
    fun siblingDownload(id: String, sameServer: Boolean): Int? {
        val c = context ?: return null
        if (!available(c)) return null
        if (sameServer && !sameSignIn()) return null
        val uri = Uri.parse("content://${sibling(c)}.shareddownloads").buildUpon().appendPath("q").appendPath(id).build()
        return runCatching {
            c.contentResolver.query(uri, null, null, null, null)?.use { if (it.moveToFirst()) it.getInt(0) else null }
        }.getOrNull()
    }

    /** Where to read the other app's download of [id], kept at [kbps]. */
    fun siblingDownloadUri(id: String, kbps: Int): Uri {
        val c = context ?: error("Not started")
        return Uri.parse("content://${sibling(c)}.shareddownloads").buildUpon().appendPath("d").appendPath("$id@$kbps").build()
    }

    /** Whether whoever is calling this app's provider is the other Floe app, signed with the same key. */
    fun trusted(c: Context): Boolean {
        val caller = Binder.getCallingUid()
        return caller != Process.myUid() &&
            c.packageManager.getPackagesForUid(caller).orEmpty().any { it == FLOE || it == MONOCHROME } &&
            c.packageManager.checkSignatures(caller, Process.myUid()) == PackageManager.SIGNATURE_MATCH
    }

    /** Notes who's signed in here (null when no one), for [sameSignIn] in the other app. */
    fun setSignIn(app: Context, url: String?, user: String?) {
        val f = File(app.filesDir, ID_FILE)
        runCatching { if (url == null) f.delete() else f.writeText(hash("$url|$user")) }
    }

    /** Whether both apps are signed in to the same server as the same user (looked at again every half minute). */
    private fun sameSignIn(): Boolean {
        val c = context ?: return false
        val mine = runCatching { File(c.filesDir, ID_FILE).readText() }.getOrNull() ?: return false
        val now = System.currentTimeMillis()
        if (now - theirIdAt > 30_000) {
            theirId = read("f/$ID_FILE")?.toString(Charsets.UTF_8)
            theirIdAt = now
        }
        return theirId == mine
    }

    /** Coil's name for a cover kept under [key]: its files are "<this>.0" (headers) and "<this>.1" (the picture). */
    fun coverFileName(key: String): String = hash(key, "SHA-256")

    private fun hash(s: String, algorithm: String = "SHA-1") =
        MessageDigest.getInstance(algorithm).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Whether this process is the one [SharedCacheProvider] runs in, where the app starts nothing else. */
    fun isProviderProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= 28) android.app.Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrNull()
        return name?.endsWith(":share") == true
    }
}

/**
 * Lets the other Floe app read this one's caches (see [SharedCache]): read only, only the
 * caches below, and only for the other app when it's signed with the same key as this one.
 * Runs in its own small process, so asking doesn't start this app.
 */
class SharedCacheProvider : ContentProvider() {
    private val allowed = listOf(
        Regex("""f/covers/[0-9a-f]{64}\.[01]"""),
        Regex("""f/responses/[0-9a-f]{40}\.json"""),
        Regex("""f/credits/[0-9a-f]{40}\.json"""),
        Regex("""c/lyrics/-?[0-9a-f]{1,8}-[0-9]+\.json"""),
        Regex("""f/${SharedCache.ID_FILE}"""),
    )

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("Read only")
        val c = context ?: return null
        if (!SharedCache.trusted(c)) throw SecurityException("Not shared with this app")
        val path = uri.path?.trimStart('/') ?: throw java.io.FileNotFoundException()
        if (allowed.none { it.matches(path) }) throw java.io.FileNotFoundException(path)
        val base = if (path.startsWith("c/")) c.cacheDir else c.filesDir
        val f = File(base, path.substring(2))
        if (!f.isFile) throw java.io.FileNotFoundException(path)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
