package io.github.kenny322.mono

import android.content.Context
import android.content.Intent
import android.graphics.Color
import org.json.JSONObject

internal enum class Ink(val title: String, val argb: Int) {
    PEARL("Белый", Color.rgb(246, 246, 250)),
    GRAPHITE("Графит", Color.rgb(32, 34, 41)),
    ICE("Ледяной", Color.rgb(203, 213, 255))
}

internal data class WidgetStyle(
    val glass: Boolean = true,
    val opacity: Int = 68,
    val radius: Int = 26,
    val size: Int = 42,
    val clock: Boolean = true,
    val calendar: Boolean = true,
    val ink: Ink = Ink.PEARL
) {
    fun serialize(): String = JSONObject()
        .put("glass", glass).put("opacity", opacity).put("radius", radius)
        .put("size", size).put("clock", clock).put("calendar", calendar)
        .put("ink", ink.name).toString()

    companion object {
        fun read(value: String?): WidgetStyle {
            val json = value?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return WidgetStyle()
            val clock = json.optBoolean("clock", true)
            val calendar = json.optBoolean("calendar", true)
            return WidgetStyle(
                glass = json.optBoolean("glass", true),
                opacity = json.optInt("opacity", 68).coerceIn(15, 95),
                radius = json.optInt("radius", 26).coerceIn(8, 36),
                size = json.optInt("size", 42).coerceIn(28, 54),
                clock = clock || !calendar,
                calendar = calendar,
                ink = Ink.entries.find { it.name == json.optString("ink") } ?: Ink.PEARL
            )
        }
    }
}

internal class StyleStore(context: Context) {
    private val preferences = context.getSharedPreferences("widget_styles", Context.MODE_PRIVATE)

    fun widget(id: Int) = WidgetStyle.read(preferences.getString("widget_$id", null)
        ?: preferences.getString("draft", null))
    fun draft() = WidgetStyle.read(preferences.getString("draft", null))
    fun saveWidget(id: Int, style: WidgetStyle) {
        preferences.edit().putString("widget_$id", style.serialize()).apply()
    }
    fun saveDraft(style: WidgetStyle) {
        preferences.edit().putString("draft", style.serialize()).apply()
    }
    fun remove(id: Int) {
        preferences.edit().remove("widget_$id").apply()
    }
}

internal const val EXTRA_STYLE = "io.github.kenny322.mono.STYLE"
internal fun Intent.widgetStyle() = WidgetStyle.read(getStringExtra(EXTRA_STYLE))
