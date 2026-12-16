package io.github.kenny322.mono

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import org.json.JSONObject
import java.util.Locale

internal enum class ClockFormat(val label: Int) {
    SYSTEM(R.string.system_default), H12(R.string.clock_12h), H24(R.string.clock_24h)
}

internal enum class StudioLanguage(val tag: String, val label: String) {
    RUSSIAN("ru", "Русский"),
    ENGLISH("en", "English"),
    CHINESE("zh-CN", "简体中文"),
    ARABIC("ar", "العربية"),
    BELARUSIAN("be", "Беларуская"),
    UKRAINIAN("uk", "Українська"),
    OLD_EAST_SLAVIC("orv", "Древнерусский");

    val locale: Locale get() = Locale.forLanguageTag(tag)

    fun applyTo(context: Context): Context {
        val target = locale
        val locales = if (this == OLD_EAST_SLAVIC) LocaleList(target, RUSSIAN.locale) else LocaleList(target)
        if (context.resources.configuration.locales == locales) return context
        val override = Configuration().apply { setLocales(locales) }
        return context.createConfigurationContext(override)
    }
}

internal data class StudioSettings(
    val light: Boolean = false,
    val clock: ClockFormat = ClockFormat.SYSTEM,
    val photoInterval: Int = 30,
    val photoCaption: Boolean = false,
    val background: Boolean = true,
    val fahrenheit: Boolean = false,
    val city: WeatherCity = WeatherCity.MOSCOW,
    val language: StudioLanguage = StudioLanguage.RUSSIAN
)

internal class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("studio_settings", Context.MODE_PRIVATE)

    fun language(): StudioLanguage =
        StudioLanguage.entries.find { it.tag == prefs.getString("language", null) } ?: StudioLanguage.RUSSIAN

    fun read() = StudioSettings(
        light = prefs.getBoolean("light", false),
        clock = ClockFormat.entries.find { it.name == prefs.getString("clock", null) } ?: ClockFormat.SYSTEM,
        photoInterval = prefs.getInt("interval", 30).takeIf { it in listOf(15, 30, 60) } ?: 30,
        photoCaption = prefs.getBoolean("caption", false),
        background = prefs.getBoolean("background", true),
        fahrenheit = prefs.getBoolean("fahrenheit", false),
        city = prefs.getString("city", null)?.let { runCatching { WeatherCity.read(JSONObject(it)) }.getOrNull() }
            ?: WeatherCity.MOSCOW,
        language = language()
    )

    fun save(value: StudioSettings) {
        prefs.edit().putBoolean("light", value.light).putString("clock", value.clock.name)
            .putInt("interval", value.photoInterval).putBoolean("caption", value.photoCaption)
            .putBoolean("background", value.background).putBoolean("fahrenheit", value.fahrenheit)
            .putString("city", value.city.json().toString()).putString("language", value.language.tag).apply()
    }
}

internal fun uses24HourClock(context: Context, format: ClockFormat): Boolean = when (format) {
    ClockFormat.SYSTEM -> android.text.format.DateFormat.is24HourFormat(context)
    ClockFormat.H12 -> false
    ClockFormat.H24 -> true
}

internal val Context.studioDateLocale: Locale
    get() = resources.configuration.locales[0].let { locale ->
        if (locale.language == StudioLanguage.OLD_EAST_SLAVIC.tag) StudioLanguage.RUSSIAN.locale else locale
    }
