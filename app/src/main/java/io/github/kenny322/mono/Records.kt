package io.github.kenny322.mono

import android.content.Context
import java.util.UUID

internal data class StudioRecord(val id: String, val source: WidgetStyle) {
    val kind get() = source.kind
    fun title(context: Context) = source.displayTitle(context)

    fun merge(style: WidgetStyle): WidgetStyle {
        if (style.kind != kind) return style
        return style.copy(title = source.title, note = source.note, tasks = source.tasks, recordId = id)
    }
}

internal class RecordStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("studio_records", Context.MODE_PRIVATE)

    fun list(): List<StudioRecord> = prefs.all.mapNotNull { (id, value) ->
        (value as? String)?.let { StudioRecord(id, WidgetStyle.read(it)) }
    }.sortedBy { it.title(context).lowercase() }

    fun get(id: String): StudioRecord? = prefs.getString(id, null)
        ?.let { StudioRecord(id, WidgetStyle.read(it)) }

    fun add(kind: WidgetKind) = StudioRecord(UUID.randomUUID().toString(), WidgetStyle.fresh(kind))

    fun save(record: StudioRecord) {
        synchronized(planRecordLock) {
            val previous = get(record.id)
            val saved = if (record.kind == WidgetKind.PLAN) {
                record.copy(source = record.source.copy(tasks = record.source.tasks.map {
                    if (it.done) it.copy(reminderAt = null) else it
                }))
            } else record
            prefs.edit().putString(saved.id, saved.source.serialize()).apply()
            planRecordChanged(context, previous, saved)
        }
    }

    fun detachAndDelete(id: String) {
        synchronized(planRecordLock) {
            val previous = get(id)
            val styleStore = StyleStore(context)
            allWidgetIds(context).forEach { widgetId ->
                val current = styleStore.widget(widgetId)
                if (current.recordId == id) styleStore.saveWidget(widgetId, current.copy(recordId = null))
            }
            prefs.edit().remove(id).apply()
            planRecordChanged(context, previous, null)
        }
    }
}
