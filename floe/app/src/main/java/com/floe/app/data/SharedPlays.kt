package com.floe.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Floe and Floe Monochrome share one listening history: each keeps its own play log, and brings
 * in the other's listens (if the other is installed) when it starts and every few minutes, so
 * Stats, Rewind, the daylist and recommendations count everything you've played in either.
 * Clearing the history in one clears it in the other at its next look; a backup restored in
 * one is brought into the other in full.
 *
 * Each reads the other's through [SharedPlaysProvider], which answers only the other app,
 * signed with the same key ([SharedCache.trusted]). Listens are matched by song and start time,
 * so one brought back and forth isn't counted twice, and a listen that was still going on when
 * it was brought in is brought up to date later.
 *
 * - `content://<package>.sharedplays/state`: one row, "cleared_at" and "restored_at" ([PlayLog]).
 * - `content://<package>.sharedplays/plays?since=<ms>`: the listens started since then.
 */
object SharedPlays {
    /** How far back an update looks again, for listens that were still going on last time. */
    private const val OVERLAP_MS = 6 * 60 * 60 * 1000L

    val COLUMNS = arrayOf(
        "song_id", "title", "artist", "artist_id", "album", "album_id", "cover_art", "genre",
        "duration_s", "started_at", "listened_ms", "counted",
    )

    private fun authority(c: Context) =
        (if (c.packageName == SharedCache.MONOCHROME) SharedCache.FLOE else SharedCache.MONOCHROME) + ".sharedplays"

    /**
     * Brings the other app's listens into [log]; returns how many were new or brought up to date.
     * Does nothing when the other app isn't installed. Call off the main thread.
     */
    @Synchronized
    fun sync(c: Context, log: PlayLog): Int {
        val auth = authority(c)
        if (runCatching { c.packageManager.resolveContentProvider(auth, 0) == null }.getOrDefault(true)) return 0
        val base = Uri.parse("content://$auth")
        val (theirCleared, theirRestored) = runCatching {
            c.contentResolver.query(base.buildUpon().appendPath("state").build(), null, null, null, null)?.use {
                if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null
            }
        }.getOrNull() ?: return 0
        // Cleared there since it was cleared here: clear here too.
        if (theirCleared > log.clearedAt) log.clearBefore(theirCleared)
        val floor = log.clearedAt
        val prefs = c.getSharedPreferences("shared-plays", Context.MODE_PRIVATE)
        val latest = prefs.getLong("latest", 0L)
        val full = latest == 0L || theirRestored > prefs.getLong("restored", 0L)
        val since = if (full) floor else maxOf(floor, latest - OVERLAP_MS)
        val plays = runCatching {
            c.contentResolver.query(base.buildUpon().appendPath("plays").appendQueryParameter("since", since.toString()).build(), null, null, null, null)
                ?.use { cur ->
                    val out = ArrayList<Play>(cur.count.coerceAtLeast(0))
                    while (cur.moveToNext()) {
                        out += Play(
                            cur.getString(0), cur.getString(1), cur.getString(2), cur.str(3),
                            cur.getString(4), cur.str(5), cur.str(6), cur.str(7),
                            cur.getInt(8), cur.getLong(9), cur.getLong(10), cur.getInt(11) == 1,
                        )
                    }
                    out
                }
        }.getOrNull() ?: return 0
        val changed = log.merge(plays.filter { it.startedAt >= floor })
        prefs.edit()
            .putLong("latest", maxOf(latest, plays.maxOfOrNull { it.startedAt } ?: 0L))
            .putLong("restored", theirRestored)
            .apply()
        return changed
    }

    private fun Cursor.str(i: Int): String? = if (isNull(i)) null else getString(i)
}

/**
 * Lets the other Floe app read this one's listening history (see [SharedPlays]): read only, and
 * only for the other app when it's signed with the same key. Runs in the small sharing process,
 * so asking doesn't start this app.
 */
class SharedPlaysProvider : ContentProvider() {
    private val log by lazy { PlayLog(context!!) }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val c = context ?: return null
        if (!SharedCache.trusted(c)) throw SecurityException("Not shared with this app")
        return when (uri.pathSegments.singleOrNull()) {
            "state" -> MatrixCursor(arrayOf("cleared_at", "restored_at")).apply { addRow(arrayOf<Any>(log.clearedAt, log.restoredAt)) }
            "plays" -> {
                val since = uri.getQueryParameter("since")?.toLongOrNull() ?: 0L
                MatrixCursor(SharedPlays.COLUMNS).apply {
                    log.since(since).forEach { p ->
                        addRow(arrayOf<Any?>(
                            p.songId, p.title, p.artist, p.artistId, p.album, p.albumId, p.coverArt, p.tagGenre,
                            p.durationSec, p.startedAt, p.listenedMs, if (p.counted) 1 else 0,
                        ))
                    }
                }
            }
            else -> null
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
