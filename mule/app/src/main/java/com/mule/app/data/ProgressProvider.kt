package com.mule.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.time.LocalDate

/**
 * Shares your practice streak with Gildroid Home's progress page: numbers only,
 * never your riffs. content://io.github.yuri054.mule.progress/today
 */
class ProgressProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val context = context ?: return MatrixCursor(COLUMNS)
        val today = LocalDate.now()
        val log = runCatching { Riffs.practiceLog(context) }.getOrDefault(emptyMap())
        val stats = Stats.of(log, today)
        val done = stats.todaySeconds >= Stats.MIN_SECONDS
        return MatrixCursor(COLUMNS).apply {
            addRow(
                arrayOf<Any?>(
                    "Days practised",
                    stats.currentStreak,
                    stats.longestStreak,
                    if (done) 1 else 0,
                    if (stats.todaySeconds == 0L) "No practice yet today" else "${Stats.duration(stats.todaySeconds)} practised today",
                    (stats.todaySeconds.toDouble() / Stats.MIN_SECONDS).coerceAtMost(1.0),
                ),
            )
        }
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.gildroid.progress"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    private companion object {
        /** The Gildroid progress columns: see Gildroid Home's Progress.kt. */
        val COLUMNS = arrayOf("name", "streak", "best", "done_today", "summary", "progress")
    }
}
