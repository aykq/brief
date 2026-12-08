package org.aykq.brief

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class City(
    val name: String,
    val region: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String = "",
)

object OpenMeteo {

    private const val FORECAST = "https://api.open-meteo.com/v1/forecast"
    private const val GEOCODING = "https://geocoding-api.open-meteo.com/v1/search"
    const val MIN_INTERVAL = 30 * 60_000L

    fun fetch(city: City, now: Long): Weather? {
        val url = "$FORECAST?latitude=${city.latitude}&longitude=${city.longitude}" +
            "&current=temperature_2m,weather_code,is_day&timezone=auto"
        return parseCurrent(get(url), now)
    }

    fun search(query: String): List<City> {
        val name = URLEncoder.encode(query.trim(), "UTF-8")
        val language = Locale.getDefault().language.ifEmpty { "en" }
        return parseCities(get("$GEOCODING?name=$name&count=8&language=$language&format=json"))
    }

    fun parseCurrent(json: String, now: Long): Weather? {
        val current = JSONObject(json).optJSONObject("current") ?: return null
        if (!current.has("temperature_2m")) return null
        val temp = current.optDouble("temperature_2m")
        if (temp.isNaN()) return null
        val code = iconCode(current.optInt("weather_code", -1))
        return Weather(temp, code, current.optInt("is_day", 1) == 1, now)
    }

    fun parseCities(json: String): List<City> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val r = results.optJSONObject(i) ?: return@mapNotNull null
            if (!r.has("latitude") || !r.has("longitude")) return@mapNotNull null
            val region = listOf(r.optString("admin1"), r.optString("country")).filter { it.isNotEmpty() }
            City(
                r.optString("name"),
                region.joinToString(", "),
                r.optDouble("latitude"),
                r.optDouble("longitude"),
                r.optString("country_code"),
            )
        }
    }

    fun iconCode(wmo: Int): String = when (wmo) {
        0, 1 -> "clear"
        2 -> "partly_cloudy"
        3 -> "cloudy"
        45, 48 -> "fog"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "rain"
        56, 57, 66, 67 -> "sleet"
        71, 73, 75, 77, 85, 86 -> "snow"
        95 -> "thunderstorm"
        96, 99 -> "hail"
        else -> "cloudy"
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            if (connection.responseCode != 200) throw java.io.IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
