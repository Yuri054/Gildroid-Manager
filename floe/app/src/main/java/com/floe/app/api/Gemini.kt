package com.floe.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Gemini said no, or said something Floe couldn't read; [message] is fit to show. */
class GeminiException(message: String) : IOException(message)

/** Google's Gemini API, called with the user's own key. */
object Gemini {
    const val DEFAULT_MODEL = "gemini-3.8-flash"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

    /** The body of a generateContent call that answers in JSON shaped like [schema]. */
    fun request(system: String, prompt: String, schema: JSONObject): JSONObject = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("responseSchema", schema))

    /** The text of the first answer in a generateContent response, or why there isn't one. */
    fun replyText(body: String): String {
        val o = try { JSONObject(body) } catch (e: JSONException) { throw GeminiException("Gemini sent something Floe couldn't read.") }
        o.optJSONObject("error")?.let { throw GeminiException(it.optString("message").ifEmpty { "Gemini returned an error." }) }
        val block = o.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        if (block.isNotEmpty()) throw GeminiException("Gemini wouldn't answer that ($block). Try describing it another way.")
        val candidate = o.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw GeminiException("Gemini didn't answer. Try again.")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (!p.optBoolean("thought")) append(p.optString("text"))
            }
        }
        if (text.isBlank()) {
            val reason = candidate.optString("finishReason")
            throw GeminiException(
                when (reason) {
                    "SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST" -> "Gemini wouldn't answer that. Try describing it another way."
                    "MAX_TOKENS" -> "Gemini ran out of room. Ask for fewer songs."
                    else -> "Gemini's answer was empty${if (reason.isNotEmpty()) " ($reason)" else ""}. Try again."
                },
            )
        }
        return text
    }

    /** A friendly line for an HTTP error from the API. */
    fun errorMessage(code: Int, body: String): String {
        val detail = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrNull().orEmpty()
        return when {
            code == 400 && detail.contains("API key", ignoreCase = true) -> "Gemini didn't accept the API key. Check it in Settings."
            code == 401 || code == 403 -> "Gemini didn't accept the API key. Check it in Settings."
            code == 404 -> "Gemini doesn't know that model. Pick another in Settings."
            code == 429 -> "Gemini's limit for your key is used up for now. Wait a minute and try again."
            code >= 500 -> "Gemini is having trouble. Try again in a moment."
            detail.isNotEmpty() -> detail
            else -> "Gemini answered with error $code."
        }
    }

    /** Asks [model] and returns its JSON answer as text. */
    suspend fun generate(key: String, model: String, request: JSONObject): String = withContext(Dispatchers.IO) {
        replyText(http("$BASE/models/${model.removePrefix("models/")}:generateContent", key, request.toString()))
    }

    /** The models this key can use to write answers, newest-looking first. */
    suspend fun models(key: String): List<String> = withContext(Dispatchers.IO) {
        val names = mutableListOf<String>()
        var page: String? = null
        do {
            val o = JSONObject(http("$BASE/models?pageSize=200" + (page?.let { "&pageToken=$it" } ?: ""), key, null))
            val list = o.optJSONArray("models") ?: JSONArray()
            for (i in 0 until list.length()) {
                val m = list.optJSONObject(i) ?: continue
                val methods = m.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                val name = m.optString("name").removePrefix("models/")
                if ("generateContent" in methods && name.startsWith("gemini") && !name.contains("embedding") &&
                    !name.contains("tts") && !name.contains("image") && !name.contains("live")
                ) names += name
            }
            page = o.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        names.sortedDescending()
    }

    private fun http(address: String, key: String, body: String?): String {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 120_000
        conn.setRequestProperty("x-goog-api-key", key)
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw GeminiException(errorMessage(code, text))
            return text
        } catch (e: UnknownHostException) {
            throw GeminiException("Can't reach Gemini. Check your connection.")
        } catch (e: SocketTimeoutException) {
            throw GeminiException("Gemini took too long to answer. Try again, or ask for fewer songs.")
        } finally {
            conn.disconnect()
        }
    }
}
