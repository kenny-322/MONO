package io.github.kenny322.mono

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import kotlin.math.roundToInt

private val dayColumns = listOf(
    R.id.schedule_mon, R.id.schedule_tue, R.id.schedule_wed, R.id.schedule_thu,
    R.id.schedule_fri, R.id.schedule_sat, R.id.schedule_sun
)

private val dayDividers = listOf(
    R.id.schedule_divider_tue, R.id.schedule_divider_wed, R.id.schedule_divider_thu,
    R.id.schedule_divider_fri, R.id.schedule_divider_sat, R.id.schedule_divider_sun
)

internal fun scheduleWidgetViews(
    context: Context, style: WidgetStyle, width: Int, height: Int, id: Int?, surface: Bitmap?, caption: String
): RemoteViews {
    val schedule = style.schedule
    val dayCount = schedule.days.size
    val density = context.resources.displayMetrics.density
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val outerPadding = if (width >= 220) 10 else 4
    val columnWidth = ((width - outerPadding * 2) / dayCount).coerceAtLeast(10)
    val cellPadding = if (columnWidth >= 46) 4 else 1
    val eventSize = (columnWidth * .28f / fontScale).roundToInt().coerceIn(7, style.bodySize)
    val headingSize = (columnWidth * .29f / fontScale).roundToInt().coerceIn(8, 15)
    val rowHeight = (eventSize * fontScale * 1.65f).roundToInt().coerceAtLeast(13)
    val headingHeight = (headingSize * fontScale * 1.75f).roundToInt().coerceAtLeast(15)
    val captionHeight = if (caption.isEmpty()) 0 else 21
    val rows = ((height - 16 - headingHeight - captionHeight) / rowHeight).coerceAtLeast(1)
    val dividerInk = (style.ink and 0x00FFFFFF) or 0x29000000
    val bodyGravity = Gravity.CENTER_VERTICAL or
        if (style.align == WidgetAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START

    return RemoteViews(context.packageName, R.layout.widget_schedule).apply {
        show(R.id.glass, surface != null)
        if (surface != null) setImageViewBitmap(R.id.glass, surface)
        show(R.id.photo_caption, caption.isNotEmpty())
        if (caption.isNotEmpty()) text(R.id.photo_caption, caption, 0xFFF2F2F4.toInt(), 10, Gravity.START, style.font)
        val horizontal = (outerPadding * density).roundToInt()
        setViewPadding(R.id.schedule_grid, horizontal, (8 * density).roundToInt(), horizontal, ((8 + captionHeight) * density).roundToInt())
        dayDividers.forEachIndexed { index, divider ->
            show(divider, index + 1 < dayCount)
            setInt(divider, "setBackgroundColor", dividerInk)
        }
        dayColumns.forEachIndexed { index, column ->
            removeAllViews(column)
            show(column, index < dayCount)
        }
        for (day in schedule.days) {
            val column = dayColumns[day.ordinal]
            val heading = SpannableString(if (columnWidth >= 87) day.label else day.compact).apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            addView(column, scheduleCell(context, style, heading, style.ink, headingSize, headingHeight,
                cellPadding, Gravity.CENTER).apply { setContentDescription(R.id.schedule_cell, day.label) })

            val items = schedule.eventsOn(day)
            val limit = if (items.size > rows && rows > 1) rows - 1 else rows
            items.take(limit).forEach { event ->
                val label = if (event.done) SpannableString(event.text).apply {
                    setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else event.text
                val cell = scheduleCell(context, style, label, event.tint.color ?: style.ink,
                    eventSize, rowHeight, cellPadding, bodyGravity)
                cell.setContentDescription(R.id.schedule_cell, if (event.done) "${event.text}, выполнено" else event.text)
                if (id != null) cell.setOnClickPendingIntent(R.id.schedule_cell, eventToggle(context, id, event.id))
                addView(column, cell)
            }
            if (items.size > limit && rows > 1) {
                val overflow = scheduleCell(context, style, "+${items.size - limit}", style.ink,
                    eventSize, rowHeight, cellPadding, bodyGravity)
                if (id != null) overflow.setOnClickPendingIntent(R.id.schedule_cell, widgetEditorIntent(context, id))
                addView(column, overflow)
            }
        }
        if (id != null) setOnClickPendingIntent(R.id.widget_root, widgetEditorIntent(context, id))
    }
}

private fun scheduleCell(
    context: Context, style: WidgetStyle, label: CharSequence, color: Int, fontSize: Int, height: Int,
    horizontalPadding: Int, gravity: Int
) = RemoteViews(context.packageName, R.layout.widget_schedule_cell).apply {
    val padding = (horizontalPadding * context.resources.displayMetrics.density).roundToInt()
    text(R.id.schedule_cell, label, color, fontSize, gravity, style.font)
    setViewPadding(R.id.schedule_cell, padding, 0, padding, 0)
    setViewLayoutHeight(R.id.schedule_cell, height.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
}
