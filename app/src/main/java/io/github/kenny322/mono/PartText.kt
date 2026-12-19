package io.github.kenny322.mono

import org.json.JSONObject
import kotlin.math.roundToInt

// Only explicit choices override the widget. Scaling follows its responsive layout.
internal data class PartText(
    val scale: Int = 100,
    val opacity: Int = 100,
    val font: WidgetFont? = null,
    val ink: Int? = null
) {
    fun size(base: Int) = (base * scale / 100f).roundToInt().coerceAtLeast(1)

    fun color(base: Int): Int {
        val color = ink ?: base
        val alpha = ((color ushr 24) * opacity / 100f).roundToInt()
        return (color and 0xffffff) or (alpha shl 24)
    }

    fun json() = JSONObject().put("scale", scale).put("opacity", opacity)
        .put("font", font?.name).put("ink", ink)
}

internal fun readPartText(json: JSONObject?) = WidgetPart.entries.mapNotNull { part ->
    val entry = json?.optJSONObject(part.name) ?: return@mapNotNull null
    part to PartText(
        entry.optInt("scale", 100).coerceIn(50, 180),
        entry.optInt("opacity", 100).coerceIn(0, 100),
        WidgetFont.entries.find { it.name == entry.optString("font") },
        (entry.opt("ink") as? Number)?.toInt()
    )
}.toMap()

internal fun WidgetStyle.partText(part: WidgetPart) = typography[part] ?: PartText()

internal fun WidgetStyle.partStyle(part: WidgetPart): WidgetStyle {
    val text = typography[part] ?: return this
    return copy(font = text.font ?: font, ink = text.color(ink), bodySize = text.size(bodySize))
}
