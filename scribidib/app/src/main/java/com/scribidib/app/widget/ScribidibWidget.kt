package com.scribidib.app.widget

import android.content.Context
import com.scribidib.app.data.JournalDb
import com.scribidib.app.data.Prompts
import com.scribidib.app.data.Settings
import com.scribidib.app.data.Stats
import java.time.LocalDate

/**
 * Today's prompt and the writing streak. Only the prompt and a word count show: never
 * anything from the journal itself, so the app lock still keeps entries private.
 */
class ScribidibWidget : GildroidWidget() {
    override fun content(context: Context): WidgetContent {
        val today = LocalDate.now()
        val summaries = JournalDb(context).use { it.summaries() }
        val words = summaries.firstOrNull { it.day == today }?.words
        val prompts = Settings(context).showPrompts.value
        return WidgetContent(
            headline = if (prompts) Prompts.forDay(today).text else "Today's entry",
            detail = when {
                words == null -> "Tap to write"
                words == 1 -> "Written today · 1 word"
                else -> "Written today · $words words"
            },
            streak = Stats.of(summaries, today).currentStreak,
        )
    }
}
