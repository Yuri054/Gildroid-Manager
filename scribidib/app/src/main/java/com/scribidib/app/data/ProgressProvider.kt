package com.scribidib.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.time.LocalDate

/**
 * Shares your writing streak with Gildroid Home's progress page: numbers only,
 * never what you wrote. content://io.github.yuri054.scribidib.progress/today
 */
class ProgressProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val context = context ?: return MatrixCursor(COLUMNS)
        val today = LocalDate.now()
        val summaries = runCatching { JournalDb(context).use { it.summaries() } }.getOrDefault(emptyList())
        val stats = Stats.of(summaries, today)
        val words = summaries.firstOrNull { it.day == today }?.words
        return MatrixCursor(COLUMNS).apply {
            addRow(
                arrayOf<Any?>(
                    "Days written",
                    stats.currentStreak,
                    stats.longestStreak,
                    if (words != null) 1 else 0,
                    when {
                        words == null -> "Today's entry isn't written yet"
                        words == 1 -> "1 word written today"
                        else -> "$words words written today"
                    },
                    if (words != null) 1.0 else 0.0,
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
