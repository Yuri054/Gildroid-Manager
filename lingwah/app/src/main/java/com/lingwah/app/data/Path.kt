package com.lingwah.app.data

import androidx.compose.runtime.Immutable

enum class LessonState { DONE, CURRENT, LOCKED }

/** A few new words, learned together. */
@Immutable
data class Lesson(val index: Int, val notes: List<Note>, val state: LessonState) {
    val number get() = index + 1
}

/** A group of lessons on the path, with a heading. */
@Immutable
data class PathUnit(val index: Int, val lessons: List<Lesson>) {
    val number get() = index + 1

    /** A taste of what's in it: its first few words, without articles. */
    val preview: String
        get() = lessons.flatMap { it.notes }.take(4).joinToString(", ") { Path.bare(it.word) } + "…"

    val done get() = lessons.all { it.state == LessonState.DONE }
}

/**
 * The course as a path of lessons, in order of usefulness. A lesson is done once all
 * its words have been started (the scheduler has seen each at least once), so words
 * learned before the path existed count too. The first lesson that isn't done is the
 * one to do next; the ones after it are locked.
 */
object Path {
    const val WORDS_PER_LESSON = 6
    const val LESSONS_PER_UNIT = 5

    fun build(notes: List<Note>, started: Set<String>): List<PathUnit> {
        var current = false
        val lessons = notes.chunked(WORDS_PER_LESSON).mapIndexed { i, words ->
            val state = when {
                words.all { it.key in started } -> LessonState.DONE
                !current -> LessonState.CURRENT.also { current = true }
                else -> LessonState.LOCKED
            }
            Lesson(i, words, state)
        }
        // A lesson already done after the current one (words learned out of order)
        // stays done; everything else after it is locked.
        return lessons.chunked(LESSONS_PER_UNIT).mapIndexed { i, ls -> PathUnit(i, ls) }
    }

    private val article = Regex("""^(der |die |das |le |la |les |l'|un |une )""")

    /** "der Tisch" → "Tisch", "l'eau" → "eau". */
    fun bare(word: String): String = word.replaceFirst(article, "")
}
