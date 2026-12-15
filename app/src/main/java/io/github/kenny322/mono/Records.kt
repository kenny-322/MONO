package io.github.kenny322.mono

import android.content.Context
import java.util.UUID

internal data class StudioRecord(val id: String, val source: WidgetStyle) {
    val kind get() = source.kind
    val title get() = source.displayTitle

    fun merge(style: WidgetStyle): WidgetStyle {
        if (style.kind != kind) return style
        return style.copy(title = source.title, note = source.note, tasks = source.tasks, recordId = id)
    }
}

internal class RecordStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("studio_records", Context.MODE_PRIVATE)

    fun list(): List<StudioRecord> = prefs.all.mapNotNull { (id, value) ->
        (value as? String)?.let { StudioRecord(id, WidgetStyle.read(it)) }
    }.sortedBy { it.title.lowercase() }

    fun get(id: String): StudioRecord? = prefs.getString(id, null)
        ?.let { StudioRecord(id, WidgetStyle.read(it)) }

    fun add(kind: WidgetKind) = StudioRecord(UUID.randomUUID().toString(), WidgetStyle.fresh(kind))

    fun save(record: StudioRecord) {
        prefs.edit().putString(record.id, record.source.serialize()).apply()
    }

    fun detachAndDelete(id: String) {
        val styleStore = StyleStore(context)
        allWidgetIds(context).forEach { widgetId ->
            val current = styleStore.widget(widgetId)
            if (current.recordId == id) styleStore.saveWidget(widgetId, current.copy(recordId = null))
        }
        prefs.edit().remove(id).apply()
    }
}
