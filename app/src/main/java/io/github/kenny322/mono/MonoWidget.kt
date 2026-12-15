package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

class MonoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = StyleStore(context)
        ids.forEach { id ->
            val style = store.widget(id)
            store.saveWidget(id, style)
            updateWidget(context, manager, id, style)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) {
        updateWidget(context, manager, id, StyleStore(context).widget(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val store = StyleStore(context)
        ids.forEach(store::remove)
    }
}

class PinWidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(context)
        if (manager.getAppWidgetInfo(id)?.provider != ComponentName(context, MonoWidget::class.java)) return
        val style = intent.widgetStyle()
        StyleStore(context).saveWidget(id, style)
        updateWidget(context, manager, id, style)
    }
}

internal fun updateWidget(context: Context, manager: AppWidgetManager, id: Int, style: WidgetStyle) {
    val options = manager.getAppWidgetOptions(id)
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220).coerceAtLeast(110)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 108).coerceAtLeast(74)
    val clockLimit = when {
        width < 155 -> 31
        height < 90 -> 36
        else -> 54
    }
    val views = RemoteViews(context.packageName, R.layout.mono_widget).apply {
        setViewVisibility(R.id.glass, if (style.glass) View.VISIBLE else View.GONE)
        if (style.glass) setImageViewBitmap(R.id.glass, glassBitmap(width, height, style))
        setViewVisibility(R.id.clock, if (style.clock) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.calendar, if (style.calendar) View.VISIBLE else View.GONE)
        setTextColor(R.id.clock, style.ink.argb)
        setTextColor(R.id.calendar, style.ink.argb)
        setTextViewTextSize(R.id.clock, TypedValue.COMPLEX_UNIT_SP, minOf(style.size, clockLimit).toFloat())
        setTextViewTextSize(R.id.calendar, TypedValue.COMPLEX_UNIT_SP, if (style.clock) 13f else 17f)
        val edit = Intent(context, MainActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, id, edit, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
    }
    manager.updateAppWidget(id, views)
}
