package com.lingwah.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Shares your study streak and today's XP with Gildroid Home's progress page.
 * content://io.github.yuri054.lingwah.progress/today
 */
class ProgressProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val context = context ?: return MatrixCursor(COLUMNS)
        val scheduler = Scheduler()
        val now = System.currentTimeMillis()
        val today = scheduler.day(now)
        val goal = Settings(context).dailyGoal.value.coerceAtLeast(1)
        val (days, xp) = runCatching {
            LingwahDb(context).use { db ->
                (db.studyTimes() + db.xpTimes()).mapTo(HashSet()) { scheduler.day(it) } to db.xpSince(scheduler.dayStart(today))
            }
        }.getOrDefault(emptySet<java.time.LocalDate>() to 0)
        return MatrixCursor(COLUMNS).apply {
            addRow(
                arrayOf<Any?>(
                    "Days studied",
                    CourseStats.streak(days, today),
                    CourseStats.longestStreak(days),
                    if (xp >= goal) 1 else 0,
                    if (xp >= goal) "Daily goal met: $xp XP today" else "$xp of $goal XP today",
                    (xp.toDouble() / goal).coerceIn(0.0, 1.0),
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
