package io.github.kenny322.mono

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class WidgetKind(val title: String, val symbol: String, val description: String) {
    CLOCK("Часы", "◷", "Время и дата"),
    PLAN("План на сегодня", "✓", "Задачи с отметками"),
    NOTE("Заметка", "≡", "Текст на рабочем столе"),
    CALENDAR("Календарь", "▦", "День недели, дата и месяц"),
    PHOTO("Фотография", "▧", "Любимый кадр"),
    BOARD("Комбинированный", "▥", "Часы, календарь и мини-модули")
}

internal enum class Backdrop(val title: String) {
    GLASS("Стекло"), CLEAR("Прозрачный"), SOLID("Цвет")
}

internal enum class WidgetSize(val title: String, val width: Int, val height: Int) {
    SMALL("Малый", 160, 146),
    WIDE("Широкий", 300, 150),
    LARGE("Большой", 300, 240);

    fun provider(context: Context) = ComponentName(context, when (this) {
        SMALL -> SmallMonoWidget::class.java
        WIDE -> MonoWidget::class.java
        LARGE -> LargeMonoWidget::class.java
    })
}

internal enum class PhotoFit(val title: String) {
    FILL("Заполнить"), FIT("Целиком")
}

internal enum class WidgetAlign(val title: String) {
    START("Слева"), CENTER("По центру")
}

internal data class PlanItem(val id: String, val text: String, val done: Boolean = false) {
    companion object {
        fun create(text: String) = PlanItem(UUID.randomUUID().toString(), text)
    }
}

internal data class WidgetStyle(
    val kind: WidgetKind = WidgetKind.CLOCK,
    val backdrop: Backdrop = Backdrop.GLASS,
    val opacity: Int = 68,
    val radius: Int = 26,
    val size: Int = 42,
    val bodySize: Int = 15,
    val clock: Boolean = true,
    val calendar: Boolean = true,
    val monthGrid: Boolean = false,
    val ink: Int = Color.rgb(246, 246, 250),
    val background: Int = Color.rgb(50, 52, 61),
    val saturation: Int = 100,
    val brightness: Int = 100,
    val border: Boolean = true,
    val battery: Boolean = false,
    val progress: Boolean = false,
    val align: WidgetAlign = WidgetAlign.START,
    val format: WidgetSize = WidgetSize.WIDE,
    val title: String = "",
    val note: String = "",
    val tasks: List<PlanItem> = emptyList(),
    val photo: String? = null,
    val photoFit: PhotoFit = PhotoFit.FILL
) {
    val displayTitle get() = title.ifBlank { kind.title }

    val adjustedBackground: Int get() {
        val hsv = FloatArray(3)
        Color.colorToHSV(background, hsv)
        hsv[1] = (hsv[1] * saturation / 100f).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] * brightness / 100f).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    fun serialize(): String = JSONObject()
        .put("kind", kind.name).put("backdrop", backdrop.name)
        .put("opacity", opacity).put("radius", radius).put("size", size).put("bodySize", bodySize)
        .put("clock", clock).put("calendar", calendar).put("monthGrid", monthGrid)
        .put("inkColor", ink).put("background", background).put("saturation", saturation)
        .put("brightness", brightness).put("border", border).put("battery", battery)
        .put("progress", progress).put("align", align.name).put("format", format.name)
        .put("title", title).put("note", note).put("photo", photo).put("photoFit", photoFit.name)
        .put("tasks", JSONArray().apply {
            tasks.forEach { put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)) }
        }).toString()

    companion object {
        fun fresh(kind: WidgetKind) = when (kind) {
            WidgetKind.CLOCK -> WidgetStyle()
            WidgetKind.CALENDAR -> WidgetStyle(kind = kind, clock = false, monthGrid = true, format = WidgetSize.LARGE)
            WidgetKind.PHOTO -> WidgetStyle(kind = kind, clock = false, calendar = false, border = false, format = WidgetSize.SMALL)
            WidgetKind.BOARD -> WidgetStyle(kind = kind, battery = true, format = WidgetSize.LARGE)
            else -> WidgetStyle(kind = kind, clock = false, calendar = false, format = WidgetSize.LARGE)
        }

        fun read(value: String?): WidgetStyle {
            val json = value?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return WidgetStyle()
            val base = fresh(json.enum("kind", WidgetKind.CLOCK))
            val oldInk = when (json.optString("ink")) {
                "GRAPHITE" -> Color.rgb(32, 34, 41)
                "ICE" -> Color.rgb(203, 213, 255)
                else -> base.ink
            }
            val items = json.optJSONArray("tasks") ?: JSONArray()
            return base.copy(
                backdrop = json.enum("backdrop", if (json.optBoolean("glass", true)) Backdrop.GLASS else Backdrop.CLEAR),
                opacity = json.optInt("opacity", base.opacity).coerceIn(0, 100),
                radius = json.optInt("radius", base.radius).coerceIn(0, 42),
                size = json.optInt("size", base.size).coerceIn(24, 76),
                bodySize = json.optInt("bodySize", base.bodySize).coerceIn(10, 23),
                clock = json.optBoolean("clock", base.clock),
                calendar = json.optBoolean("calendar", base.calendar),
                monthGrid = json.optBoolean("monthGrid", base.monthGrid),
                ink = json.optInt("inkColor", oldInk),
                background = json.optInt("background", base.background),
                saturation = json.optInt("saturation", base.saturation).coerceIn(0, 200),
                brightness = json.optInt("brightness", base.brightness).coerceIn(15, 200),
                border = json.optBoolean("border", base.border),
                battery = json.optBoolean("battery", base.battery),
                progress = json.optBoolean("progress", base.progress),
                align = json.enum("align", base.align),
                format = json.enum("format", base.format),
                title = json.optString("title").take(40),
                note = json.optString("note").take(1600),
                tasks = (0 until minOf(items.length(), 30)).mapNotNull { i ->
                    items.optJSONObject(i)?.let {
                        val id = it.optString("id")
                        val text = it.optString("text").take(100)
                        if (id.isBlank() || text.isBlank()) null else PlanItem(id, text, it.optBoolean("done"))
                    }
                },
                photo = json.optString("photo").takeIf { photoName.matches(it) },
                photoFit = json.enum("photoFit", base.photoFit)
            )
        }
    }
}

private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, fallback: T): T =
    enumValues<T>().find { it.name == optString(key) } ?: fallback

internal val photoName = Regex("[0-9a-f-]{36}")

internal class StyleStore(context: Context) {
    private val preferences = context.getSharedPreferences("widget_styles", Context.MODE_PRIVATE)

    fun widget(id: Int, fallback: WidgetStyle = WidgetStyle()) =
        preferences.getString("widget_$id", null)?.let(WidgetStyle::read) ?: fallback

    fun draft(format: WidgetSize) = preferences.getString("draft_${format.name}", null)?.let(WidgetStyle::read)
        ?: preferences.getString("draft", null)?.let(WidgetStyle::read)?.copy(format = format)
        ?: WidgetStyle(format = format)

    fun saveWidget(id: Int, style: WidgetStyle) {
        preferences.edit().putString("widget_$id", style.serialize()).apply()
    }

    fun saveDraft(style: WidgetStyle) {
        preferences.edit().putString("draft_${style.format.name}", style.serialize()).apply()
    }

    fun presets(): List<Pair<String, WidgetStyle>> = preferences.all.entries
        .filter { it.key.startsWith("preset_") && it.value is String }
        .sortedByDescending { it.key }
        .map { it.key to WidgetStyle.read(it.value as String) }

    fun addPreset(style: WidgetStyle) {
        preferences.edit().putString("preset_${System.currentTimeMillis()}", style.serialize()).apply()
    }

    fun removePreset(key: String) {
        if (key.startsWith("preset_")) preferences.edit().remove(key).apply()
    }

    fun remove(id: Int) {
        preferences.edit().remove("widget_$id").apply()
    }
}

internal fun providerFormat(context: Context, id: Int): WidgetSize? {
    if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return null
    val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider
    return WidgetSize.entries.find { it.provider(context) == provider }
}

internal fun allWidgetIds(context: Context): List<Int> {
    val manager = AppWidgetManager.getInstance(context)
    return WidgetSize.entries.flatMap { manager.getAppWidgetIds(it.provider(context)).toList() }.distinct().sorted()
}

internal const val EXTRA_STYLE = "io.github.kenny322.mono.STYLE"
