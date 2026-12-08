package com.ordelees.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** One food Gemini thinks is in the meal, for the whole portion eaten. */
data class GuessItem(
    val name: String,
    /** How much, in words: "1 cup", "2 slices". */
    val portion: String,
    val grams: Double?,
    val nutrients: Nutrients,
) {
    /** A food to log: one serving called [portion], with these nutrients. */
    fun toFood(stamp: Long, index: Int) = Food(
        source = Source.QUICK,
        ref = "ai-$stamp-$index",
        name = name.trim().ifEmpty { "Food" },
        nutrients = nutrients,
        perServing = portion.trim().ifEmpty { "serving" },
        servingGrams = grams?.takeIf { it > 0 },
    )
}

/** What Gemini made of a meal: the foods, and anything it wants to say about them. */
data class MealGuess(val items: List<GuessItem>, val note: String?, val model: String? = null)

/** A failure to show as is. */
class GeminiError(message: String) : IOException(message)

/**
 * Estimates a meal from a photo and/or a description with Google's Gemini API,
 * using the user's own API key. Call [estimate] from Dispatchers.IO.
 */
object Gemini {
    const val DEFAULT_MODEL = "gemini-flash-latest"
    const val KEY_PAGE = "https://aistudio.google.com/apikey"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"

    private val PROMPT = """
        You are a careful nutrition assistant for a calorie tracker. From the photo and/or the
        description, list each separate food and drink in the meal.
        - Use the amounts the person states. Otherwise estimate the portion from the photo
          (plates, cutlery and hands help with scale) or assume a typical single portion.
        - Give every number for the WHOLE portion of that item, not per 100 g.
        - name: short and plain, like "Scrambled eggs" or "Latte, whole milk". Include the brand
          only when it is stated or clearly visible.
        - portion: in everyday words, like "2 large eggs", "1 cup", "1 slice". grams: its weight.
        - Count cooking oil, butter, dressings and sauces you can see or that are stated, as
          their own items when they add real energy.
        - kcal and grams of protein, carbs, fat, fiber and sugar; sodium in mg.
        - note: one short sentence on anything uncertain that the person should check
          (a hidden ingredient, an unclear portion). Leave it empty when there's nothing to say.
        If there is no food or drink at all, return no items and say why in the note.
    """.trimIndent()

    /** The answer's shape in words, for when the request goes without a schema. */
    private val SHAPE = """
        Answer with JSON only, exactly like:
        {"items":[{"name":"","portion":"","grams":0,"kcal":0,"protein":0,"carbs":0,"fat":0,"fiber":0,"sugar":0,"sodium_mg":0}],"note":""}
    """.trimIndent()

    /** The request body for generateContent. */
    fun requestBody(description: String, jpeg: ByteArray?, strict: Boolean = true): String {
        val parts = JSONArray()
        if (jpeg != null) {
            parts.put(JSONObject().put("inline_data", JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", java.util.Base64.getEncoder().encodeToString(jpeg))))
        }
        val text = description.trim()
        parts.put(JSONObject().put("text", if (text.isEmpty()) "What is in this meal?" else "The meal: $text"))
        val config = JSONObject()
            .put("temperature", 0.2)
            .put("responseMimeType", "application/json")
        if (strict) config.put("responseSchema", schema())
        return JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", if (strict) PROMPT else PROMPT + "\n" + SHAPE))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
            .toString()
    }

    private fun schema(): JSONObject {
        fun t(type: String) = JSONObject().put("type", type)
        val item = JSONObject().put("type", "OBJECT").put("properties", JSONObject()
            .put("name", t("STRING"))
            .put("portion", t("STRING"))
            .put("grams", t("NUMBER"))
            .put("kcal", t("NUMBER"))
            .put("protein", t("NUMBER"))
            .put("carbs", t("NUMBER"))
            .put("fat", t("NUMBER"))
            .put("fiber", t("NUMBER"))
            .put("sugar", t("NUMBER"))
            .put("sodium_mg", t("NUMBER")))
            .put("required", JSONArray(listOf("name", "portion", "grams", "kcal", "protein", "carbs", "fat")))
            .put("propertyOrdering", JSONArray(listOf("name", "portion", "grams", "kcal", "protein", "carbs", "fat", "fiber", "sugar", "sodium_mg")))
        return JSONObject().put("type", "OBJECT").put("properties", JSONObject()
            .put("items", JSONObject().put("type", "ARRAY").put("items", item))
            .put("note", t("STRING")))
            .put("required", JSONArray(listOf("items")))
            .put("propertyOrdering", JSONArray(listOf("items", "note")))
    }

    /** Reads a generateContent response. */
    fun parse(response: String): MealGuess {
        val root = try { JSONObject(response) } catch (e: JSONException) { throw GeminiError("Gemini sent something unreadable") }
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
        if (candidate == null) {
            val blocked = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw GeminiError(if (blocked.isNotEmpty()) "Gemini declined this request ($blocked)" else "Gemini didn't answer")
        }
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val text = (0 until parts.length())
            .mapNotNull { parts.optJSONObject(it) }
            .filterNot { it.optBoolean("thought") }
            .joinToString("") { it.optString("text") }
            .trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        if (text.isEmpty()) {
            val reason = candidate.optString("finishReason")
            throw GeminiError(if (reason.isNotEmpty() && reason != "STOP") "Gemini stopped early ($reason)" else "Gemini didn't answer")
        }
        val o = try { JSONObject(text) } catch (e: JSONException) { throw GeminiError("Gemini's answer was cut off or unreadable. Try again.") }
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val it = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = it.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val protein = it.optNumber("protein")
            val carbs = it.optNumber("carbs")
            val fat = it.optNumber("fat")
            GuessItem(
                name = name,
                portion = it.optString("portion").trim().ifEmpty { "serving" },
                grams = it.optNumber("grams")?.takeIf { g -> g > 0 },
                nutrients = Nutrients(
                    kcal = (it.optNumber("kcal") ?: Nutrients.kcalFromMacros(protein, carbs, fat) ?: 0.0).coerceAtLeast(0.0),
                    protein = protein, carbs = carbs, fat = fat,
                    fiber = it.optNumber("fiber"), sugar = it.optNumber("sugar"), sodium = it.optNumber("sodium_mg"),
                ),
            )
        }
        return MealGuess(items, o.optString("note").trim().takeIf { it.isNotEmpty() && it != "null" })
    }

    /** A plain message for an error from the API. */
    fun errorMessage(e: Throwable): String = when (e) {
        is GeminiError -> e.message ?: "Gemini failed"
        is HttpError -> {
            val detail = runCatching { JSONObject(e.body).getJSONObject("error") }.getOrNull()
            val msg = detail?.optString("message").orEmpty()
            when {
                msg.contains("API key", ignoreCase = true) || e.code == 401 || e.code == 403 ->
                    "Gemini didn't accept the API key. Check it in Settings."
                e.code == 429 -> "Gemini's free limit is used up for now. Try again in a minute."
                e.code == 404 -> "Gemini doesn't know that model. Check it in Settings."
                e.code >= 500 && msg.isNotEmpty() -> "Gemini couldn't answer (${e.code}): ${msg.take(160)}"
                e.code >= 500 -> "Gemini couldn't answer (HTTP ${e.code}). Try again in a moment."
                msg.isNotEmpty() -> "Gemini: ${msg.take(160)}"
                else -> "Gemini failed (HTTP ${e.code})"
            }
        }
        is java.net.UnknownHostException, is java.net.ConnectException -> "Couldn't reach Gemini. Check your connection."
        is java.net.SocketTimeoutException -> "Gemini took too long. Try again."
        else -> "Couldn't reach Gemini (${e.message ?: e.javaClass.simpleName})"
    }

    /**
     * Asks Gemini about the meal. Blocking. When Google answers with a server error (an
     * overloaded or broken model), it tries again once, then without the answer schema, then
     * with up to two other Flash models that the key can use.
     */
    fun estimate(key: String, model: String, description: String, jpeg: ByteArray?): MealGuess {
        val chosen = model.trim().ifEmpty { DEFAULT_MODEL }.removePrefix("models/")
        val k = key.trim()
        var last: Throwable? = null
        fun attempt(m: String, strict: Boolean): MealGuess? = try {
            parse(ask(k, m, description, jpeg, strict)).copy(model = m)
        } catch (e: HttpError) {
            if (!retryable(e)) throw e
            last = e
            null
        }
        attempt(chosen, strict = true)?.let { return it }
        Thread.sleep(1_500)
        attempt(chosen, strict = true)?.let { return it }
        attempt(chosen, strict = false)?.let { return it }
        val others = runCatching { fallbacks(listModels(k), chosen) }.getOrDefault(emptyList())
        for (m in others.take(2)) attempt(m, strict = true)?.let { guess ->
            val why = "Answered by $m because $chosen wasn't answering."
            return guess.copy(note = listOfNotNull(guess.note, why).joinToString(" "))
        }
        throw last ?: GeminiError("Gemini didn't answer")
    }

    /** Server errors, and a model that has gone away: worth trying another way. */
    private fun retryable(e: HttpError) = e.code >= 500 || e.code == 404

    private fun ask(key: String, model: String, description: String, jpeg: ByteArray?, strict: Boolean): String =
        Http.postJson(
            BASE + model + ":generateContent",
            requestBody(description, jpeg, strict),
            mapOf("x-goog-api-key" to key),
            timeoutMs = 90_000,
        )

    /** The models this key can call generateContent on. */
    private fun listModels(key: String): List<String> {
        val o = JSONObject(Http.get(BASE.removeSuffix("/") + "?pageSize=200", mapOf("x-goog-api-key" to key)))
        val arr = o.optJSONArray("models") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filter { m ->
                val ways = m.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                (0 until ways.length()).any { ways.optString(it) == "generateContent" }
            }
            .map { it.optString("name").removePrefix("models/") }
    }

    /**
     * Other Flash models to try, best first: stable before preview, newer before older,
     * full Flash before Flash-Lite. Leaves out [chosen] and models not meant for text answers.
     */
    fun fallbacks(available: List<String>, chosen: String): List<String> {
        val skip = listOf("image", "tts", "audio", "live", "embedding", "thinking", "exp", "robotics", "computer")
        fun version(name: String) = Regex("""gemini-(\d+(?:\.\d+)?)""").find(name)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        return available
            .filter { it != chosen && it.startsWith("gemini-") && "flash" in it && skip.none { s -> s in it } }
            .distinct()
            .sortedWith(
                compareBy<String> { "preview" in it }
                    .thenByDescending { version(it) }
                    .thenBy { "lite" in it }
                    .thenBy { "latest" in it }
                    .thenBy { it.length },
            )
    }
}
