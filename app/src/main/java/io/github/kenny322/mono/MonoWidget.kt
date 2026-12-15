package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

open class MonoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        enqueue(goAsync()) {
            val store = StyleStore(context)
            ids.forEach { id ->
                val format = providerFormat(context, id) ?: return@forEach
                val style = store.widget(id, store.draft(format))
                store.saveWidget(id, style)
                updateWidget(context, manager, id, style)
            }
            scheduleRefresh(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) {
        enqueue(goAsync()) {
            val format = providerFormat(context, id) ?: return@enqueue
            val store = StyleStore(context)
            updateWidget(context, manager, id, store.widget(id, store.draft(format)))
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        enqueue(goAsync()) {
            val store = StyleStore(context)
            ids.forEach(store::remove)
            scheduleRefresh(context)
        }
    }
}

class SmallMonoWidget : MonoWidget()
class LargeMonoWidget : MonoWidget()

class PinWidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (providerFormat(context, id) == null) return
        val style = WidgetStyle.read(intent.getStringExtra(EXTRA_STYLE))
        enqueue(goAsync()) { saveAndRefresh(context, id, style) }
    }
}

class PlanToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val itemId = intent.getStringExtra(EXTRA_TASK) ?: return
        if (providerFormat(context, id) == null) return
        enqueue(goAsync()) {
            val store = StyleStore(context)
            val style = store.widget(id)
            if (style.tasks.none { it.id == itemId }) return@enqueue
            saveAndRefresh(context, id, style.copy(tasks = style.tasks.map {
                if (it.id == itemId) it.copy(done = !it.done) else it
            }))
        }
    }
}

class WidgetRefreshWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val context = applicationContext
        val store = StyleStore(context)
        val manager = AppWidgetManager.getInstance(context)
        allWidgetIds(context).forEach { id ->
            val style = store.widget(id)
            if (style.kind != WidgetKind.PHOTO && (style.battery || style.monthGrid)) {
                updateWidget(context, manager, id, style)
            }
        }
        return Result.success()
    }
}

private const val REFRESH_WORK = "mono_widget_refresh"
private const val EXTRA_TASK = "io.github.kenny322.mono.TASK"
private val widgetExecutor = Executors.newSingleThreadExecutor()

private fun enqueue(result: BroadcastReceiver.PendingResult?, callback: () -> Unit) {
    widgetExecutor.execute {
        try {
            callback()
        } finally {
            result?.finish()
        }
    }
}

private fun scheduleRefresh(context: Context) {
    val work = WorkManager.getInstance(context)
    val store = StyleStore(context)
    val active = allWidgetIds(context).any { id ->
        val style = store.widget(id)
        style.kind != WidgetKind.PHOTO && (style.battery || style.monthGrid)
    }
    if (active) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(REFRESH_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    } else {
        work.cancelUniqueWork(REFRESH_WORK)
    }
}

internal fun applyWidgetStyle(context: Context, id: Int, style: WidgetStyle) {
    // Commit the new style before putting the configuration result into the launcher.
    StyleStore(context).saveWidget(id, style)
    enqueue(null) {
        val current = StyleStore(context).widget(id)
        updateWidget(context, AppWidgetManager.getInstance(context), id, current)
        scheduleRefresh(context)
    }
}

private fun saveAndRefresh(context: Context, id: Int, style: WidgetStyle) {
    StyleStore(context).saveWidget(id, style)
    updateWidget(context, AppWidgetManager.getInstance(context), id, style)
    scheduleRefresh(context)
}

internal fun requestWidgetPin(context: Context, style: WidgetStyle): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val intent = Intent(context, PinWidgetReceiver::class.java)
        .setData(Uri.parse("mono://pin/${UUID.randomUUID()}"))
        .putExtra(EXTRA_STYLE, style.serialize())
    val callback = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
    val requested = runCatching { manager.requestPinAppWidget(style.format.provider(context), null, callback) }.getOrDefault(false)
    if (!requested) callback.cancel()
    return requested
}

private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int, style: WidgetStyle) {
    val options = manager.getAppWidgetOptions(id)
    val sizes = launcherSizes(options)
    val portrait = sizes.minByOrNull { it.width } ?: SizeF(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, style.format.width).toFloat(),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, style.format.height).toFloat()
    )
    val landscape = sizes.maxByOrNull { it.width } ?: SizeF(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, style.format.width).toFloat(),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, style.format.height).toFloat()
    )
    fun render(size: SizeF) = widgetViews(
        context, style, size.width.roundToInt().coerceIn(90, 1100),
        size.height.roundToInt().coerceIn(65, 1100), id
    )
    val portraitViews = render(portrait)
    val views = if (portrait == landscape) portraitViews else RemoteViews(render(landscape), portraitViews)
    manager.updateAppWidget(id, views)
}

@Suppress("DEPRECATION")
private fun launcherSizes(options: Bundle): List<SizeF> =
    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        .filter { it.width > 0 && it.height > 0 }

internal fun widgetViews(context: Context, style: WidgetStyle, width: Int, height: Int, id: Int? = null): RemoteViews {
    val surface = widgetSurface(context, width, height, style)
    val withClock = style.clock && style.kind in setOf(WidgetKind.CLOCK, WidgetKind.BOARD)
    val withDate = style.calendar && style.kind in setOf(WidgetKind.CLOCK, WidgetKind.CALENDAR, WidgetKind.BOARD)
    val withContent = style.kind != WidgetKind.PHOTO
    val battery = if (withContent && style.battery && width >= 180 && height >= 90) batteryPercent(context) else null
    val isPlan = style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD
    val withProgress = withContent && style.progress && isPlan && width >= 170 && height >= 120
    val withMonth = withDate && style.monthGrid && height >= if (withClock) 220 else 145
    val heading = when (style.kind) {
        WidgetKind.PLAN, WidgetKind.NOTE -> style.displayTitle
        WidgetKind.BOARD -> if (!withClock && !withDate) style.displayTitle else ""
        else -> ""
    }
    val gravity = if (style.align == WidgetAlign.CENTER) Gravity.CENTER else Gravity.START
    val headerWidth = width - if (battery == null) 28 else 85
    val use24h = android.text.format.DateFormat.is24HourFormat(context)
    val clockLimit = minOf((headerWidth / if (use24h) 2.8f else 4.1f).toInt(), height / 2).coerceAtLeast(18)
    val timeSize = minOf(style.size, clockLimit)
    val dateSize = if (withClock) minOf(style.bodySize, 17) else style.bodySize
    return RemoteViews(context.packageName, R.layout.mono_widget).apply {
        show(R.id.glass, surface != null)
        if (surface != null) setImageViewBitmap(R.id.glass, surface)
        show(R.id.content, withContent)
        show(R.id.heading, heading.isNotBlank())
        text(R.id.heading, heading, style.ink, minOf(style.bodySize + 2, 22), gravity)
        show(R.id.clock, withClock)
        text(R.id.clock, null, style.ink, timeSize, gravity)
        show(R.id.calendar, withDate)
        text(R.id.calendar, null, style.ink, dateSize, gravity)
        show(R.id.battery, battery != null)
        if (battery != null) {
            text(R.id.battery, "$battery%", style.ink, 12, Gravity.START)
            setContentDescription(R.id.battery, "Заряд $battery процентов")
            val inset = (58 * context.resources.displayMetrics.density).toInt()
            setViewPadding(R.id.header, 0, 0, inset, 0)
        }

        show(R.id.month, withMonth)
        if (withMonth) {
            val today = LocalDate.now()
            setImageViewBitmap(R.id.month, monthBitmap(width, style.ink, today))
            setContentDescription(R.id.month, today.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()))
        }
        show(R.id.progress, withProgress)
        if (withProgress) {
            text(R.id.progress, "Выполнено ${style.tasks.count { it.done }} из ${style.tasks.size}", style.ink, 12, gravity)
        }

        removeAllViews(R.id.body)
        var freeHeight = height - 14 - (if (withClock) timeSize + 4 else 0) -
            (if (withDate) dateSize * 2 + 4 else 0) - (if (heading.isNotBlank()) 25 else 0) -
            (if (withProgress) 21 else 0) - (if (withMonth) 110 else 0)
        val rowHeight = style.bodySize + 7
        if (style.kind == WidgetKind.NOTE || (style.kind == WidgetKind.BOARD && style.note.isNotBlank() && freeHeight >= rowHeight)) {
            val lines = (freeHeight / rowHeight).coerceIn(1, if (style.kind == WidgetKind.BOARD) 2 else 10)
            val note = style.note.ifBlank { "Нажми, чтобы добавить заметку" }
            addView(R.id.body, line(context, note, style, gravity, lines))
            freeHeight -= note.lines().size.coerceAtMost(lines) * rowHeight
        }
        if (isPlan && (style.kind == WidgetKind.PLAN || freeHeight >= rowHeight)) {
            val limit = (freeHeight / rowHeight).coerceIn(1, 8)
            val items = style.tasks.take(limit)
            if (items.isEmpty() && style.kind == WidgetKind.PLAN) {
                addView(R.id.body, line(context, "Нажми, чтобы добавить задачу", style, gravity, 2))
            }
            items.forEach { item ->
                val label = (if (item.done) "✓  " else "○  ") + item.text
                val styledLabel = if (item.done) SpannableString(label).apply {
                    setSpan(StrikethroughSpan(), 3, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else label
                val row = line(context, styledLabel, style, gravity, 1)
                if (id != null) {
                    val toggle = Intent(context, PlanToggleReceiver::class.java)
                        .setData(Uri.parse("mono://task/$id/${item.id}"))
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(EXTRA_TASK, item.id)
                    row.setOnClickPendingIntent(R.id.line, PendingIntent.getBroadcast(
                        context, 0, toggle, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    ))
                }
                addView(R.id.body, row)
            }
        }
        if (id != null) {
            val edit = Intent(context, MainActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                context, id, edit, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
        }
    }
}

private fun RemoteViews.show(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)

private fun RemoteViews.text(id: Int, value: CharSequence?, ink: Int, size: Int, gravity: Int) {
    if (value != null) setTextViewText(id, value)
    setTextColor(id, ink)
    setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size.toFloat())
    setInt(id, "setGravity", gravity)
}

private fun line(context: Context, label: CharSequence, style: WidgetStyle, gravity: Int, lines: Int) =
    RemoteViews(context.packageName, R.layout.widget_line).apply {
        text(R.id.line, label, style.ink, style.bodySize, gravity)
        setInt(R.id.line, "setMaxLines", lines)
    }

private fun batteryPercent(context: Context): Int? =
    context.getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }

private fun monthBitmap(widthDp: Int, ink: Int, date: LocalDate): Bitmap {
    val width = ((widthDp - 28) * 2).coerceIn(120, 600)
    val height = 208
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 21f; color = ink }
    val monthStart = date.withDayOfMonth(1)
    val cell = width / 7f
    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEachIndexed { index, label ->
        paint.alpha = 160
        canvas.drawText(label, cell * (index + .5f), 21f, paint)
    }
    for (day in 1..date.lengthOfMonth()) {
        val position = monthStart.dayOfWeek.value - 1 + day - 1
        val x = cell * (position % 7 + .5f)
        val y = 52f + position / 7 * 28
        paint.alpha = 255
        if (day == date.dayOfMonth) {
            paint.alpha = 65
            canvas.drawCircle(x, y - 7f, 14f, paint)
            paint.alpha = 255
        }
        paint.typeface = if (day == date.dayOfMonth) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        canvas.drawText(day.toString(), x, y, paint)
    }
    return bitmap
}
