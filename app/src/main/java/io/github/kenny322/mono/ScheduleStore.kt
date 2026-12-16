package io.github.kenny322.mono

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate

internal class ScheduleStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("shared_schedule", Context.MODE_PRIVATE)

    fun read(): WeekSchedule = synchronized(lock) {
        prefs.getString(SCHEDULE, null)?.let(WeekSchedule::read) ?: migrate()
    }

    fun update(change: (WeekSchedule) -> WeekSchedule): Boolean = synchronized(lock) {
        val before = read()
        val after = change(before)
        if (after == before) return@synchronized false
        prefs.edit().putString(SCHEDULE, after.json().toString()).apply()
        true
    }

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    fun selectedDate(widgetId: Int, today: LocalDate = LocalDate.now()): LocalDate {
        val parts = prefs.getString("day_$widgetId", null)?.split('|', limit = 2)
        return if (parts?.firstOrNull() == today.toString()) parseScheduleDate(parts.getOrNull(1)) ?: today else today
    }

    fun select(widgetId: Int, date: LocalDate, today: LocalDate = LocalDate.now()) {
        prefs.edit().putString("day_$widgetId", "$today|$date").apply()
    }

    fun forgetSelection(widgetId: Int) {
        prefs.edit().remove("day_$widgetId").apply()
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
        const val SCHEDULE = "events"
        private val lock = Any()
    }
}
