package com.ordelees.app.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** An activity from Strava, ready to go in the diary. */
data class StravaActivity(val id: Long, val day: Long, val name: String, val kcal: Double, val minutes: Int)

/**
 * Strava, through the user's own API application (strava.com/settings/api), since
 * Strava only lets a new application's owner connect to it. Its "Authorization
 * Callback Domain" must be "localhost".
 */
object Strava {
    const val REDIRECT = "ordelees://localhost/strava"
    private const val API = "https://www.strava.com/api/v3"

    fun authorizeUri(clientId: String): Uri = Uri.parse("https://www.strava.com/oauth/mobile/authorize").buildUpon()
        .appendQueryParameter("client_id", clientId.trim())
        .appendQueryParameter("redirect_uri", REDIRECT)
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("approval_prompt", "auto")
        .appendQueryParameter("scope", "activity:read_all")
        .build()

    /** Swaps the code from the redirect for tokens. */
    fun exchange(account: StravaAccount, code: String): StravaAccount {
        val o = JSONObject(
            Http.postForm(
                "https://www.strava.com/oauth/token",
                mapOf(
                    "client_id" to account.clientId.trim(), "client_secret" to account.clientSecret.trim(),
                    "code" to code, "grant_type" to "authorization_code",
                ),
            ),
        )
        val athlete = o.optJSONObject("athlete")
        val name = listOf(athlete?.optString("firstname"), athlete?.optString("lastname"))
            .filter { !it.isNullOrBlank() }.joinToString(" ")
        return tokens(account, o).copy(athlete = name.ifEmpty { "your account" })
    }

    private fun tokens(account: StravaAccount, o: JSONObject) = account.copy(
        accessToken = o.getString("access_token"),
        refreshToken = o.optString("refresh_token", account.refreshToken),
        expiresAt = o.optLong("expires_at", 0),
    )

    /** A fresh access token, refreshed if it expires within the hour. */
    fun fresh(account: StravaAccount, nowSec: Long = System.currentTimeMillis() / 1000): StravaAccount {
        if (account.accessToken.isNotEmpty() && account.expiresAt > nowSec + 3600) return account
        val o = JSONObject(
            Http.postForm(
                "https://www.strava.com/oauth/token",
                mapOf(
                    "client_id" to account.clientId.trim(), "client_secret" to account.clientSecret.trim(),
                    "refresh_token" to account.refreshToken, "grant_type" to "refresh_token",
                ),
            ),
        )
        return tokens(account, o)
    }

    /** Activities started after [afterSec] (epoch seconds), newest last. */
    fun activities(account: StravaAccount, afterSec: Long, known: Set<Long>, weightKg: Double): List<StravaActivity> {
        val auth = mapOf("Authorization" to "Bearer ${account.accessToken}")
        val out = mutableListOf<StravaActivity>()
        var page = 1
        while (page <= 5) {
            val a = JSONArray(Http.get("$API/athlete/activities?after=$afterSec&per_page=100&page=$page", auth))
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i)
                val id = s.getLong("id")
                if (id in known) continue
                // The summary has no calories; the detailed activity does.
                val calories = runCatching { JSONObject(Http.get("$API/activities/$id", auth)).optNumber("calories") }.getOrNull()
                out += activity(s, calories, weightKg) ?: continue
            }
            if (a.length() < 100) break
            page++
        }
        return out
    }

    /** One activity from Strava's JSON, its calories from Strava, or worked out if missing. */
    fun activity(s: JSONObject, calories: Double?, weightKg: Double): StravaActivity? {
        val start = s.optString("start_date_local").ifEmpty { return null }
        val day = runCatching { LocalDateTime.parse(start.removeSuffix("Z"), DateTimeFormatter.ISO_LOCAL_DATE_TIME).toLocalDate().toEpochDay() }
            .getOrNull() ?: return null
        val seconds = s.optInt("moving_time", s.optInt("elapsed_time", 0))
        val type = s.optString("sport_type").ifEmpty { s.optString("type") }
        val kcal = calories?.takeIf { it > 0 }
            ?: s.optNumber("kilojoules")?.takeIf { it > 0 } // about 1 kcal burned per kJ of work, on a bike
            ?: estimate(type, seconds, weightKg)
        return StravaActivity(
            id = s.getLong("id"),
            day = day,
            name = s.optString("name").ifBlank { type.ifBlank { "Activity" } },
            kcal = kcal,
            minutes = (seconds / 60.0).roundToInt(),
        )
    }

    /** Calories from typical METs for the sport, when Strava has none. */
    fun estimate(type: String, seconds: Int, weightKg: Double): Double {
        val met = when {
            type.contains("Run") -> 9.8
            type.contains("Ride") -> 7.5
            type.contains("Swim") -> 8.0
            type.contains("Walk") -> 3.5
            type.contains("Hike") -> 6.0
            type.contains("Row") -> 7.0
            type.contains("Ski") -> 7.0
            type.contains("Yoga") -> 2.5
            type.contains("WeightTraining") || type.contains("Crossfit") -> 5.0
            else -> 5.0
        }
        return met * weightKg * seconds / 3600.0
    }
}
