package com.ordelees.app.data

import com.ordelees.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** HTTP status that wasn't 2xx, with the body for the message. */
class HttpError(val code: Int, val body: String) : IOException("HTTP $code")

/** Small blocking HTTP helpers; call from Dispatchers.IO. */
object Http {
    /** A generic client name; nothing about the user goes in it. */
    val userAgent = "Ordelees/${BuildConfig.VERSION_NAME} (Android; Gildroid)"

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 12_000): String =
        request("GET", url, null, headers, timeoutMs)

    fun postForm(url: String, form: Map<String, String>, timeoutMs: Int = 15_000): String =
        request(
            "POST", url, encode(form),
            mapOf("Content-Type" to "application/x-www-form-urlencoded"), timeoutMs,
        )

    fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15_000): String =
        request("POST", url, json, headers + ("Content-Type" to "application/json; charset=utf-8"), timeoutMs)

    fun encode(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) -> "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}" }

    private fun request(method: String, url: String, body: String?, headers: Map<String, String>, timeoutMs: Int): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", userAgent)
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpError(code, text.take(500))
            return text
        } finally {
            c.disconnect()
        }
    }
}
