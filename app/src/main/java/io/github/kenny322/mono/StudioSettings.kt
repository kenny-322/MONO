package io.github.kenny322.mono

import android.content.Context
import org.json.JSONObject

internal enum class ClockFormat(val label: String) {
    SYSTEM("Системный"), H12("12 ч"), H24("24 ч")
}

internal data class StudioSettings(
    val light: Boolean = false,
    val clock: ClockFormat = ClockFormat.SYSTEM,
    val photoInterval: Int = 30,
    val photoCaption: Boolean = false,
    val background: Boolean = true,
    val fahrenheit: Boolean = false,
    val city: WeatherCity = WeatherCity.MOSCOW
)

internal class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("studio_settings", Context.MODE_PRIVATE)

    fun read() = StudioSettings(
        light = prefs.getBoolean("light", false),
        clock = ClockFormat.entries.find { it.name == prefs.getString("clock", null) } ?: ClockFormat.SYSTEM,
        photoInterval = prefs.getInt("interval", 30).takeIf { it in listOf(15, 30, 60) } ?: 30,
        photoCaption = prefs.getBoolean("caption", false),
        background = prefs.getBoolean("background", true),
        fahrenheit = prefs.getBoolean("fahrenheit", false),
        city = prefs.getString("city", null)?.let { runCatching { WeatherCity.read(JSONObject(it)) }.getOrNull() }
            ?: WeatherCity.MOSCOW
    )

    fun save(value: StudioSettings) {
        prefs.edit().putBoolean("light", value.light).putString("clock", value.clock.name)
            .putInt("interval", value.photoInterval).putBoolean("caption", value.photoCaption)
            .putBoolean("background", value.background).putBoolean("fahrenheit", value.fahrenheit)
            .putString("city", value.city.json().toString()).apply()
    }
}

internal fun uses24HourClock(context: Context, format: ClockFormat): Boolean = when (format) {
    ClockFormat.SYSTEM -> android.text.format.DateFormat.is24HourFormat(context)
    ClockFormat.H12 -> false
    ClockFormat.H24 -> true
}
