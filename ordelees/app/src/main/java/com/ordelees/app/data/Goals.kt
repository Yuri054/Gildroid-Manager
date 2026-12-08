package com.ordelees.app.data

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class Sex(val label: String) { FEMALE("Female"), MALE("Male") }

enum class Activity(val label: String, val detail: String, val factor: Double) {
    SEDENTARY("Sedentary", "Desk job, little exercise", 1.2),
    LIGHT("Lightly active", "On your feet some, or exercise 1–3 days a week", 1.375),
    MODERATE("Active", "Exercise 3–5 days a week", 1.55),
    VERY("Very active", "Hard exercise 6–7 days a week", 1.725),
}

/** What the diary counts from exercise: none, half or all of the calories burned. */
enum class ExerciseCredit(val label: String, val share: Double) {
    NONE("Don't add", 0.0), HALF("Add half", 0.5), ALL("Add all", 1.0),
}

/** How the day's calories split between protein, carbs and fat, in percent. */
data class MacroSplit(val protein: Int, val carbs: Int, val fat: Int) {
    val valid get() = protein >= 0 && carbs >= 0 && fat >= 0 && protein + carbs + fat == 100

    /** Grams of each for [kcal]: 4 kcal/g protein and carbs, 9 kcal/g fat. */
    fun grams(kcal: Int) = Triple(
        (kcal * protein / 100.0 / 4).roundToInt(),
        (kcal * carbs / 100.0 / 4).roundToInt(),
        (kcal * fat / 100.0 / 9).roundToInt(),
    )

    companion object {
        val presets = listOf(
            "Balanced" to MacroSplit(25, 45, 30),
            "High protein" to MacroSplit(35, 35, 30),
            "Low carb" to MacroSplit(30, 20, 50),
        )
    }
}

data class Profile(
    val sex: Sex = Sex.FEMALE,
    val birthYear: Int = 1990,
    val heightCm: Double = 170.0,
    val activity: Activity = Activity.LIGHT,
)

/** Calorie arithmetic. A kilogram of body fat is about 7700 kcal. */
object Goals {
    const val KCAL_PER_KG = 7700.0

    /** Rates offered, in kg a week. Negative loses weight. */
    val rates = listOf(-1.0, -0.75, -0.5, -0.25, 0.0, 0.25, 0.5)

    /** Resting energy (Mifflin–St Jeor). */
    fun bmr(profile: Profile, kg: Double, today: LocalDate = LocalDate.now()): Double {
        val age = (today.year - profile.birthYear).coerceIn(10, 110)
        val base = 10 * kg + 6.25 * profile.heightCm - 5 * age
        return base + if (profile.sex == Sex.MALE) 5 else -161
    }

    /** What keeps the weight steady at this activity level. */
    fun maintenance(profile: Profile, kg: Double, today: LocalDate = LocalDate.now()): Int =
        (bmr(profile, kg, today) * profile.activity.factor).roundToInt()

    /** The lowest goal Ordelees suggests on its own; going lower needs a manual goal. */
    fun floor(profile: Profile) = if (profile.sex == Sex.MALE) 1500 else 1200

    /** Daily calories to change weight by [kgPerWeek], rounded to 10. */
    fun dailyGoal(profile: Profile, kg: Double, kgPerWeek: Double, today: LocalDate = LocalDate.now()): Int {
        val raw = maintenance(profile, kg, today) + kgPerWeek * KCAL_PER_KG / 7
        return ((raw / 10).roundToInt() * 10).coerceAtLeast(floor(profile))
    }

    /**
     * When the goal weight would be reached at [dailyKcal] a day, or null if never
     * (the goal is maintenance, or the calories point the other way).
     */
    fun eta(profile: Profile, kg: Double, goalKg: Double, dailyKcal: Int, today: LocalDate = LocalDate.now()): LocalDate? {
        val diff = goalKg - kg
        if (kotlin.math.abs(diff) < 0.1) return today
        val perDay = (dailyKcal - maintenance(profile, kg, today)) / KCAL_PER_KG
        if (perDay == 0.0 || (perDay > 0) != (diff > 0)) return null
        val days = ceil(diff / perDay).toLong()
        return if (days > 3650) null else today.plusDays(days)
    }
}

/** A smoothed weight: each day moves 10 % of the way to the scale, like a moving average without its lag. */
object Trend {
    const val ALPHA = 0.1

    /** The trend value on each day that has a weight. */
    fun of(weights: List<Weight>): List<Weight> {
        if (weights.isEmpty()) return emptyList()
        val sorted = weights.sortedBy { it.day }
        var t = sorted.first().kg
        var lastDay = sorted.first().day
        return sorted.map { w ->
            // Skipped days still count: the trend keeps moving towards the last weight.
            val gap = (w.day - lastDay).coerceIn(1, 30).toInt()
            if (w !== sorted.first()) repeat(gap) { t += ALPHA * (w.kg - t) }
            lastDay = w.day
            Weight(w.day, t)
        }
    }
}

/** Weight units. */
enum class WeightUnit(val label: String, val perKg: Double) {
    KG("kg", 1.0), LB("lb", 2.2046226218), ST("st", 0.1574730444);

    fun show(kg: Double, decimals: Int = 1): String = "%.${decimals}f".format(kg * perKg) + " " + label
    fun from(value: Double) = value / perKg
}

enum class HeightUnit { CM, FT_IN }

/** The rate to aim for now: none once the goal weight is reached. */
fun GoalSettings.effectiveRate(kg: Double): Double {
    val goal = goalKg ?: return rate
    return when {
        rate < 0 && kg <= goal -> 0.0
        rate > 0 && kg >= goal -> 0.0
        else -> rate
    }
}

/** Calories a day: set by hand, or worked out from the profile and the latest weight. */
fun GoalSettings.dailyKcal(kg: Double?): Int =
    manualKcal ?: if (kg != null && set) Goals.dailyGoal(profile, kg, effectiveRate(kg)) else 2000
