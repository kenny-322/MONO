package io.github.kenny322.mono

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class WidgetPart(val label: Int, vararg val views: Int) {
    TIME(R.string.clock, R.id.clock),
    DATE(R.string.date, R.id.calendar, R.id.schedule_date),
    WEATHER(R.string.weather, R.id.clock_weather_side, R.id.clock_weather_below),
    CITY(R.string.city, R.id.heading),
    WEEK(R.string.day_of_week, R.id.schedule_week),
    EVENTS(R.string.schedule, R.id.schedule_events),
    TASKS(R.string.plans, R.id.task_rows),
    MONTH(R.string.calendar, R.id.month),
    BATTERY(R.string.battery, R.id.battery),
    PROGRESS(R.string.completed, R.id.progress),
    CONTENT(R.string.text, R.id.body),
    CAPTION(R.string.photo_caption, R.id.photo_caption)
}

internal data class WidgetOffset(val x: Int = 0, val y: Int = 0) {
    fun move(dx: Int, dy: Int) = WidgetOffset((x + dx).coerceIn(-32, 32), (y + dy).coerceIn(-32, 32))
}

internal fun readPlacement(json: JSONObject?): Map<WidgetPart, WidgetOffset> =
    WidgetPart.entries.mapNotNull { part ->
        val entry = json?.optJSONObject(part.name) ?: return@mapNotNull null
        part to WidgetOffset().move(entry.optInt("x"), entry.optInt("y"))
    }.toMap()

internal fun RemoteViews.place(
    context: Context, id: Int, style: WidgetStyle, part: WidgetPart, paddingStart: Int = 0, paddingTop: Int = 0, margin: Int = 0
) {
    // Launchers can reapply RemoteViews to a previously moved block.
    val offset = style.placement[part] ?: WidgetOffset()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, (margin + offset.x).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutMargin(id, RemoteViews.MARGIN_RIGHT, (margin - offset.x).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, (margin + offset.y + (if (part == WidgetPart.MONTH) 6 else 0)).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, (margin - offset.y).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
    } else {
        val density = context.resources.displayMetrics.density
        val x = (offset.x * density).roundToInt()
        val y = (offset.y * density).roundToInt()
        val trailingPadding = if (part == WidgetPart.CAPTION) paddingStart else 0
        val bottomPadding = if (part == WidgetPart.CAPTION) paddingTop else 0
        setViewPadding(id, paddingStart + x, paddingTop + y, trailingPadding - x, bottomPadding - y)
    }
}

internal class PlacementPreview(context: Context) : FrameLayout(context) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x75AEDFFF; strokeWidth = resources.displayMetrics.density }
    private val outline = Paint(line).apply { style = Paint.Style.STROKE }
    var selected: WidgetPart? = null
    var choose: (WidgetPart) -> Unit = {}
    var weatherOnly = false

    fun bindParts() {
        WidgetPart.entries.forEach { part ->
            part.views.forEach { id ->
                findViewById<View>(id)?.setOnClickListener {
                    choose(if (weatherOnly && part == WidgetPart.CONTENT) WidgetPart.WEATHER else part)
                }
            }
        }
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val active = selected ?: return
        val layout = getChildAt(0) ?: return
        val origin = IntArray(2).also(::getLocationInWindow)
        fun anchors(part: WidgetPart) = (if (part == WidgetPart.WEATHER && weatherOnly) part.views.toList() + R.id.body else part.views.toList()).mapNotNull { id ->
            val view = findViewById<View>(id)?.takeIf { it.isShown } ?: return@mapNotNull null
            val point = IntArray(2).also(view::getLocationInWindow)
            if (part == active && view.width > 0 && view.height > 0) {
                val left = (point[0] - origin[0]).toFloat()
                val top = (point[1] - origin[1]).toFloat()
                val radius = 6 * resources.displayMetrics.density
                canvas.drawRoundRect(left, top, left + view.width * layout.scaleX,
                    top + view.height * layout.scaleY, radius, radius, outline)
            }
            val x = point[0] - origin[0] + view.paddingLeft * layout.scaleX
            val y = point[1] - origin[1] + view.paddingTop * layout.scaleY
            x to y
        }
        val tolerance = 2 * resources.displayMetrics.density
        val others = WidgetPart.entries.filter { it != active && !(weatherOnly && it == WidgetPart.CONTENT) }.flatMap(::anchors)
        anchors(active).forEach { (x, y) ->
            if (others.any { abs(it.first - x) <= tolerance }) canvas.drawLine(x, 0f, x, height.toFloat(), line)
            if (others.any { abs(it.second - y) <= tolerance }) canvas.drawLine(0f, y, width.toFloat(), y, line)
        }
    }
}
