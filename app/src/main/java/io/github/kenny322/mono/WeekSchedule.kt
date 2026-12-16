package io.github.kenny322.mono

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

internal enum class WeekDay(val label: String, val compact: String) {
    MONDAY("Понедельник", "Пн"), TUESDAY("Вторник", "Вт"), WEDNESDAY("Среда", "Ср"),
    THURSDAY("Четверг", "Чт"), FRIDAY("Пятница", "Пт"), SATURDAY("Суббота", "Сб"), SUNDAY("Воскресенье", "Вс");

    fun inWeekOf(date: LocalDate): LocalDate = date.plusDays((ordinal - of(date).ordinal).toLong())

    companion object {
        fun of(date: LocalDate) = entries[date.dayOfWeek.value - 1]
    }
}

internal enum class EventTint(val label: String, val color: Int?) {
    DEFAULT("Обычный", null), SAND("Песочный", 0xFFE1C99B.toInt()),
    SAGE("Шалфей", 0xFFA8C1AC.toInt()), BLUE("Голубой", 0xFFA5BCD3.toInt())
}

internal const val DEFAULT_EVENT_TIME = 9 * 60

internal data class ScheduleEvent(
    val id: String,
    val day: WeekDay,
    val text: String,
    val minute: Int,
    val tint: EventTint = EventTint.DEFAULT,
    val completedDates: Set<LocalDate> = emptySet()
) {
    val time get() = LocalTime.of(minute / 60, minute % 60)

    fun isDone(date: LocalDate) = date in completedDates

    companion object {
        fun create(day: WeekDay, text: String, minute: Int, tint: EventTint) =
            ScheduleEvent(UUID.randomUUID().toString(), day, text.trim().take(100), minute, tint)
    }
}

internal data class WeekSchedule(val events: List<ScheduleEvent> = emptyList()) {
    fun eventsOn(day: WeekDay) = events.filter { it.day == day }
        .sortedBy(ScheduleEvent::minute)

    fun event(id: String) = events.firstOrNull { it.id == id }

    fun save(id: String?, day: WeekDay, text: String, minute: Int, tint: EventTint): WeekSchedule {
        if (text.isBlank() || minute !in 0..1439) return this
        if (id == null) return copy(events = events + ScheduleEvent.create(day, text, minute, tint))
        return copy(events = events.map {
            if (it.id == id) it.copy(day = day, text = text.trim().take(100), minute = minute, tint = tint) else it
        })
    }

    fun remove(id: String) = copy(events = events.filterNot { it.id == id })

    fun copyTo(id: String, days: Set<WeekDay>): WeekSchedule {
        val original = event(id) ?: return this
        val copies = WeekDay.entries.filter { it != original.day && it in days }.map {
            ScheduleEvent.create(it, original.text, original.minute, original.tint)
        }
        return copy(events = events + copies)
    }

    fun toggle(id: String, date: LocalDate) = copy(events = events.map {
        if (it.id != id || it.day != WeekDay.of(date)) return@map it
        val dates = if (it.isDone(date)) it.completedDates - date else it.completedDates + date
        it.copy(completedDates = dates.sortedDescending().take(16).toSet())
    })

    fun json() = JSONArray().apply {
        events.forEach { event ->
            put(JSONObject().put("id", event.id).put("day", event.day.name).put("text", event.text)
                .put("minute", event.minute).put("tint", event.tint.name)
                .put("completed", JSONArray(event.completedDates.map(LocalDate::toString))))
        }
    }

    companion object {
        fun read(value: String): WeekSchedule {
            val array = runCatching { JSONArray(value) }.getOrNull() ?: return WeekSchedule()
            return WeekSchedule((0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val day = WeekDay.entries.find { it.name == item.optString("day") } ?: return@mapNotNull null
                val completed = item.optJSONArray("completed") ?: JSONArray()
                val dates = (0 until minOf(completed.length(), 16)).mapNotNull {
                    parseScheduleDate(completed.optString(it))
                }.toSet()
                readEvent(item, day, dates)
            }.distinctBy { it.id })
        }

        fun fromLegacy(values: List<JSONObject>, today: LocalDate): WeekSchedule {
            val events = values.flatMap { value ->
                val days = value.optJSONObject("events") ?: return@flatMap emptyList()
                WeekDay.entries.flatMap parseDay@ { day ->
                    val array = days.optJSONArray(day.name) ?: return@parseDay emptyList()
                    (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        val dates = if (item.optBoolean("done")) setOf(day.inWeekOf(today)) else emptySet()
                        readEvent(item, day, dates)
                    }
                }
            }
            return WeekSchedule(events.distinctBy { it.id })
        }

        private fun readEvent(item: JSONObject, day: WeekDay, dates: Set<LocalDate>): ScheduleEvent? {
            val id = item.optString("id")
            val text = item.optString("text").take(100)
            if (id.isBlank() || text.isBlank()) return null
            val minute = item.optInt("minute", DEFAULT_EVENT_TIME).takeIf { it in 0..1439 } ?: DEFAULT_EVENT_TIME
            val tint = EventTint.entries.find { it.name == item.optString("tint") } ?: EventTint.DEFAULT
            return ScheduleEvent(id, day, text, minute, tint, dates)
        }
    }
}

internal fun parseScheduleDate(value: String?): LocalDate? =
    value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun scheduleTime(event: ScheduleEvent, use24Hours: Boolean, locale: Locale): String =
    event.time.format(DateTimeFormatter.ofPattern(if (use24Hours) "HH:mm" else "h:mm a", locale))

internal fun moreEventsLabel(count: Int): String {
    val word = when {
        count % 100 in 11..14 -> "событий"
        count % 10 == 1 -> "событие"
        count % 10 in 2..4 -> "события"
        else -> "событий"
    }
    return "Ещё $count $word"
}

internal data class ScheduleRows(val shown: Int, val hidden: Int)

internal fun scheduleRows(eventCount: Int, availableHeight: Int, rowHeight: Int): ScheduleRows {
    val capacity = (availableHeight / rowHeight).coerceAtLeast(1)
    val shown = if (eventCount > capacity) capacity - 1 else eventCount
    return ScheduleRows(shown, eventCount - shown)
}
