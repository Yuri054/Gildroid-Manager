package com.ordelees.app.widget

import android.content.Context
import com.ordelees.app.OrdeleesApp
import com.ordelees.app.data.ProgressProvider
import com.ordelees.app.data.dailyKcal
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Calories left today, worked out as the diary does, and the logging streak. */
class OrdeleesWidget : GildroidWidget() {
    override fun content(context: Context): WidgetContent = runBlocking {
        val app = context.applicationContext as OrdeleesApp
        val today = LocalDate.now().toEpochDay()
        val d = app.ordelees.day(today)
        val goals = app.settings.goals.value
        val goal = goals.dailyKcal(app.ordelees.latest()?.kg)
        val budget = goal + d.burned * goals.exerciseCredit.share
        val eaten = d.eaten.kcal
        val left = budget - eaten
        WidgetContent(
            headline = "%,d kcal %s".format(abs(left).roundToInt(), if (left < 0) "over" else "left"),
            detail = if (d.entries.isEmpty()) "Nothing logged yet today" else "%,d of %,d eaten".format(eaten.roundToInt(), budget.roundToInt()),
            progress = if (budget > 0) eaten / budget else 0.0,
            streak = ProgressProvider.streak(app.ordelees.loggedDays(), today),
        )
    }
}
