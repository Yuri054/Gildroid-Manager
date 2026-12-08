package com.ordelees.app.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Energy and macros. Grams, except kcal and sodium (mg). Null means unknown. */
data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val fiber: Double? = null,
    val sugar: Double? = null,
    val sodium: Double? = null,
) {
    operator fun times(f: Double) = Nutrients(
        kcal * f, protein?.times(f), carbs?.times(f), fat?.times(f),
        fiber?.times(f), sugar?.times(f), sodium?.times(f),
    )

    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, add(protein, o.protein), add(carbs, o.carbs), add(fat, o.fat),
        add(fiber, o.fiber), add(sugar, o.sugar), add(sodium, o.sodium),
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("kcal", kcal)
        protein?.let { put("protein", it) }
        carbs?.let { put("carbs", it) }
        fat?.let { put("fat", it) }
        fiber?.let { put("fiber", it) }
        sugar?.let { put("sugar", it) }
        sodium?.let { put("sodium", it) }
    }

    companion object {
        val ZERO = Nutrients(0.0, 0.0, 0.0, 0.0)

        private fun add(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)

        fun fromJson(o: JSONObject) = Nutrients(
            kcal = o.optDouble("kcal", 0.0),
            protein = o.optNumber("protein"),
            carbs = o.optNumber("carbs"),
            fat = o.optNumber("fat"),
            fiber = o.optNumber("fiber"),
            sugar = o.optNumber("sugar"),
            sodium = o.optNumber("sodium"),
        )

        /** Energy from macros: 4 kcal/g protein and carbs, 9 kcal/g fat. */
        fun kcalFromMacros(protein: Double?, carbs: Double?, fat: Double?): Double? =
            if (protein == null && carbs == null && fat == null) null
            else 4 * (protein ?: 0.0) + 4 * (carbs ?: 0.0) + 9 * (fat ?: 0.0)
    }
}

internal fun JSONObject.optNumber(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

/** Where a food came from. */
enum class Source(val label: String) {
    USDA("USDA"),
    OFF("Open Food Facts"),
    CUSTOM("My food"),
    QUICK("Quick add"),
}

/** A way to measure a food: [factor] is how many of the food's base amounts one unit is. */
data class Measure(val label: String, val factor: Double)

/**
 * A food. Its [nutrients] are for one base amount: 100 g (or 100 ml) when [perServing]
 * is null, otherwise one serving called [perServing], which weighs [servingGrams] if known.
 */
data class Food(
    val source: Source,
    /** Stable id within its source: USDA row, barcode, or local id. */
    val ref: String,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val nutrients: Nutrients,
    val perServing: String? = null,
    val servingGrams: Double? = null,
    /** Household measures with their weight in grams, like "1 cup, sliced" = 150. */
    val portions: List<Pair<String, Double>> = emptyList(),
    /** Local id in the foods table, for foods the user made or saved. */
    val localId: Long = 0,
) {
    val key: String get() = "${source.name}:$ref"

    /** All the ways to measure this food, the most natural first. */
    fun measures(liquid: Boolean = isLiquid()): List<Measure> {
        val g = if (liquid) "ml" else "g"
        val out = mutableListOf<Measure>()
        if (perServing != null) {
            out += Measure(perServing, 1.0)
            servingGrams?.takeIf { it > 0 }?.let { grams ->
                out += Measure(g, 1 / grams)
                if (!liquid) out += Measure("oz", OZ / grams)
            }
        } else {
            out += Measure(g, 0.01)
            portions.forEach { (label, grams) -> out += Measure(label, grams / 100) }
            if (!liquid) out += Measure("oz", OZ / 100)
        }
        return out.distinctBy { it.label }
    }

    /** The measure to offer first and how many of it. */
    fun defaultAmount(): Pair<Measure, Double> {
        val ms = measures()
        if (perServing != null) return ms.first() to 1.0
        val portion = if (source == Source.USDA) {
            DEFAULTS.firstNotNullOfOrNull { r -> portions.firstOrNull { r.containsMatchIn(it.first) } }
        } else {
            portions.firstOrNull()
        }
        val m = portion?.let { p -> ms.firstOrNull { it.label == p.first } }
        return if (m != null) m to 1.0 else ms.first() to 100.0
    }

    fun isLiquid(): Boolean = perServing == null && portions.isEmpty() && LIQUID.containsMatchIn(name) && source == Source.OFF

    fun toJson(): JSONObject = JSONObject().apply {
        put("source", source.name)
        put("ref", ref)
        put("name", name)
        brand?.let { put("brand", it) }
        barcode?.let { put("barcode", it) }
        put("n", nutrients.toJson())
        perServing?.let { put("perServing", it) }
        servingGrams?.let { put("servingGrams", it) }
        if (portions.isNotEmpty()) {
            put("portions", JSONArray().apply { portions.forEach { put(JSONArray().put(it.first).put(it.second)) } })
        }
        if (localId != 0L) put("localId", localId)
    }

    companion object {
        const val OZ = 28.349523125
        /** USDA portions to offer first, in order; otherwise 100 g. */
        private val DEFAULTS = listOf(
            Regex("""\bmedium\b"""), Regex("""^typical portion$"""), Regex("""\bserving\b"""),
            Regex("""\b(any size|piece|1 large|1 egg)\b"""),
        )
        private val LIQUID = Regex("""\b(drink|juice|milk|soda|cola|water|beer|wine|smoothie|lemonade)\b""", RegexOption.IGNORE_CASE)

        fun fromJson(o: JSONObject): Food {
            val portions = o.optJSONArray("portions")?.let { a ->
                (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getDouble(1) } }
            } ?: emptyList()
            return Food(
                source = runCatching { Source.valueOf(o.getString("source")) }.getOrDefault(Source.CUSTOM),
                ref = o.optString("ref"),
                name = o.optString("name"),
                brand = o.optString("brand").ifEmpty { null },
                barcode = o.optString("barcode").ifEmpty { null },
                nutrients = Nutrients.fromJson(o.getJSONObject("n")),
                perServing = o.optString("perServing").ifEmpty { null },
                servingGrams = o.optNumber("servingGrams"),
                portions = portions,
                localId = o.optLong("localId", 0),
            )
        }

        /** One line of the bundled USDA list (see tools/usda_to_tsv.py). */
        fun fromUsdaLine(id: Long, line: String): Food? {
            val c = line.split('\t')
            if (c.size < 10) return null
            fun d(i: Int) = c[i].toDoubleOrNull()
            return Food(
                source = Source.USDA,
                ref = id.toString(),
                name = c[1],
                nutrients = Nutrients(d(2) ?: return null, d(3), d(4), d(5), d(6), d(7), d(8)),
                portions = c[9].split('|').mapNotNull { p ->
                    val i = p.lastIndexOf('=')
                    if (i <= 0) null else p.substring(i + 1).toDoubleOrNull()?.let { p.substring(0, i) to it }
                },
            )
        }
    }
}

/** One thing eaten: a food, how much of it, and what that adds up to. */
data class Entry(
    val id: Long,
    val day: Long,
    val meal: Meal,
    val food: Food,
    val amount: Double,
    val unit: String,
    val nutrients: Nutrients,
)

enum class Meal(val label: String) { BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner"), SNACKS("Snacks") }

data class Exercise(
    val id: Long,
    val day: Long,
    val name: String,
    val kcal: Double,
    val minutes: Int?,
    /** Strava activity id, for activities synced from Strava. */
    val stravaId: Long? = null,
)

data class Weight(val day: Long, val kg: Double)

/** "100 g", "1 medium", "2 × 1 medium": an amount and its unit, for lists. */
fun amountText(amount: Double, unit: String): String = when {
    unit.firstOrNull()?.isDigit() == true -> if (amount == 1.0) unit else "${fmt(amount)} × $unit"
    else -> "${fmt(amount)} $unit"
}

/** A number for display: no decimals from 10 up, one below. */
fun fmt(v: Double): String = when {
    v >= 10 || v == v.roundToInt().toDouble() -> v.roundToInt().toString()
    else -> "%.1f".format(v)
}

/** An amount the user typed: "1.5", "1,5", "1/2" or "1 1/2". */
fun parseAmount(text: String): Double? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    t.toDoubleOrNull()?.let { return it.takeIf { v -> v >= 0 && v.isFinite() } }
    val m = Regex("""^(?:(\d+)\s+)?(\d+)\s*/\s*(\d+)$""").find(t) ?: return null
    val whole = m.groupValues[1].toIntOrNull() ?: 0
    val den = m.groupValues[3].toDouble()
    if (den == 0.0) return null
    return whole + m.groupValues[2].toDouble() / den
}
