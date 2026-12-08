package com.lingwah.app.widget

import android.content.Context
import com.lingwah.app.LingwahApp
import com.lingwah.app.data.CourseStats
import com.lingwah.app.data.Courses
import com.lingwah.app.data.LingwahDb
import com.lingwah.app.data.Scheduler
import kotlinx.coroutines.runBlocking

/** Cards to review in the current course, today's XP against the daily goal, and the study streak. */
class LingwahWidget : GildroidWidget() {
    override fun content(context: Context): WidgetContent = runBlocking {
        val app = context.applicationContext as LingwahApp
        val code = app.settings.course.value
        val now = System.currentTimeMillis()
        val counts = app.lingwah.queue(code).counts(now)
        val due = counts.learning + counts.review
        val scheduler = Scheduler()
        val today = scheduler.day(now)
        val goal = app.settings.dailyGoal.value.coerceAtLeast(1)
        val (days, xp) = LingwahDb(context).use { db ->
            (db.studyTimes() + db.xpTimes()).mapTo(HashSet()) { scheduler.day(it) } to db.xpSince(scheduler.dayStart(today))
        }
        val course = Courses.byCode(code)?.name ?: ""
        WidgetContent(
            headline = when {
                due > 0 -> if (due == 1) "1 card to review" else "$due cards to review"
                counts.new > 0 -> "${counts.new} new ${if (counts.new == 1) "word" else "words"}"
                else -> "All done for today"
            },
            detail = listOf(course, if (xp >= goal) "Daily goal met: $xp XP" else "$xp of $goal XP today")
                .filter { it.isNotBlank() }.joinToString(" · "),
            progress = xp.toDouble() / goal,
            streak = CourseStats.streak(days, today),
        )
    }
}
