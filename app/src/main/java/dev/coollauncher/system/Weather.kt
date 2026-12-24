package dev.coollauncher.system

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WeatherNow(val condition: String, val tempC: Int, val fetchedAt: Long, val place: String = "")

/** The hours ahead. [rainAt] is when rain is likely to start, or to stop if it's [wet] now; null if neither is in sight. */
data class Forecast(val condition: String, val tempC: Int, val high: Int, val low: Int, val wet: Boolean, val rainAt: String?)

/** US air quality index and fine dust in µg/m³. */
data class Air(val aqi: Int, val pm25: Int)

/** A place picked from the search, e.g. "Shibuya, Tokyo, Japan". */
data class Place(val name: String, val detail: String, val lat: Double, val lon: Double) {
    fun encode() = "${name.replace('|', ' ')}|$lat|$lon"

    companion object {
        fun decode(s: String): Place? {
            val p = s.split('|')
            if (p.size != 3) return null
            return Place(p[0], "", p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull() ?: return null)
        }
    }
}

/**
 * Current weather from Open-Meteo (free, no account) for a place you search for once.
 * No location permission and no GPS: only the place's coordinates are sent.
 */
object Weather {
    private var cache: WeatherNow? = null
    private var cacheFor: String? = null

    private fun get(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
    }

    /**
     * Finds places by name. "Shibuya, Tokyo" searches for "Shibuya" and prefers results
     * whose region or country mentions "Tokyo".
     */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val parts = query.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return@withContext emptyList()
        val name = URLEncoder.encode(parts[0], "UTF-8")
        val hints = parts.drop(1).map { it.lowercase() }
        runCatching {
            val arr = get("https://geocoding-api.open-meteo.com/v1/search?name=$name&count=20&language=en&format=json")
                .optJSONArray("results") ?: return@runCatching emptyList()
            (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
                val detail = listOf("admin3", "admin2", "admin1", "country").mapNotNull { k ->
                    o.optString(k).takeIf { it.isNotBlank() }
                }.distinct().joinToString(", ")
                Place(o.getString("name"), detail, o.getDouble("latitude"), o.getDouble("longitude"))
            }.sortedByDescending { p -> hints.count { h -> p.detail.lowercase().contains(h) } }.take(8)
        }.getOrDefault(emptyList())
    }

    /** Cached for 30 minutes. Null with no place picked or no network. */
    suspend fun current(place: Place?): WeatherNow? {
        if (place == null) return null
        val key = place.encode()
        cache?.let { if (cacheFor == key && System.currentTimeMillis() - it.fetchedAt < 30 * 60_000L) return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val json = get("https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}&current=temperature_2m,weather_code,is_day")
                    .getJSONObject("current")
                WeatherNow(
                    condition = describe(json.optInt("weather_code"), json.optInt("is_day", 1) == 1),
                    tempC = json.optDouble("temperature_2m").roundToInt(),
                    fetchedAt = System.currentTimeMillis(),
                    place = place.name,
                ).also { cache = it; cacheFor = key }
            }.getOrElse { cache?.takeIf { cacheFor == key } }
        }
    }

    /** The next twelve hours, fetched only when asked for. */
    suspend fun forecast(place: Place): Forecast? = withContext(Dispatchers.IO) {
        runCatching {
            parseForecast(get("https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}&current=temperature_2m,weather_code,is_day&hourly=precipitation_probability&daily=temperature_2m_max,temperature_2m_min&forecast_hours=12&forecast_days=2&timezone=auto"))
        }.getOrNull()
    }

    internal fun parseForecast(json: JSONObject): Forecast {
        val cur = json.getJSONObject("current")
        val code = cur.optInt("weather_code")
        val wet = code in 51..67 || code in 80..82 || code >= 95
        val hourly = json.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val odds = hourly.getJSONArray("precipitation_probability")
        val turn = (0 until times.length()).firstOrNull { !odds.isNull(it) && if (wet) odds.getInt(it) < 40 else odds.getInt(it) >= 50 }
        val daily = json.getJSONObject("daily")
        return Forecast(
            describe(code, cur.optInt("is_day", 1) == 1), cur.getDouble("temperature_2m").roundToInt(),
            daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(), daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            wet, turn?.let { clock(times.getString(it)) },
        )
    }

    /** "2026-12-23T18:00" as "6 PM". */
    private fun clock(iso: String): String {
        val h = iso.substringAfter('T').substringBefore(':').toInt()
        return "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"
    }

    suspend fun air(place: Place): Air? = withContext(Dispatchers.IO) {
        runCatching {
            parseAir(get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${place.lat}&longitude=${place.lon}&current=us_aqi,pm2_5"))
        }.getOrNull()
    }

    internal fun parseAir(json: JSONObject): Air = json.getJSONObject("current").let { Air(it.getInt("us_aqi"), it.getDouble("pm2_5").roundToInt()) }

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
