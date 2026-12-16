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
    PLAN("Планы", "✓", "Задачи с отметками"),
    NOTE("Заметки", "≡", "Текст на рабочем столе"),
    SCHEDULE("Расписание", "▤", "События по дням недели"),
    CALENDAR("Календарь", "▦", "День недели, дата и месяц"),
    PHOTO("Фото виджет", "▧", "Любимый кадр"),
    WEATHER("Погода", "☁", "Сейчас и на неделе"),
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

internal enum class WidgetFont(val title: String, val family: String?) {
    SYSTEM("Системный", null), SANS("Гротеск", "sans-serif"),
    SERIF("Антиква", "serif"), MONO("Моно", "monospace"), CONDENSED("Узкий", "sans-serif-condensed")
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
    val size: Int = 60,
    val autoClockSize: Boolean = true,
    val bodySize: Int = 15,
    val clock: Boolean = true,
    val calendar: Boolean = true,
    val clockWeather: Boolean = false,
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
    val schedule: WeekSchedule = WeekSchedule(),
    val photos: List<String> = emptyList(),
    val photoEnabled: Boolean = true,
    val photoFit: PhotoFit = PhotoFit.FILL,
    val photoShade: Int = 0,
    val photoPlace: String = "",
    val slideshowSince: Long = 0,
    val font: WidgetFont = WidgetFont.SYSTEM,
    val recordId: String? = null
) {
    val displayTitle get() = if (kind == WidgetKind.PLAN) {
        title.takeUnless { it.isBlank() || it == "План на сегодня" } ?: tasks.firstOrNull()?.text ?: kind.title
    } else title.ifBlank { kind.title }
    val showsDate get() = calendar && kind in dateKinds
    val hasWeather get() = kind == WidgetKind.WEATHER || (clockWeather && kind in clockKinds)
    val photo get() = if (photoEnabled) photos.firstOrNull() else null

    fun withMainPhoto(key: String): WidgetStyle {
        val rest = if (key in photos) photos.filterNot { it == key } else photos.drop(1)
        return copy(photos = listOf(key) + rest, photoEnabled = true, slideshowSince = 0)
    }

    fun activePhoto(interval: Int): String? {
        if (!photoEnabled || photos.size < 2 || slideshowSince <= 0) return photo
        val elapsed = (System.currentTimeMillis() - slideshowSince).coerceAtLeast(0)
        return photos[(elapsed / (interval * 60_000L) % photos.size).toInt()]
    }

    val adjustedBackground: Int get() {
        val hsv = FloatArray(3)
        Color.colorToHSV(background, hsv)
        hsv[1] = (hsv[1] * saturation / 100f).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] * brightness / 100f).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    fun serialize(): String = JSONObject()
        .put("kind", kind.name).put("backdrop", backdrop.name)
        .put("opacity", opacity).put("radius", radius).put("size", size).put("autoClockSize", autoClockSize).put("bodySize", bodySize)
        .put("clock", clock).put("calendar", calendar).put("clockWeather", clockWeather).put("monthGrid", monthGrid)
        .put("inkColor", ink).put("background", background).put("saturation", saturation)
        .put("brightness", brightness).put("border", border).put("battery", battery)
        .put("progress", progress).put("align", align.name).put("format", format.name)
        .put("title", title).put("note", note).put("photos", JSONArray(photos)).put("photoFit", photoFit.name)
        .put("photoEnabled", photoEnabled).put("photoShade", photoShade).put("photoPlace", photoPlace).put("slideshowSince", slideshowSince)
        .put("font", font.name).put("recordId", recordId)
        .put("schedule", if (kind == WidgetKind.SCHEDULE) schedule.json() else null)
        .put("tasks", JSONArray().apply {
            tasks.forEach { put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)) }
        }).toString()

    companion object {
        fun fresh(kind: WidgetKind) = when (kind) {
            WidgetKind.CLOCK -> WidgetStyle()
            WidgetKind.SCHEDULE -> WidgetStyle(kind = kind, clock = false, calendar = false,
                backdrop = Backdrop.SOLID, opacity = 100, background = 0xFF353638.toInt(), ink = 0xFFE0E0DE.toInt(),
                border = false, radius = 20, format = WidgetSize.LARGE)
            WidgetKind.CALENDAR -> WidgetStyle(kind = kind, clock = false, monthGrid = true, format = WidgetSize.LARGE)
            WidgetKind.PHOTO -> WidgetStyle(kind = kind, clock = false, calendar = false, border = false, format = WidgetSize.SMALL)
            WidgetKind.WEATHER -> WidgetStyle(kind = kind, clock = false, calendar = false, format = WidgetSize.LARGE)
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
                backdrop = json.enum("backdrop", if (json.has("glass")) {
                    if (json.optBoolean("glass")) Backdrop.GLASS else Backdrop.CLEAR
                } else base.backdrop),
                opacity = json.optInt("opacity", base.opacity).coerceIn(0, 100),
                radius = json.optInt("radius", base.radius).coerceIn(0, 42),
                size = json.optInt("size", base.size).coerceIn(24, 100),
                autoClockSize = json.optBoolean("autoClockSize", !json.has("size") || json.optInt("size") == 42),
                bodySize = json.optInt("bodySize", base.bodySize).coerceIn(10, 23),
                clock = json.optBoolean("clock", base.clock),
                calendar = json.optBoolean("calendar", base.calendar),
                clockWeather = json.optBoolean("clockWeather", base.clockWeather),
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
                schedule = WeekSchedule.read(json.optJSONObject("schedule")),
                photos = json.optJSONArray("photos")?.let { array ->
                    (0 until minOf(array.length(), 12)).mapNotNull { i -> array.optString(i).takeIf(::isPhotoKey) }
                } ?: listOfNotNull(json.optString("photo").takeIf(::isPhotoKey)),
                photoEnabled = json.optBoolean("photoEnabled", true),
                photoFit = json.enum("photoFit", base.photoFit),
                photoShade = json.optInt("photoShade").coerceIn(0, 85),
                photoPlace = json.optString("photoPlace").take(55),
                slideshowSince = json.optLong("slideshowSince"),
                font = json.enum("font", base.font),
                recordId = json.optString("recordId").takeIf(photoName::matches)
            )
        }
    }
}

internal val clockKinds = setOf(WidgetKind.CLOCK, WidgetKind.BOARD)
private val dateKinds = clockKinds + WidgetKind.CALENDAR

private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, fallback: T): T =
    enumValues<T>().find { it.name == optString(key) } ?: fallback

internal val photoName = Regex("[0-9a-f-]{36}")

internal class StyleStore(private val context: Context) {
    private val preferences = context.getSharedPreferences("widget_styles", Context.MODE_PRIVATE)

    fun widget(id: Int, fallback: WidgetStyle = WidgetStyle()) =
        resolve(preferences.getString("widget_$id", null)?.let(WidgetStyle::read) ?: fallback)

    fun resolve(style: WidgetStyle): WidgetStyle =
        style.recordId?.let { RecordStore(context).get(it)?.merge(style) } ?: style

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
