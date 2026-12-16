package dev.coollauncher.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class WeatherNow(val condition: String, val tempC: Int, val fetchedAt: Long)

/**
 * Current weather from Open-Meteo (free, no account), for your approximate location.
 * Needs the approximate-location permission; the position is rounded to about 10 km before
 * it's sent, and nothing else leaves the phone.
 */
object Weather {
    private var cache: WeatherNow? = null

    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Cached for 30 minutes. Null without permission, location or network. */
    suspend fun current(context: Context): WeatherNow? {
        cache?.let { if (System.currentTimeMillis() - it.fetchedAt < 30 * 60_000L) return it }
        if (!hasPermission(context)) return null
        val loc = location(context) ?: return cache
        val lat = (loc.latitude * 10).roundToInt() / 10.0
        val lon = (loc.longitude * 10).roundToInt() / 10.0
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current")
                WeatherNow(
                    condition = describe(json.optInt("weather_code"), json.optInt("is_day", 1) == 1),
                    tempC = json.optDouble("temperature_2m").roundToInt(),
                    fetchedAt = System.currentTimeMillis(),
                ).also { cache = it }
            }.getOrElse { cache }
        }
    }

    @Suppress("MissingPermission")
    private suspend fun location(context: Context): Location? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.FUSED_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) return last
        val provider = LocationManager.NETWORK_PROVIDER.takeIf { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return last
        val fresh = withTimeoutOrNull(8000) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { cont.resume(it) }
                }.onFailure { cont.resume(null) }
            }
        }
        return fresh ?: last
    }

    /** WMO weather codes, in plain words. */
    fun describe(code: Int, day: Boolean): String = when (code) {
        0 -> if (day) "Sunny" else "Clear night"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 66 -> "Rainy"
        65, 67 -> "Heavy rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Unknown sky"
    }
}

/** "Good evening" and friends, by the hour. */
fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Good night"
}
