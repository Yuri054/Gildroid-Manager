package com.gildroid.home.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** The weather now, as the home screen shows it. */
@Immutable
data class WeatherNow(
    val temperature: Int,
    val fahrenheit: Boolean,
    /** WMO weather code, as Open-Meteo gives it. */
    val code: Int,
    val isDay: Boolean,
    val time: Long,
) {
    val kind: WeatherKind get() = WeatherKind.of(code, isDay)
    val text: String get() = "$temperature°" + if (fahrenheit) "F" else "C"
}

enum class WeatherKind(val label: String) {
    CLEAR_DAY("Clear"),
    CLEAR_NIGHT("Clear"),
    PARTLY_DAY("Partly cloudy"),
    PARTLY_NIGHT("Partly cloudy"),
    CLOUDY("Cloudy"),
    FOG("Fog"),
    DRIZZLE("Drizzle"),
    RAIN("Rain"),
    SNOW("Snow"),
    STORM("Thunderstorm");

    companion object {
        /** WMO weather interpretation codes (WW), grouped the way people talk about the weather. */
        fun of(code: Int, isDay: Boolean): WeatherKind = when (code) {
            0 -> if (isDay) CLEAR_DAY else CLEAR_NIGHT
            1, 2 -> if (isDay) PARTLY_DAY else PARTLY_NIGHT
            3 -> CLOUDY
            45, 48 -> FOG
            in 51..57 -> DRIZZLE
            in 61..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> STORM
            else -> CLOUDY
        }
    }
}

/** Why there's no weather to show. */
enum class WeatherProblem { NEEDS_PERMISSION, NEEDS_PLACE, NO_LOCATION, OFFLINE }

/**
 * The current weather from Open-Meteo (free, no account), for where you are or a
 * place you choose. Fetched at most every half hour, and kept so it shows at once.
 * Where you are is only ever sent rounded to about a kilometre.
 */
class Weather(context: Context, private val settings: Settings) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private val _now = MutableStateFlow(readCached())
    val now: StateFlow<WeatherNow?> = _now.asStateFlow()

    private val _problem = MutableStateFlow<WeatherProblem?>(null)
    val problem: StateFlow<WeatherProblem?> = _problem.asStateFlow()

    private fun readCached(): WeatherNow? {
        if (!prefs.contains("time")) return null
        return WeatherNow(
            temperature = prefs.getInt("temperature", 0),
            fahrenheit = prefs.getBoolean("fahrenheit", false),
            code = prefs.getInt("code", 0),
            isDay = prefs.getBoolean("day", true),
            time = prefs.getLong("time", 0),
        )
    }

    fun hasPermission(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Which unit to show, from the setting or the phone's region. */
    fun fahrenheit(): Boolean = when (settings.tempUnit.value) {
        TempUnit.FAHRENHEIT -> true
        TempUnit.CELSIUS -> false
        TempUnit.AUTO -> Locale.getDefault().country in FAHRENHEIT_COUNTRIES
    }

    /** Fetches the weather if what's shown is older than half an hour (or for anything else, with [force]). */
    suspend fun refresh(force: Boolean = false) = lock.withLock {
        val source = settings.weather.value
        if (source == WeatherSource.OFF) return@withLock
        val f = fahrenheit()
        val cached = _now.value
        val fresh = cached != null && cached.fahrenheit == f && System.currentTimeMillis() - cached.time < MAX_AGE
        if (fresh && !force && _problem.value == null) return@withLock

        val where: Pair<Double, Double> = when (source) {
            WeatherSource.CITY -> settings.place.value?.let { it.latitude to it.longitude }
                ?: return@withLock fail(WeatherProblem.NEEDS_PLACE)
            else -> {
                if (!hasPermission()) return@withLock fail(WeatherProblem.NEEDS_PERMISSION)
                locate() ?: lastPlace() ?: return@withLock fail(WeatherProblem.NO_LOCATION)
            }
        }
        val got = withContext(Dispatchers.IO) { runCatching { fetch(where.first, where.second, f) }.getOrNull() }
        if (got == null) {
            // Keep showing the last weather for a while; say it's missing after that.
            if (cached == null || System.currentTimeMillis() - cached.time > STALE) {
                _now.value = null
                _problem.value = WeatherProblem.OFFLINE
            }
            return@withLock
        }
        _now.value = got
        _problem.value = null
        prefs.edit()
            .putInt("temperature", got.temperature)
            .putBoolean("fahrenheit", got.fahrenheit)
            .putInt("code", got.code)
            .putBoolean("day", got.isDay)
            .putLong("time", got.time)
            .apply()
    }

    /** Forgets the shown weather, after the place or unit changed. */
    fun clear() {
        _now.value = null
        _problem.value = null
        prefs.edit().clear().apply()
    }

    private fun fail(problem: WeatherProblem) {
        _now.value = null
        _problem.value = problem
    }

    private fun lastPlace(): Pair<Double, Double>? {
        val lat = prefs.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString("lon", null)?.toDoubleOrNull() ?: return null
        return lat to lon
    }

    /** Roughly where the phone is: the newest known location, or one fresh fix. */
    @SuppressLint("MissingPermission")
    private suspend fun locate(): Pair<Double, Double>? {
        val manager = appContext.getSystemService(LocationManager::class.java) ?: return null
        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        val location = known?.takeIf { System.currentTimeMillis() - it.time < 3 * 60 * 60_000L }
            ?: withTimeoutOrNull(20_000) { firstFix(manager, providers) }
            ?: known
            ?: return null
        val lat = round(location.latitude)
        val lon = round(location.longitude)
        prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
        return lat to lon
    }

    /** Asks every location source at once and takes the first answer (some never answer). */
    private suspend fun firstFix(manager: LocationManager, providers: List<String>): Location? = coroutineScope {
        val sources = listOf(LocationManager.NETWORK_PROVIDER, "fused", LocationManager.GPS_PROVIDER).filter { it in providers }
        if (sources.isEmpty()) return@coroutineScope null
        val answers = Channel<Location?>(sources.size)
        val jobs = sources.map { p -> launch { answers.send(fix(manager, p)) } }
        var found: Location? = null
        var heard = 0
        while (found == null && heard < sources.size) {
            found = answers.receive()
            heard++
        }
        jobs.forEach { it.cancel() }
        found
    }

    @SuppressLint("MissingPermission")
    private suspend fun fix(manager: LocationManager, provider: String): Location? {
        return suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    manager.getCurrentLocation(provider, cancel, appContext.mainExecutor) { if (cont.isActive) cont.resume(it) }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }

                    @Deprecated("Needed before API 29")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }
                cont.invokeOnCancellation { manager.removeUpdates(listener) }
                runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }
                    .onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }

    private fun fetch(lat: Double, lon: Double, fahrenheit: Boolean): WeatherNow {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day&timezone=auto" +
            if (fahrenheit) "&temperature_unit=fahrenheit" else ""
        val current = JSONObject(get(url)).getJSONObject("current")
        return WeatherNow(
            temperature = current.getDouble("temperature_2m").roundToInt(),
            fahrenheit = fahrenheit,
            code = current.getInt("weather_code"),
            isDay = current.optInt("is_day", 1) == 1,
            time = System.currentTimeMillis(),
        )
    }

    /** Places matching [query], for choosing one in settings. */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=6&format=json&language=" +
            Locale.getDefault().language + "&name=" + URLEncoder.encode(query.trim(), "UTF-8")
        val results = JSONObject(get(url)).optJSONArray("results") ?: return@withContext emptyList()
        (0 until results.length()).map { i ->
            val r = results.getJSONObject(i)
            val name = listOf(r.optString("name"), r.optString("admin1"), r.optString("country"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            Place(name, r.getDouble("latitude"), r.getDouble("longitude"))
        }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "GildroidHome")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val MAX_AGE = 30 * 60_000L
        private const val STALE = 6 * 60 * 60_000L

        /** About a kilometre: enough for the weather, without saying exactly where you are. */
        fun round(degrees: Double): Double = (degrees * 100).roundToInt() / 100.0

        private val FAHRENHEIT_COUNTRIES = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW", "FM", "MH", "PR", "GU", "VI", "AS", "MP", "UM")
    }
}
