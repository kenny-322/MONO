package io.github.kenny322.mono

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class WidgetKind(val title: Int, val symbol: String) {
    CLOCK(R.string.clock, "◷"),
    PLAN(R.string.plans, "✓"),
    NOTE(R.string.notes, "≡"),
    SCHEDULE(R.string.schedule, "▤"),
    CALENDAR(R.string.calendar, "▦"),
    PHOTO(R.string.photo_widget, "▧"),
    WEATHER(R.string.weather, "☁"),
    BOARD(R.string.dashboard, "▥")
}

internal enum class Backdrop(val title: Int) {
    GLASS(R.string.glass), CLEAR(R.string.transparent), SOLID(R.string.color)
}

internal enum class WidgetSize(val title: Int, val width: Int, val height: Int) {
    SMALL(R.string.small, 160, 146),
    WIDE(R.string.wide, 300, 150),
    LARGE(R.string.large, 300, 240);

    fun provider(context: Context) = ComponentName(context, when (this) {
        SMALL -> SmallMonoWidget::class.java
        WIDE -> MonoWidget::class.java
        LARGE -> LargeMonoWidget::class.java
    })
}

internal enum class PhotoFit(val title: Int) {
    FILL(R.string.crop_fill), FIT(R.string.crop_fit)
}

internal enum class WidgetFont(val title: Int, val family: String?) {
    SYSTEM(R.string.system_default, null), SANS(R.string.sans_serif, "sans-serif"),
    SERIF(R.string.serif, "serif"), MONO(R.string.monospace, "monospace"), CONDENSED(R.string.condensed, "sans-serif-condensed")
}

internal enum class WidgetAlign(val title: Int) {
    START(R.string.align_start), CENTER(R.string.align_center)
}


internal data class WidgetStyle(
    val kind: WidgetKind = WidgetKind.CLOCK,
    val backdrop: Backdrop = Backdrop.GLASS,
    val opacity: Int = 68,
    val radius: Int = 26,
    val size: Int = 60,
    val autoClockSize: Boolean = true,
    val bodySize: Int = 15,
    val scheduleRowSpacing: Int = 0,
    val clock: Boolean = true,
    val calendar: Boolean = true,
    val clockWeather: Boolean = false,
    val monthGrid: Boolean = false,
    val ink: Int = 0xFFF6F6FA.toInt(),
    val background: Int = 0xFF32343D.toInt(),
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
    val photos: List<String> = emptyList(),
    val photoEnabled: Boolean = true,
    val photoFit: PhotoFit = PhotoFit.FILL,
    val photoShade: Int = 0,
    val photoPlace: String = "",
    val slideshowSince: Long = 0,
    val font: WidgetFont = WidgetFont.SYSTEM,
    val recordId: String? = null,
    val typography: Map<WidgetPart, PartText> = emptyMap(),
    val placement: Map<WidgetPart, WidgetOffset> = emptyMap()
) {
    fun displayTitle(context: Context): String = if (kind == WidgetKind.PLAN) {
        title.takeUnless { it.isBlank() || it == "План на сегодня" } ?: tasks.firstOrNull()?.text ?: context.getString(kind.title)
    } else title.ifBlank { context.getString(kind.title) }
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
        .put("scheduleRowSpacing", scheduleRowSpacing)
        .put("clock", clock).put("calendar", calendar).put("clockWeather", clockWeather).put("monthGrid", monthGrid)
        .put("inkColor", ink).put("background", background).put("saturation", saturation)
        .put("brightness", brightness).put("border", border).put("battery", battery)
        .put("progress", progress).put("align", align.name).put("format", format.name)
        .put("title", title).put("note", note).put("photos", JSONArray(photos)).put("photoFit", photoFit.name)
        .put("photoEnabled", photoEnabled).put("photoShade", photoShade).put("photoPlace", photoPlace).put("slideshowSince", slideshowSince)
        .put("font", font.name).put("recordId", recordId)
        .put("typography", JSONObject().apply {
            typography.forEach { (part, text) -> put(part.name, text.json()) }
        })
        .put("placement", JSONObject().apply {
            placement.forEach { (part, position) ->
                put(part.name, JSONObject().put("x", position.x).put("y", position.y))
            }
        })
        .put("tasks", JSONArray().apply {
            tasks.forEach { put(it.json()) }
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
            val positions = readPlacement(json.optJSONObject("placement")).toMutableMap()
            // Older versions moved the city with the forecast and tasks with the note.
            if (!json.has("typography")) {
                if (base.kind == WidgetKind.WEATHER) {
                    positions[WidgetPart.WEATHER]?.let { positions[WidgetPart.CITY] = it }
                }
                if (base.kind == WidgetKind.PLAN || base.kind == WidgetKind.BOARD) {
                    positions[WidgetPart.CONTENT]?.let { positions[WidgetPart.TASKS] = it }
                    if (base.kind == WidgetKind.PLAN) positions.remove(WidgetPart.CONTENT)
                }
            }
            return base.copy(
                backdrop = json.enum("backdrop", if (json.has("glass")) {
                    if (json.optBoolean("glass")) Backdrop.GLASS else Backdrop.CLEAR
                } else base.backdrop),
                opacity = json.optInt("opacity", base.opacity).coerceIn(0, 100),
                radius = json.optInt("radius", base.radius).coerceIn(0, 42),
                size = json.optInt("size", base.size).coerceIn(24, 100),
                autoClockSize = json.optBoolean("autoClockSize", !json.has("size") || json.optInt("size") == 42),
                bodySize = json.optInt("bodySize", base.bodySize).coerceIn(10,
                    if (base.kind == WidgetKind.SCHEDULE) SCHEDULE_MAX_TEXT_SIZE else 23),
                scheduleRowSpacing = json.optInt("scheduleRowSpacing", base.scheduleRowSpacing).coerceIn(SCHEDULE_ROW_SPACING_RANGE),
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
                    items.optJSONObject(i)?.let(PlanItem::read)
                },
                photos = json.optJSONArray("photos")?.let { array ->
                    (0 until minOf(array.length(), 12)).mapNotNull { i -> array.optString(i).takeIf(::isPhotoKey) }
                } ?: listOfNotNull(json.optString("photo").takeIf(::isPhotoKey)),
                photoEnabled = json.optBoolean("photoEnabled", true),
                photoFit = json.enum("photoFit", base.photoFit),
                photoShade = json.optInt("photoShade").coerceIn(0, 85),
                photoPlace = json.optString("photoPlace").take(55),
                slideshowSince = json.optLong("slideshowSince"),
                font = json.enum("font", base.font),
                recordId = json.optString("recordId").takeIf(photoName::matches),
                typography = readPartText(json.optJSONObject("typography")),
                placement = positions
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
        if (style.kind == WidgetKind.SCHEDULE) ScheduleStore(context).read(id)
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
