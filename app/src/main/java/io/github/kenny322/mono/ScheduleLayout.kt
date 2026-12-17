package io.github.kenny322.mono

import kotlin.math.roundToInt

internal data class ScheduleLayout(
    val showsWeek: Boolean, val shortDate: Boolean, val horizontalPadding: Int, val verticalPadding: Int,
    val headerHeight: Int, val weekHeight: Int, val captionHeight: Int, val arrowWidth: Int,
    val dateSize: Int, val eventSize: Int, val rowHeight: Int, val eventsHeight: Int, val pageButtonMaxHeight: Int
)

internal val SCHEDULE_ROW_SPACING_RANGE = 0..24

internal fun scheduleLayout(
    width: Int, height: Int, bodySize: Int, fontScale: Float, hasCaption: Boolean, rowSpacing: Int = 0
): ScheduleLayout {
    val wide = width >= 245 && height >= 100
    val compact = width < 155 || height < 90
    val horizontalPadding = if (compact) 5 else 10
    val small = width < 180 && height >= 90
    val verticalPadding = if (height < 90 || small) 4 else 7
    val headerHeight = when {
        wide -> 32
        height < 75 -> 30
        height < 90 -> 38
        small -> 34
        else -> 48
    }
    val weekHeight = if (wide) 30 else 0
    val captionHeight = if (hasCaption && height >= 136) 17 else 0
    val eventSize = minOf(bodySize, if (compact) 11 else if (wide) 15 else 13)
    val eventsHeight = (height - 2 * verticalPadding - headerHeight - weekHeight - captionHeight).coerceAtLeast(1)
    val baseRowHeight = maxOf(19, (eventSize * fontScale.coerceAtLeast(1f) * 1.65f).roundToInt())
    val rowHeight = (baseRowHeight + rowSpacing).coerceAtMost(eventsHeight)
    val shortDate = !wide && width < 220
    val arrowWidth = ((width - horizontalPadding * 2 - 35) / 2).coerceIn(22, 48)
    return ScheduleLayout(
        showsWeek = wide, shortDate = shortDate, horizontalPadding = horizontalPadding, verticalPadding = verticalPadding,
        headerHeight = headerHeight, weekHeight = weekHeight, captionHeight = captionHeight, arrowWidth = arrowWidth,
        dateSize = if (shortDate) 10 else 13, eventSize = eventSize, rowHeight = rowHeight, eventsHeight = eventsHeight,
        pageButtonMaxHeight = if (small) 20 else 30
    )
}

internal data class SchedulePageSlice(
    val start: Int, val endExclusive: Int, val rowHeight: Int,
    val buttonHeight: Int = 0, val nextOffset: Int? = null
)

internal fun schedulePage(eventCount: Int, availableHeight: Int, rowHeight: Int, offset: Int, buttonMaxHeight: Int = 30): SchedulePageSlice {
    if (eventCount <= availableHeight / rowHeight) return SchedulePageSlice(0, eventCount, rowHeight)

    val buttonHeight = minOf(buttonMaxHeight, availableHeight / 2)
    val listHeight = availableHeight - buttonHeight
    val fittedRowHeight = minOf(rowHeight, listHeight)
    val pageSize = listHeight / fittedRowHeight
    val start = offset.coerceIn(0, eventCount - 1) / pageSize * pageSize
    val end = minOf(start + pageSize, eventCount)
    return SchedulePageSlice(start, end, fittedRowHeight, buttonHeight, if (end < eventCount) end else 0)
}
