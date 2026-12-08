package com.ordelees.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.time.LocalDate
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * Shares your logging streak and today's calories against your goal with Gildroid
 * Home's progress page; never what you ate. content://io.github.yuri054.ordelees.progress/today
 */
class ProgressProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val context = context ?: return MatrixCursor(COLUMNS)
        val today = LocalDate.now().toEpochDay()
        val (days, kcal, kg) = runCatching {
            OrdeleesDb(context).use { helper ->
                val db = helper.readableDatabase
                val days = db.rawQuery("SELECT DISTINCT day FROM entries", null).use { c ->
                    buildSet { while (c.moveToNext()) add(c.getLong(0)) }
                }
                val kcal = db.rawQuery("SELECT SUM(kcal) FROM entries WHERE day = ?", arrayOf(today.toString())).use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getDouble(0) else 0.0
                }
                val kg = db.rawQuery("SELECT kg FROM weights ORDER BY day DESC LIMIT 1", null).use { c ->
                    if (c.moveToFirst()) c.getDouble(0) else null
                }
                Triple(days, kcal, kg)
            }
        }.getOrDefault(Triple(emptySet(), 0.0, null))
        val goal = Settings(context).goals.value.dailyKcal(kg).coerceAtLeast(1)
        val logged = today in days
        val n = NumberFormat.getIntegerInstance()
        return MatrixCursor(COLUMNS).apply {
            addRow(
                arrayOf<Any?>(
                    "Days logged",
                    streak(days, today),
                    longest(days),
                    if (logged) 1 else 0,
                    if (logged) "${n.format(kcal.roundToInt())} of ${n.format(goal)} kcal today" else "Nothing logged yet today",
                    (kcal / goal).coerceIn(0.0, 1.0),
                ),
            )
        }
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.gildroid.progress"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        /** The Gildroid progress columns: see Gildroid Home's Progress.kt. */
        private val COLUMNS = arrayOf("name", "streak", "best", "done_today", "summary", "progress")

        /** Days in a row with food logged, up to today (or yesterday, if today has nothing yet). */
        fun streak(days: Set<Long>, today: Long): Int {
            var d = if (today in days) today else today - 1
            var n = 0
            while (d in days) { n++; d-- }
            return n
        }

        /** The most days in a row ever logged. */
        fun longest(days: Set<Long>): Int = days.filter { it - 1 !in days }.maxOfOrNull { start ->
            var n = 0
            while (start + n in days) n++
            n
        } ?: 0
    }
}
