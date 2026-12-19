package io.github.kenny322.mono

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate

internal class ScheduleStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("shared_schedule", Context.MODE_PRIVATE)

    fun read(widgetId: Int? = null): WeekSchedule = synchronized(lock) {
        val key = scheduleKey(widgetId)
        prefs.getString(key, null)?.let(WeekSchedule::read)
            ?: if (widgetId == null) migrate() else read().also { schedule ->
                prefs.edit().putString(key, schedule.json().toString()).apply()
            }
    }

    fun update(widgetId: Int? = null, change: (WeekSchedule) -> WeekSchedule): Boolean = synchronized(lock) {
        val before = read(widgetId)
        val after = change(before)
        if (after == before) return@synchronized false
        prefs.edit().putString(scheduleKey(widgetId), after.json().toString()).apply()
        true
    }

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    fun selection(widgetId: Int, today: LocalDate = LocalDate.now()): ScheduleSelection {
        val parts = prefs.getString("day_$widgetId", null)?.split('|', limit = 3)
        if (parts?.firstOrNull() != today.toString()) return ScheduleSelection(today)
        val date = parseScheduleDate(parts.getOrNull(1)) ?: return ScheduleSelection(today)
        val offset = parts.getOrNull(2)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return ScheduleSelection(date, offset)
    }

    fun select(widgetId: Int, selection: ScheduleSelection, today: LocalDate = LocalDate.now()) {
        prefs.edit().putString("day_$widgetId", "$today|${selection.date}|${selection.offset}").apply()
    }

    fun forgetSelection(widgetId: Int) {
        prefs.edit().remove("day_$widgetId").remove(scheduleKey(widgetId)).apply()
    }

    private fun migrate(): WeekSchedule {
        val styles = appContext.getSharedPreferences("widget_styles", Context.MODE_PRIVATE)
        val legacy = styles.all.entries.sortedWith(compareBy({ !it.key.startsWith("widget_") }, { it.key }))
            .mapNotNull { (key, value) ->
                if (key != "draft" && !key.startsWith("widget_") && !key.startsWith("draft_") && !key.startsWith("preset_")) {
                    return@mapNotNull null
                }
                (value as? String)?.let { runCatching { JSONObject(it).optJSONObject("schedule") }.getOrNull() }
            }
        val schedule = WeekSchedule.fromLegacy(legacy, LocalDate.now())
        prefs.edit().putString(SCHEDULE, schedule.json().toString()).commit()
        return schedule
    }

    companion object {
        private const val SCHEDULE = "events"
        fun scheduleKey(widgetId: Int?) = if (widgetId == null) SCHEDULE else "${SCHEDULE}_$widgetId"
        private val lock = Any()
    }
}

internal data class ScheduleSelection(val date: LocalDate, val offset: Int = 0)
