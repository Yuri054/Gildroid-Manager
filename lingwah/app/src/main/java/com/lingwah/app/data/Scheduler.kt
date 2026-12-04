package com.lingwah.app.data

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class CardState { NEW, LEARNING, REVIEW, RELEARNING }

enum class Rating(val label: String) { AGAIN("Again"), HARD("Hard"), GOOD("Good"), EASY("Easy") }

/**
 * One flashcard: a note in one direction. [reverse] cards show the meaning and ask
 * for the word. [due] is epoch milliseconds; [interval] is in days.
 */
@Immutable
data class Card(
    val id: Long,
    val course: String,
    val noteKey: String,
    val reverse: Boolean,
    val state: CardState = CardState.NEW,
    val due: Long = 0,
    val interval: Int = 0,
    /** Ease factor in permille: 2500 means each good review multiplies the interval by 2.5. */
    val ease: Int = Scheduler.START_EASE,
    val step: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val suspended: Boolean = false,
) {
    val isLearning get() = state == CardState.LEARNING || state == CardState.RELEARNING
    val isMature get() = state == CardState.REVIEW && interval >= 21
}

/**
 * Anki's scheduler (SM-2, as Anki has refined it): new cards go through short
 * learning steps, then come back after growing intervals that depend on how easy
 * each review was. Forgetting a card sends it back through relearning and makes
 * it come back sooner from then on.
 *
 * Days start at [dayStartHour] (4 am, like Anki), so studying after midnight still
 * counts as the evening before.
 */
class Scheduler(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val learnSteps: List<Int> = listOf(1, 10),
    private val relearnSteps: List<Int> = listOf(10),
    private val graduatingInterval: Int = 1,
    private val easyInterval: Int = 4,
    private val dayStartHour: Int = 4,
) {
    /** The study day [millis] falls in. */
    fun day(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).minusHours(dayStartHour.toLong()).toLocalDate()

    /** When study day [day] begins, in epoch milliseconds. */
    fun dayStart(day: LocalDate): Long =
        day.atStartOfDay(zone).plusHours(dayStartHour.toLong()).toInstant().toEpochMilli()

    /** The card after answering [rating] at [now]. */
    fun answer(card: Card, rating: Rating, now: Long): Card {
        val reps = card.reps + 1
        return when (card.state) {
            CardState.NEW, CardState.LEARNING -> learn(card.copy(reps = reps), rating, now, learnSteps, graduating = false)
            CardState.RELEARNING -> learn(card.copy(reps = reps), rating, now, relearnSteps, graduating = true)
            CardState.REVIEW -> review(card.copy(reps = reps), rating, now)
        }
    }

    /** How long until each answer would bring the card back, in milliseconds, for the buttons. */
    fun preview(card: Card, now: Long): Map<Rating, Long> =
        Rating.entries.associateWith { r ->
            val next = answer(card, r, now)
            max(0, next.due - now)
        }

    private fun learn(card: Card, rating: Rating, now: Long, steps: List<Int>, graduating: Boolean): Card {
        val learningState = if (graduating) CardState.RELEARNING else CardState.LEARNING
        fun at(minutes: Double) = now + (minutes * MINUTE).roundToLong()
        val step = if (card.state == CardState.NEW) 0 else card.step.coerceIn(0, steps.lastIndex)
        return when (rating) {
            Rating.AGAIN -> card.copy(state = learningState, step = 0, due = at(steps[0].toDouble()))
            Rating.HARD -> {
                // Halfway to the next step on the first step, otherwise repeat this one.
                val delay = if (step == 0 && steps.size > 1) (steps[0] + steps[1]) / 2.0 else steps[step] * if (steps.size == 1) 1.5 else 1.0
                card.copy(state = learningState, step = step, due = at(delay))
            }
            Rating.GOOD -> {
                val next = if (card.state == CardState.NEW) 0 else step + 1
                if (card.state == CardState.NEW && steps.size > 1) {
                    card.copy(state = learningState, step = 1, due = at(steps[1].toDouble()))
                } else if (next < steps.size && card.state != CardState.NEW) {
                    card.copy(state = learningState, step = next, due = at(steps[next].toDouble()))
                } else {
                    graduate(card, if (graduating) max(1, card.interval) else graduatingInterval, now)
                }
            }
            Rating.EASY -> graduate(card, if (graduating) max(1, card.interval) + 1 else easyInterval, now)
        }
    }

    private fun graduate(card: Card, interval: Int, now: Long) = card.copy(
        state = CardState.REVIEW,
        step = 0,
        interval = interval,
        due = dayStart(day(now).plusDays(interval.toLong())),
    )

    private fun review(card: Card, rating: Rating, now: Long): Card {
        val today = day(now)
        val late = max(0L, today.toEpochDay() - day(card.due).toEpochDay()).toDouble()
        val ivl = max(1, card.interval)
        val ease = card.ease / 1000.0
        if (rating == Rating.AGAIN) {
            return card.copy(
                state = CardState.RELEARNING,
                step = 0,
                lapses = card.lapses + 1,
                ease = max(MIN_EASE, card.ease - 200),
                interval = 1,
                due = now + relearnSteps[0] * MINUTE,
            )
        }
        val hard = max(ivl + 1, (ivl * 1.2).roundToInt())
        val good = max(hard + 1, ((ivl + late / 2) * ease).roundToInt())
        val easy = max(good + 1, ((ivl + late) * ease * 1.3).roundToInt())
        val (raw, newEase) = when (rating) {
            Rating.HARD -> hard to max(MIN_EASE, card.ease - 150)
            Rating.GOOD -> good to card.ease
            else -> easy to card.ease + 150
        }
        val interval = fuzz(raw, card.id + card.reps * 7919L).coerceAtMost(MAX_INTERVAL)
        return card.copy(interval = interval, ease = newEase, due = dayStart(today.plusDays(interval.toLong())))
    }

    /**
     * Spreads intervals a little (about 5%), so cards learned together don't all
     * come due on the same day forever. Seeded, so the button preview matches.
     */
    private fun fuzz(interval: Int, seed: Long): Int {
        if (interval < 3) return interval
        val range = max(1, (interval * 0.05).roundToInt())
        val r = java.util.Random(seed).nextInt(range * 2 + 1) - range
        return max(2, interval + r)
    }

    companion object {
        const val START_EASE = 2500
        const val MIN_EASE = 1300
        const val MAX_INTERVAL = 36500
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE

        /** "<1m", "10m", "3h", "4d", "2mo", "1.5y", like Anki's buttons. */
        fun formatDelay(millis: Long): String {
            val minutes = millis / MINUTE.toDouble()
            return when {
                minutes < 1 -> "<1m"
                minutes < 60 -> "${minutes.roundToInt()}m"
                minutes < 60 * 24 -> "${(minutes / 60).roundToInt()}h"
                minutes < 60 * 24 * 30 -> "${(minutes / (60 * 24)).roundToInt()}d"
                minutes < 60 * 24 * 365 -> trim(minutes / (60 * 24 * 30.0)) + "mo"
                else -> trim(minutes / (60 * 24 * 365.0)) + "y"
            }
        }

        private fun trim(v: Double): String {
            val r = (v * 10).roundToInt() / 10.0
            return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
        }
    }
}
