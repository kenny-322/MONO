package io.github.kenny322.mono

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal data class WeatherCity(val name: String, val region: String, val latitude: Double, val longitude: Double) {
    val cacheKey get() = "$latitude,$longitude"
    fun displayName(context: Context) = if (this == MOSCOW) context.getString(R.string.moscow) else name

    fun json() = JSONObject().put("name", name).put("region", region).put("latitude", latitude).put("longitude", longitude)
    companion object {
        val MOSCOW = WeatherCity("Москва", "Россия", 55.7558, 37.6176)
        fun read(value: JSONObject) = WeatherCity(value.getString("name"), value.optString("region"),
            value.getDouble("latitude"), value.getDouble("longitude"))
    }
}

internal data class ForecastDay(val date: LocalDate, val code: Int, val high: Double, val low: Double) {
    fun weekday(locale: Locale) = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
}

internal data class WeatherReport(
    val temperature: Double, val code: Int, val days: List<ForecastDay>, val storedAt: Long
)

internal class WeatherStore(context: Context) {
    private val prefs = context.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)

    fun cached(city: WeatherCity): WeatherReport? = runCatching {
        parse(JSONObject(prefs.getString("data_${city.cacheKey}", null) ?: return null),
            prefs.getLong("time_${city.cacheKey}", 0))
    }.getOrNull()

    fun refresh(city: WeatherCity, force: Boolean = false): WeatherReport? {
        val previous = cached(city)
        if (!force && previous != null && System.currentTimeMillis() - previous.storedAt < 25 * 60_000L) return previous
        val uri = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", city.latitude.toString())
            .appendQueryParameter("longitude", city.longitude.toString())
            .appendQueryParameter("current", "temperature_2m,weather_code")
            .appendQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min")
            .appendQueryParameter("forecast_days", "5").appendQueryParameter("timezone", "auto").build()
        return runCatching {
            val payload = fetchWeatherJson(uri)
            val now = System.currentTimeMillis()
            val report = parse(payload, now)
            prefs.edit().putString("data_${city.cacheKey}", payload.toString()).putLong("time_${city.cacheKey}", now).apply()
            report
        }.getOrElse { previous }
    }

    private fun parse(json: JSONObject, storedAt: Long): WeatherReport {
        val current = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val days = (0 until dates.length()).map { i ->
            ForecastDay(LocalDate.parse(dates.getString(i)), daily.getJSONArray("weather_code").getInt(i),
                daily.getJSONArray("temperature_2m_max").getDouble(i), daily.getJSONArray("temperature_2m_min").getDouble(i))
        }
        return WeatherReport(current.getDouble("temperature_2m"), current.getInt("weather_code"), days, storedAt)
    }
}

internal fun findCities(query: String, language: String): List<WeatherCity> {
    val uri = Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
        .appendQueryParameter("name", query).appendQueryParameter("language", language.substringBefore('-').takeUnless { it == "orv" } ?: "ru")
        .appendQueryParameter("count", "8").build()
    val cities = fetchWeatherJson(uri).optJSONArray("results") ?: return emptyList()
    return (0 until cities.length()).map { i ->
        val item = cities.getJSONObject(i)
        WeatherCity(item.getString("name"), listOf(item.optString("admin1"), item.optString("country"))
            .filter { it.isNotBlank() }.distinct().joinToString(", "),
            item.getDouble("latitude"), item.getDouble("longitude"))
    }
}

private fun fetchWeatherJson(uri: Uri): JSONObject {
    val connection = URL(uri.toString()).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 6500
        connection.readTimeout = 6500
        check(connection.responseCode == 200) { "Weather service returned ${connection.responseCode}" }
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
    } finally { connection.disconnect() }
}

internal enum class WeatherSign(val icon: Int, val caption: Int) {
    CLEAR(R.drawable.ic_weather_clear, R.string.clear_skies),
    PARTLY(R.drawable.ic_weather_partly, R.string.partly_cloudy),
    CLOUD(R.drawable.ic_weather_cloud, R.string.cloudy),
    FOG(R.drawable.ic_weather_fog, R.string.fog),
    RAIN(R.drawable.ic_weather_rain, R.string.rain),
    SNOW(R.drawable.ic_weather_snow, R.string.snow),
    THUNDER(R.drawable.ic_weather_thunder, R.string.thunderstorm)
}

internal fun weatherSign(code: Int): WeatherSign = when (code) {
    0 -> WeatherSign.CLEAR
    1, 2 -> WeatherSign.PARTLY
    3 -> WeatherSign.CLOUD
    45, 48 -> WeatherSign.FOG
    in 71..77, 85, 86 -> WeatherSign.SNOW
    95, 96, 99 -> WeatherSign.THUNDER
    in 51..67, in 80..82 -> WeatherSign.RAIN
    else -> WeatherSign.CLOUD
}

internal fun temperature(value: Double, fahrenheit: Boolean): String =
    "${(if (fahrenheit) value * 1.8 + 32 else value).roundToInt()}°"
