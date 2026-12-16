package io.github.kenny322.mono

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class WeekDay(val label: String, val compact: String) {
    MONDAY("Понедельник", "Пн"), TUESDAY("Вторник", "Вт"), WEDNESDAY("Среда", "Ср"),
    THURSDAY("Четверг", "Чт"), FRIDAY("Пятница", "Пт"), SATURDAY("Суббота", "Сб"), SUNDAY("Воскресенье", "Вс")
}

internal enum class EventTint(val label: String, val color: Int?) {
    DEFAULT("Обычный", null), SAND("Песочный", 0xFFE1C99B.toInt()),
    SAGE("Шалфей", 0xFFA8C1AC.toInt()), BLUE("Голубой", 0xFFA5BCD3.toInt())
}

internal data class ScheduleEvent(
    val id: String, val text: String, val done: Boolean = false, val tint: EventTint = EventTint.DEFAULT
) {
    companion object {
        fun create(text: String) = ScheduleEvent(UUID.randomUUID().toString(), text)
    }
}

internal const val MAX_EVENTS_PER_DAY = 12

internal data class WeekSchedule(
    val weekends: Boolean = false,
    val events: Map<WeekDay, List<ScheduleEvent>> = emptyMap()
) {
    val days get() = if (weekends) WeekDay.entries else WeekDay.entries.take(5)

    fun eventsOn(day: WeekDay): List<ScheduleEvent> = events[day].orEmpty()

    fun withEvents(day: WeekDay, items: List<ScheduleEvent>) = copy(
        events = if (items.isEmpty()) events - day else events + (day to items)
    )

    fun toggled(id: String): WeekSchedule? {
        val day = days.firstOrNull { key -> eventsOn(key).any { it.id == id } } ?: return null
        return withEvents(day, eventsOn(day).map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    fun json() = JSONObject().put("weekends", weekends).put("events", JSONObject().apply {
        events.forEach { (day, items) ->
            put(day.name, JSONArray().apply {
                items.forEach { event ->
                    put(JSONObject().put("id", event.id).put("text", event.text)
                        .put("done", event.done).put("tint", event.tint.name))
                }
            })
        }
    })

    companion object {
        fun read(json: JSONObject?): WeekSchedule {
            if (json == null) return WeekSchedule()
            val days = json.optJSONObject("events")
            val entries = WeekDay.entries.mapNotNull { day ->
                val array = days?.optJSONArray(day.name) ?: return@mapNotNull null
                val items = (0 until minOf(array.length(), MAX_EVENTS_PER_DAY)).mapNotNull parseEvent@ { index ->
                    val event = array.optJSONObject(index) ?: return@parseEvent null
                    val id = event.optString("id")
                    val text = event.optString("text").take(100)
                    if (id.isBlank() || text.isBlank()) return@parseEvent null
                    val tint = EventTint.entries.find { it.name == event.optString("tint") } ?: EventTint.DEFAULT
                    ScheduleEvent(id, text, event.optBoolean("done"), tint)
                }
                day to items
            }.toMap()
            return WeekSchedule(json.optBoolean("weekends"), entries)
        }
    }
}

internal val scheduleSample = mapOf(
    WeekDay.MONDAY to listOf(ScheduleEvent("sample-mon", "Учёба")),
    WeekDay.WEDNESDAY to listOf(ScheduleEvent("sample-wed", "Тренировка")),
    WeekDay.FRIDAY to listOf(ScheduleEvent("sample-fri", "Встреча"))
)
