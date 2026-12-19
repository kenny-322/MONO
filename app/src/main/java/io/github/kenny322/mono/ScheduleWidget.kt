package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.util.TypedValue
import android.util.DisplayMetrics
import android.view.Gravity
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal const val EXTRA_SCHEDULE_DAY_PICKER = "io.github.kenny322.mono.SCHEDULE_DAY_PICKER"
internal const val EXTRA_SCHEDULE_DAY = "io.github.kenny322.mono.SCHEDULE_DAY"
internal const val EXTRA_SCHEDULE_STEP = "io.github.kenny322.mono.SCHEDULE_STEP"
internal const val EXTRA_SCHEDULE_EVENT = "io.github.kenny322.mono.SCHEDULE_EVENT"
internal const val EXTRA_SCHEDULE_OFFSET = "io.github.kenny322.mono.SCHEDULE_OFFSET"

private fun scheduleAction(
    context: Context, id: Int, date: LocalDate? = null, step: Int = 0, eventId: String? = null,
    offset: Int? = null
): PendingIntent {
    val action = when {
        eventId != null -> "event/$date/$eventId"
        offset != null -> "page/$date/$offset"
        step != 0 -> "step/$step"
        else -> "day/$date"
    }
    val intent = Intent(context, ScheduleActionReceiver::class.java)
        .setData(Uri.parse("mono://schedule/$id/$action"))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(EXTRA_SCHEDULE_STEP, step)
    if (date != null) intent.putExtra(EXTRA_SCHEDULE_DAY, date.toString())
    if (eventId != null) intent.putExtra(EXTRA_SCHEDULE_EVENT, eventId)
    if (offset != null) intent.putExtra(EXTRA_SCHEDULE_OFFSET, offset)
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun scheduleWidgetViews(
    context: Context, style: WidgetStyle, width: Int, height: Int, id: Int?, surface: Bitmap?,
    caption: String, preview: SchedulePreview? = null
): RemoteViews {
    val store = ScheduleStore(context)
    val today = LocalDate.now()
    val schedule = preview?.schedule ?: store.read(id)
    val selection = id?.let { store.selection(it, today) }
    val date = preview?.date ?: selection?.date ?: today
    val day = WeekDay.of(date)
    val locale = context.studioDateLocale
    val use24Hours = uses24HourClock(context, SettingsStore(context).read().clock)
    val header = style.partStyle(WidgetPart.DATE)
    val week = style.partStyle(WidgetPart.WEEK)
    val rows = style.partStyle(WidgetPart.EVENTS)
    val labelStyle = style.partStyle(WidgetPart.CAPTION)
    val layout = scheduleLayout(width, height, rows.bodySize, context.resources.configuration.fontScale, caption.isNotEmpty(), style.scheduleRowSpacing)
    val events = schedule.eventsOn(day)
    val page = schedulePage(events.size, layout.eventsHeight, layout.rowHeight, selection?.offset ?: 0, layout.pageButtonMaxHeight)
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val pageTextSize = layout.eventSize.coerceAtMost((page.rowHeight / (fontScale * 1.25f)).toInt().coerceAtLeast(1))
    val dateText = date.format(DateTimeFormatter.ofPattern(if (layout.shortDate) "dd.MM" else "d MMMM", locale))
    val heading = if (layout.showsWeek) "${context.getString(day.label)}, $dateText"
        else "${context.getString(if (layout.shortDate) day.compact else day.label)}\n$dateText"

    return RemoteViews(context.packageName, R.layout.widget_schedule).apply {
        show(R.id.glass, surface != null)
        if (surface != null) setImageViewBitmap(R.id.glass, surface)
        val metrics = context.resources.displayMetrics
        val horizontal = metrics.pixels(layout.horizontalPadding)
        val vertical = metrics.pixels(layout.verticalPadding)
        place(context, R.id.schedule_date, style, WidgetPart.DATE)
        place(context, R.id.schedule_week, style, WidgetPart.WEEK)
        place(context, R.id.schedule_events, style, WidgetPart.EVENTS)
        place(context, R.id.photo_caption, style, WidgetPart.CAPTION)
        setViewPadding(R.id.schedule_layout, horizontal, vertical, horizontal, vertical)
        val headerHeight = metrics.pixels(layout.headerHeight)
        setInt(R.id.schedule_date, "setHeight", headerHeight)
        text(R.id.schedule_date, heading, header.ink, style.partText(WidgetPart.DATE).size(layout.dateSize), Gravity.CENTER, header.font)
        setContentDescription(R.id.schedule_date, context.getString(R.string.pick_day_description, context.getString(day.label), dateText))
        show(R.id.schedule_previous, !layout.showsWeek)
        show(R.id.schedule_next, !layout.showsWeek)
        if (!layout.showsWeek) {
            val touchWidth = metrics.pixels(layout.arrowWidth)
            setInt(R.id.schedule_previous, "setWidth", touchWidth)
            setInt(R.id.schedule_next, "setWidth", touchWidth)
            setInt(R.id.schedule_previous, "setHeight", headerHeight)
            setInt(R.id.schedule_next, "setHeight", headerHeight)
            text(R.id.schedule_previous, "‹", style.ink, 17, Gravity.CENTER, style.font)
            text(R.id.schedule_next, "›", style.ink, 17, Gravity.CENTER, style.font)
            setContentDescription(R.id.schedule_previous, context.getString(R.string.previous_day))
            setContentDescription(R.id.schedule_next, context.getString(R.string.next_day))
            if (id != null) {
                setOnClickPendingIntent(R.id.schedule_previous, scheduleAction(context, id, step = -1))
                setOnClickPendingIntent(R.id.schedule_next, scheduleAction(context, id, step = 1))
            }
        }
        show(R.id.schedule_week, layout.showsWeek)
        removeAllViews(R.id.schedule_week)
        if (layout.showsWeek) {
            val weekHeight = metrics.pixels(layout.weekHeight)
            WeekDay.entries.forEach { option ->
                val candidate = option.inWeekOf(date)
                val cell = RemoteViews(context.packageName, R.layout.widget_schedule_cell).apply {
                    setInt(R.id.schedule_day, "setHeight", weekHeight)
                    text(R.id.schedule_day, context.getString(option.compact), week.ink, style.partText(WidgetPart.WEEK).size(12), Gravity.CENTER, week.font)
                    if (candidate == date) {
                        setInt(R.id.schedule_day, "setBackgroundResource", R.drawable.schedule_selected_day)
                    }
                    setContentDescription(R.id.schedule_day, context.getString(option.label))
                    if (id != null) setOnClickPendingIntent(R.id.schedule_day, scheduleAction(context, id, date = candidate))
                }
                addView(R.id.schedule_week, cell)
            }
        }

        removeAllViews(R.id.schedule_events)
        if (events.isEmpty()) {
            addView(R.id.schedule_events, scheduleMessage(context, rows, context.getString(R.string.no_events), layout.eventSize, layout.rowHeight))
        }
        events.subList(page.start, page.endExclusive).forEach { event ->
            val eventTime = if (event.showTime) scheduleTime(event, use24Hours, locale) else null
            val done = event.isDone(date)
            val label = if (done) SpannableString(event.text).apply {
                setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else event.text
            val row = RemoteViews(context.packageName, R.layout.widget_schedule_event).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setViewLayoutHeight(R.id.schedule_event, page.rowHeight.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                } else {
                    val rowHeight = metrics.pixels(page.rowHeight)
                    setInt(R.id.schedule_event, "setMinimumHeight", rowHeight)
                    setInt(R.id.event_time, "setHeight", rowHeight)
                    setInt(R.id.event_label, "setHeight", rowHeight)
                }
                setInt(R.id.event_indicator, "setColorFilter", event.tint.color ?: style.ink)
                show(R.id.event_time, eventTime != null)
                if (eventTime != null) text(R.id.event_time, eventTime, rows.ink, pageTextSize, Gravity.START, rows.font)
                text(R.id.event_label, label, rows.ink, pageTextSize, Gravity.START, rows.font)
                val description = when {
                    done && eventTime != null -> context.getString(R.string.completed_event_description, eventTime, event.text)
                    done -> "${event.text}, ${context.getString(R.string.completed)}"
                    eventTime != null -> "$eventTime, ${event.text}"
                    else -> event.text
                }
                setContentDescription(R.id.schedule_event, description)
                if (id != null) setOnClickPendingIntent(R.id.schedule_event, scheduleAction(context, id, date, eventId = event.id))
            }
            addView(R.id.schedule_events, row)
        }
        show(R.id.schedule_next_page, page.nextOffset != null)
        if (page.nextOffset != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setViewLayoutHeight(R.id.schedule_next_page, page.buttonHeight.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            } else {
                val buttonHeight = metrics.pixels(page.buttonHeight)
                setInt(R.id.schedule_next_page, "setMinimumHeight", buttonHeight)
                setInt(R.id.schedule_next_page, "setMaxHeight", buttonHeight)
            }
            setInt(R.id.schedule_next_page, "setColorFilter", style.ink)
            val label = if (page.nextOffset == 0) R.string.schedule_first_page else R.string.schedule_next_page
            setContentDescription(R.id.schedule_next_page, context.getString(label))
            if (id != null) {
                setOnClickPendingIntent(R.id.schedule_next_page, scheduleAction(context, id, date, offset = page.nextOffset))
            }
        }

        show(R.id.photo_caption, layout.captionHeight > 0)
        if (layout.captionHeight > 0) {
            setInt(R.id.photo_caption, "setHeight", metrics.pixels(layout.captionHeight))
            text(R.id.photo_caption, caption, labelStyle.ink, style.partText(WidgetPart.CAPTION).size(10), Gravity.START, labelStyle.font)
        }
        if (id != null) {
            setOnClickPendingIntent(R.id.widget_root, widgetShortcut(context, id, WidgetShortcut.SCHEDULE))
            setOnClickPendingIntent(R.id.schedule_date, widgetShortcut(context, id, WidgetShortcut.SCHEDULE))
        }
    }
}

private fun scheduleMessage(
    context: Context, style: WidgetStyle, message: String, size: Int, height: Int
) = RemoteViews(context.packageName, R.layout.widget_line).apply {
    text(R.id.line, message, style.ink, size, Gravity.CENTER_VERTICAL or Gravity.START, style.font)
    setViewPadding(R.id.line, 0, 0, 0, 0)
    setInt(R.id.line, "setHeight", context.resources.displayMetrics.pixels(height))
    setInt(R.id.line, "setMaxLines", 1)
}

private fun DisplayMetrics.pixels(dp: Int): Int = (dp * density).roundToInt()

internal data class SchedulePreview(val schedule: WeekSchedule, val date: LocalDate)
