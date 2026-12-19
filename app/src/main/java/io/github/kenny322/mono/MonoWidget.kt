package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetHost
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
import android.os.Build
import android.os.BatteryManager
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.Layout
import android.text.style.AlignmentSpan
import android.text.style.StrikethroughSpan
import android.text.style.TypefaceSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.text.DateFormatSymbols
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

open class MonoWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            enqueue(goAsync()) {
                refreshVisibleWidgets(context)
                scheduleRefresh(context)
            }
        } else {
            super.onReceive(context, intent)
        }
    }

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
            val scheduleStore = ScheduleStore(context)
            ids.forEach { id ->
                if (store.widget(id).kind == WidgetKind.SCHEDULE) scheduleStore.read(id)
                store.remove(id)
                scheduleStore.forgetSelection(id)
            }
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
            val updated = style.copy(tasks = style.tasks.map {
                if (it.id == itemId) it.copy(done = !it.done) else it
            })
            if (updated.recordId != null) {
                RecordStore(context).save(StudioRecord(updated.recordId, updated.copy(recordId = null)))
                refreshVisibleWidgets(context)
            } else {
                saveAndRefresh(context, id, updated)
            }
        }
    }
}

class ScheduleActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (providerFormat(context, id) == null) return
        val event = intent.getStringExtra(EXTRA_SCHEDULE_EVENT)
        val day = parseScheduleDate(intent.getStringExtra(EXTRA_SCHEDULE_DAY))
        val step = intent.getIntExtra(EXTRA_SCHEDULE_STEP, 0)
        val offset = intent.getIntExtra(EXTRA_SCHEDULE_OFFSET, -1)
        enqueue(goAsync()) {
            val style = StyleStore(context).widget(id)
            if (style.kind != WidgetKind.SCHEDULE) return@enqueue
            val store = ScheduleStore(context)
            if (event != null && day != null) {
                if (store.update(id) { it.toggle(event, day) }) refreshWidgets(context) { it.kind == WidgetKind.SCHEDULE }
            } else {
                val today = LocalDate.now()
                val current = store.selection(id, today)
                val selection = when {
                    offset >= 0 -> current.copy(offset = offset).takeIf { day == current.date }
                    step == -1 || step == 1 -> ScheduleSelection(current.date.plusDays(step.toLong()))
                    day != null -> ScheduleSelection(day)
                    else -> null
                }
                if (selection == null) return@enqueue
                store.select(id, selection, today)
                updateWidget(context, AppWidgetManager.getInstance(context), id, style)
            }
        }
    }
}

internal fun refreshScheduleWidgets(context: Context) {
    enqueue(null) { refreshWidgets(context) { it.kind == WidgetKind.SCHEDULE } }
}

class WidgetRefreshWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val context = applicationContext
        val settings = SettingsStore(context).read()
        val store = StyleStore(context)
        if (settings.background && allWidgetIds(context).any { store.widget(it).hasWeather }) {
            WeatherStore(context).refresh(settings.city)
        }
        widgetExecutor.submit { refreshWidgets(context, ::needsRefresh) }.get()
        return Result.success()
    }
}

class WidgetDateWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (System.currentTimeMillis() < inputData.getLong("midnight", 0L)) return Result.retry()
        widgetExecutor.submit {
            refreshWidgets(applicationContext, ::needsDateRefresh)
            scheduleDateRefresh(applicationContext)
        }.get()
        return Result.success()
    }
}

private const val DATE_WORK_TAG = "mono_widget_date"

private fun needsDateRefresh(style: WidgetStyle) = style.showsDate || style.kind == WidgetKind.SCHEDULE

private fun scheduleDateRefresh(context: Context) {
    val store = StyleStore(context)
    val work = WorkManager.getInstance(context)
    if (allWidgetIds(context).none { needsDateRefresh(store.widget(it)) }) {
        work.cancelAllWorkByTag(DATE_WORK_TAG)
        return
    }

    val now = ZonedDateTime.now()
    val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    val delay = Duration.between(now, next).toMillis().coerceAtLeast(1L)
    val request = OneTimeWorkRequestBuilder<WidgetDateWorker>()
        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("midnight" to next.toInstant().toEpochMilli()))
        .addTag(DATE_WORK_TAG).build()
    work.enqueueUniqueWork("${DATE_WORK_TAG}_${next.toEpochSecond()}", ExistingWorkPolicy.KEEP, request)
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

private fun needsRefresh(style: WidgetStyle) = style.battery || style.monthGrid ||
    (style.photoEnabled && style.photos.size > 1) || style.hasWeather

private fun scheduleRefresh(context: Context) {
    scheduleDateRefresh(context)
    val settings = SettingsStore(context).read()
    val work = WorkManager.getInstance(context)
    val store = StyleStore(context)
    val active = settings.background && allWidgetIds(context).any { needsRefresh(store.widget(it)) }
    if (active) {
        val period = settings.photoInterval.toLong().coerceAtMost(30L)
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(period, TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(REFRESH_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    } else {
        work.cancelUniqueWork(REFRESH_WORK)
        if (!settings.background) work.cancelUniqueWork("mono_weather_now")
    }
}

internal fun requestWeatherRefresh(context: Context) {
    val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
    WorkManager.getInstance(context).enqueueUniqueWork("mono_weather_now", ExistingWorkPolicy.REPLACE, request)
}

private fun refreshVisibleWidgets(context: Context) = refreshWidgets(context) { true }

private fun refreshWidgets(context: Context, include: (WidgetStyle) -> Boolean) {
    val store = StyleStore(context)
    val manager = AppWidgetManager.getInstance(context)
    allWidgetIds(context).forEach { id ->
        val style = store.widget(id)
        if (include(style)) updateWidget(context, manager, id, style)
    }
}

internal fun refreshStudioWidgets(context: Context) {
    enqueue(null) {
        refreshVisibleWidgets(context)
        scheduleRefresh(context)
    }
}

internal fun applyWidgetStyle(context: Context, id: Int, style: WidgetStyle) {
    // Commit the new style before putting the configuration result into the launcher.
    StyleStore(context).saveWidget(id, style)
    if (style.hasWeather && SettingsStore(context).read().background) requestWeatherRefresh(context)
    enqueue(null) {
        val current = StyleStore(context).widget(id)
        updateWidget(context, AppWidgetManager.getInstance(context), id, current)
        scheduleRefresh(context)
    }
}

private fun saveAndRefresh(context: Context, id: Int, style: WidgetStyle) {
    StyleStore(context).saveWidget(id, style)
    if (style.hasWeather && SettingsStore(context).read().background) requestWeatherRefresh(context)
    updateWidget(context, AppWidgetManager.getInstance(context), id, style)
    scheduleRefresh(context)
}

internal fun removeInstalledWidget(context: Context, id: Int): Boolean {
    if (providerFormat(context, id) == null) return id !in allWidgetIds(context)
    // The Android widget service accepts deletion for IDs owned by this provider.
    // Recheck the binding since vendor launchers can implement removal differently.
    val removed = runCatching {
        AppWidgetHost(context, 0).deleteAppWidgetId(id)
        id !in allWidgetIds(context)
    }.getOrDefault(false)
    if (removed) enqueue(null) {
        StyleStore(context).remove(id)
        ScheduleStore(context).forgetSelection(id)
        scheduleRefresh(context)
    }
    return removed
}

internal fun requestWidgetPin(context: Context, style: WidgetStyle): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val intent = Intent(context, PinWidgetReceiver::class.java)
        .setData(Uri.parse("mono://pin/${UUID.randomUUID()}"))
        .putExtra(EXTRA_STYLE, style.serialize())
    val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    val callback = PendingIntent.getBroadcast(context, 0, intent, mutableFlag or PendingIntent.FLAG_ONE_SHOT)
    val requested = runCatching { manager.requestPinAppWidget(style.format.provider(context), null, callback) }.getOrDefault(false)
    if (!requested) callback.cancel()
    return requested
}

private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int, style: WidgetStyle) {
    val options = manager.getAppWidgetOptions(id)
    val sizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launcherSizes(options) else emptyList()
    val portrait = sizes.minByOrNull { it.width } ?: SizeF(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, style.format.width).toFloat(),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, style.format.height).toFloat()
    )
    val landscape = sizes.maxByOrNull { it.width } ?: SizeF(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, style.format.width).toFloat(),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, style.format.height).toFloat()
    )
    val localized = SettingsStore(context).language().applyTo(context)
    fun render(size: SizeF) = widgetViews(
        localized, style, size.width.roundToInt().coerceIn(90, 1100),
        size.height.roundToInt().coerceIn(65, 1100), id
    )
    val portraitViews = render(portrait)
    val views = if (portrait == landscape) portraitViews else RemoteViews(render(landscape), portraitViews)
    manager.updateAppWidget(id, views)
}

@Suppress("DEPRECATION")
@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun launcherSizes(options: Bundle): List<SizeF> =
    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        .filter { it.width > 0 && it.height > 0 }

internal fun widgetViews(
    context: Context, style: WidgetStyle, width: Int, height: Int, id: Int? = null, schedulePreview: SchedulePreview? = null
): RemoteViews {
    val settings = SettingsStore(context).read()
    val shownPhoto = if (settings.background && id != null) style.activePhoto(settings.photoInterval) else style.photo
    val surface = widgetSurface(context, width, height, style, shownPhoto)
    val caption = if (settings.photoCaption && shownPhoto != null) {
        listOfNotNull(PhotoFiles(context).date(shownPhoto), style.photoPlace.takeIf(String::isNotBlank)).joinToString(" · ")
    } else ""
    if (style.kind == WidgetKind.SCHEDULE) {
        return scheduleWidgetViews(context, style, width, height, id, surface, caption, schedulePreview)
    }
    val weather = if (style.hasWeather) WeatherStore(context).cached(settings.city) else null
    val withClock = style.clock && style.kind in clockKinds
    val withDate = style.showsDate
    val compactWeather = style.clockWeather && style.kind in clockKinds
    val weatherSide = compactWeather && (withClock || withDate) && width >= 225
    val weatherBelow = compactWeather && !weatherSide
    val withContent = style.kind != WidgetKind.PHOTO
    val battery = if (withContent && style.battery && width >= 180 && height >= 90) batteryPercent(context) else null
    val isPlan = style.kind == WidgetKind.PLAN || style.kind == WidgetKind.BOARD
    val withProgress = withContent && style.progress && isPlan && width >= 170 && height >= 120
    val withMonth = withDate && style.monthGrid && height >= if (withClock) 220 else 145
    val heading = when (style.kind) {
        WidgetKind.WEATHER -> settings.city.displayName(context)
        else -> ""
    }
    val gravity = if (style.align == WidgetAlign.CENTER) Gravity.CENTER else Gravity.START
    val use24h = uses24HourClock(context, settings.clock)
    val forecast = style.partStyle(WidgetPart.WEATHER)
    val weatherText = style.partText(WidgetPart.WEATHER)
    val city = style.partStyle(WidgetPart.CITY)
    val citySize = style.partText(WidgetPart.CITY).size(minOf(style.bodySize + 2, 22))
    val progress = style.partStyle(WidgetPart.PROGRESS)
    val progressSize = style.partText(WidgetPart.PROGRESS).size(12)
    val dateSize = style.partText(WidgetPart.DATE).size(if (withClock) minOf(style.bodySize, 17) else style.bodySize)
    val content = if (style.kind == WidgetKind.WEATHER) forecast else style.partStyle(WidgetPart.CONTENT)
    val tasks = style.partStyle(WidgetPart.TASKS)
    val rightInset = when {
        weatherSide -> 90
        battery != null -> 58
        else -> 0
    }
    val clockWidth = width - 28 - rightInset
    val weatherBelowHeight = if (weatherBelow) weatherText.size(14) + 11 else 0
    val spareHeight = height - 12 - (if (withDate) dateSize * 2 + 5 else 0) - weatherBelowHeight -
        (if (withMonth) 110 else 0) - (if (withProgress) progressSize + 9 else 0) -
        (if (style.kind == WidgetKind.BOARD && (style.tasks.isNotEmpty() || style.note.isNotBlank())) 25 else 0)
    val timeSize = if (withClock) clockSize(context, style.partStyle(WidgetPart.TIME), use24h, clockWidth, spareHeight) else 42
    return RemoteViews(context.packageName, R.layout.mono_widget).apply {
        show(R.id.glass, surface != null)
        if (surface != null) setImageViewBitmap(R.id.glass, surface)
        show(R.id.content, withContent)
        show(R.id.photo_caption, caption.isNotBlank())
        if (caption.isNotBlank()) {
            val label = style.partText(WidgetPart.CAPTION)
            text(R.id.photo_caption, caption, label.color(0xFFF2F2F4.toInt()), label.size(11), Gravity.START, label.font ?: style.font)
        }
        show(R.id.heading, heading.isNotBlank())
        text(R.id.heading, heading, city.ink, citySize, gravity, city.font)
        removeAllViews(R.id.clock_slot)
        show(R.id.clock_slot, withClock || withDate)
        if (withClock || withDate) {
            addView(R.id.clock_slot, clockViews(context, style, withClock, withDate, timeSize, dateSize, gravity, settings.clock, id))
        }
        removeAllViews(R.id.clock_weather_side)
        removeAllViews(R.id.clock_weather_below)
        show(R.id.clock_weather_side, weatherSide)
        show(R.id.clock_weather_below, weatherBelow)
        val density = context.resources.displayMetrics.density
        val batteryInset = if (battery == null) 0 else (16 * density).roundToInt()
        setViewPadding(R.id.clock_weather_side, (7 * density).roundToInt(), batteryInset, 0, 0)
        if (weatherSide) {
            addView(R.id.clock_weather_side, compactWeatherViews(context, weather, forecast, settings.fahrenheit, height >= 90))
        } else if (weatherBelow) {
            val row = if (weather != null) weatherRow(context, temperature(weather.temperature, settings.fahrenheit),
                weatherSign(weather.code), "", forecast.copy(bodySize = weatherText.size(minOf(style.bodySize, 14))))
            else line(context, context.getString(R.string.weather_unavailable), forecast, gravity, 1)
            addView(R.id.clock_weather_below, row)
        }
        show(R.id.battery, battery != null)
        if (battery != null) {
            val charge = style.partStyle(WidgetPart.BATTERY)
            text(R.id.battery, "$battery%", charge.ink, style.partText(WidgetPart.BATTERY).size(12), Gravity.START, charge.font)
            setContentDescription(R.id.battery, context.getString(R.string.battery_description, battery))
        }
        val headerInset = if (battery != null && !weatherSide) (58 * density).roundToInt() else 0
        setViewPadding(R.id.header, 0, 0, headerInset, 0)

        show(R.id.month, withMonth)
        if (withMonth) {
            val today = LocalDate.now()
            val grid = style.partStyle(WidgetPart.MONTH)
            setImageViewBitmap(R.id.month, monthBitmap(context, width, grid.ink, today, grid.font, style.partText(WidgetPart.MONTH).size(21)))
            setContentDescription(R.id.month, today.month.getDisplayName(TextStyle.FULL_STANDALONE, context.studioDateLocale))
        }
        show(R.id.progress, withProgress)
        if (withProgress) {
            text(R.id.progress, context.getString(R.string.plan_progress, style.tasks.count { it.done }, style.tasks.size), progress.ink, progressSize, gravity, progress.font)
        }

        removeAllViews(R.id.body)
        removeAllViews(R.id.task_rows)
        var freeHeight = height - 14 - weatherBelowHeight - (if (withClock) timeSize + 4 else 0) -
            (if (withDate) dateSize * 2 + 4 else 0) - (if (heading.isNotBlank()) citySize + 8 else 0) -
            (if (withProgress) progressSize + 9 else 0) - (if (withMonth) 110 else 0)
        val rowHeight = content.bodySize + 7
        if (style.kind == WidgetKind.WEATHER) {
            if (weather == null) {
                val emptyText = if (id == null) context.getString(R.string.forecast_unavailable) else context.getString(R.string.forecast_open_mono)
                addView(R.id.body, line(context, emptyText, forecast, gravity, 2))
            } else {
                val sign = weatherSign(weather.code)
                val age = System.currentTimeMillis() - weather.storedAt
                val conditionLabel = context.getString(sign.caption).let {
                    if (age > 3 * 60 * 60_000L) context.getString(R.string.cached_weather, it) else it
                }
                val degreesSize = weatherText.size(minOf(timeSize, 44))
                addView(R.id.body, weatherRow(context, temperature(weather.temperature, settings.fahrenheit),
                    sign, "", forecast.copy(bodySize = degreesSize), large = true))
                addView(R.id.body, line(context, conditionLabel, forecast, gravity, 1))
                if (height >= 160) {
                    val count = ((freeHeight - degreesSize - rowHeight) / rowHeight).coerceIn(0, 4)
                    weather.days.take(count).forEach { day ->
                        val range = "${temperature(day.high, settings.fahrenheit)} / ${temperature(day.low, settings.fahrenheit)}"
                        addView(R.id.body, weatherRow(context, day.weekday(context.studioDateLocale), weatherSign(day.code), range, forecast))
                    }
                }
            }
        }
        if (style.kind == WidgetKind.NOTE || (style.kind == WidgetKind.BOARD && style.note.isNotBlank() && freeHeight >= rowHeight)) {
            val lines = (freeHeight / rowHeight).coerceIn(1, if (style.kind == WidgetKind.BOARD) 2 else 10)
            val note = style.note.ifBlank { context.getString(R.string.widget_add_note) }
            val noteRow = line(context, note, content, gravity, lines)
            if (id != null) noteRow.setOnClickPendingIntent(R.id.line, widgetShortcut(context, id, WidgetShortcut.NOTE))
            addView(R.id.body, noteRow)
            freeHeight -= note.lines().size.coerceAtMost(lines) * rowHeight
        }
        val taskHeight = tasks.bodySize + 7
        if (isPlan && (style.kind == WidgetKind.PLAN || freeHeight >= taskHeight)) {
            val limit = (freeHeight / taskHeight).coerceIn(1, 8)
            val items = style.tasks.take(limit)
            if (items.isEmpty() && style.kind == WidgetKind.PLAN) {
                addView(R.id.task_rows, line(context, context.getString(R.string.widget_add_task), tasks, gravity, 2))
            }
            items.forEach { item ->
                val label = (if (item.done) "✓  " else "○  ") + item.text
                val styledLabel = if (item.done) SpannableString(label).apply {
                    setSpan(StrikethroughSpan(), 3, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else label
                val row = line(context, styledLabel, tasks, gravity, 1)
                if (id != null) row.setOnClickPendingIntent(R.id.line, widgetShortcut(context, id, WidgetShortcut.PLAN))
                addView(R.id.task_rows, row)
            }
        }
        place(context, R.id.photo_caption, style, WidgetPart.CAPTION, (8 * density).roundToInt(),
            (4 * density).roundToInt(), margin = 9)
        place(context, R.id.heading, style, WidgetPart.CITY)
        place(context, R.id.task_rows, style, WidgetPart.TASKS)
        place(context, R.id.clock_weather_side, style, WidgetPart.WEATHER, (7 * density).roundToInt(), batteryInset)
        place(context, R.id.clock_weather_below, style, WidgetPart.WEATHER)
        place(context, R.id.battery, style, WidgetPart.BATTERY, paddingTop = density.roundToInt())
        place(context, R.id.month, style, WidgetPart.MONTH)
        place(context, R.id.progress, style, WidgetPart.PROGRESS, paddingTop = (4 * density).roundToInt())
        place(context, R.id.body, style, if (style.kind == WidgetKind.WEATHER) WidgetPart.WEATHER else WidgetPart.CONTENT)
        if (id != null) {
            val rootShortcut = when (style.kind) {
                WidgetKind.WEATHER -> WidgetShortcut.WEATHER
                WidgetKind.CALENDAR -> WidgetShortcut.CALENDAR
                WidgetKind.NOTE -> WidgetShortcut.NOTE
                WidgetKind.PLAN -> WidgetShortcut.PLAN
                else -> null
            }
            setOnClickPendingIntent(R.id.widget_root, rootShortcut?.let { widgetShortcut(context, id, it) }
                ?: widgetEditorIntent(context, id))
            setOnClickPendingIntent(R.id.clock_weather_side, widgetShortcut(context, id, WidgetShortcut.WEATHER))
            setOnClickPendingIntent(R.id.clock_weather_below, widgetShortcut(context, id, WidgetShortcut.WEATHER))
            setOnClickPendingIntent(R.id.month, widgetShortcut(context, id, WidgetShortcut.CALENDAR))
            setOnClickPendingIntent(R.id.battery, widgetShortcut(context, id, WidgetShortcut.BATTERY))
            setOnClickPendingIntent(R.id.progress, widgetShortcut(context, id, WidgetShortcut.PLAN))
        }
    }
}

internal fun eventToggle(context: Context, widgetId: Int, eventId: String): PendingIntent {
    val intent = Intent(context, PlanToggleReceiver::class.java)
        .setData(Uri.parse("mono://task/$widgetId/$eventId"))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        .putExtra(EXTRA_TASK, eventId)
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun widgetEditorIntent(context: Context, id: Int, showDayPicker: Boolean = false): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    if (showDayPicker) {
        intent.setData(Uri.parse("mono://schedule/$id/picker")).putExtra(EXTRA_SCHEDULE_DAY_PICKER, true)
    }
    return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

private fun clockSize(context: Context, style: WidgetStyle, use24h: Boolean, width: Int, height: Int): Int {
    val locale = context.studioDateLocale
    val samples = if (use24h) listOf("88:88") else DateFormatSymbols.getInstance(locale).amPmStrings.map { "88:88 $it" }
    val paint = Paint().apply {
        typeface = Typeface.create(style.font.family ?: "sans-serif-light", Typeface.NORMAL)
        textSize = 100f
    }
    val textRatio = (samples.maxOf(paint::measureText) / 100f).coerceAtLeast(1f)
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val widthFit = width / (textRatio * fontScale)
    val heightFit = height / (1.12f * fontScale)
    val maximum = minOf(widthFit, heightFit).toInt().coerceIn(18, 100)
    return style.partText(WidgetPart.TIME).size(if (style.autoClockSize) maximum else style.size).coerceIn(10, maximum)
}

private fun clockViews(
    context: Context, style: WidgetStyle, clock: Boolean, date: Boolean, timeSize: Int, dateSize: Int,
    gravity: Int, timeFormat: ClockFormat, widgetId: Int?
): RemoteViews {
    val timeText = style.partStyle(WidgetPart.TIME)
    val dateText = style.partStyle(WidgetPart.DATE)
    val layout = when (timeText.font) {
        WidgetFont.SYSTEM -> R.layout.widget_clock_system
        WidgetFont.SANS -> R.layout.widget_clock_sans
        WidgetFont.SERIF -> R.layout.widget_clock_serif
        WidgetFont.MONO -> R.layout.widget_clock_mono
        WidgetFont.CONDENSED -> R.layout.widget_clock_condensed
    }
    return RemoteViews(context.packageName, layout).apply {
        setInt(R.id.widget_clock_group, "setGravity", gravity)
        place(context, R.id.clock, style, WidgetPart.TIME)
        place(context, R.id.calendar, style, WidgetPart.DATE)
        if (widgetId != null) {
            setOnClickPendingIntent(R.id.clock, widgetShortcut(context, widgetId, WidgetShortcut.CLOCK))
            setOnClickPendingIntent(R.id.calendar, widgetShortcut(context, widgetId, WidgetShortcut.CALENDAR))
        }
        show(R.id.clock, clock)
        if (clock) {
            text(R.id.clock, null, timeText.ink, timeSize, gravity)
            setCharSequence(R.id.clock, "setFormat12Hour", if (timeFormat == ClockFormat.H24) "HH:mm" else "h:mm a")
            setCharSequence(R.id.clock, "setFormat24Hour", if (timeFormat == ClockFormat.H12) "h:mm a" else "HH:mm")
        }
        show(R.id.calendar, date)
        if (date) {
            val locale = context.studioDateLocale
            val formatted = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
            text(R.id.calendar, formatted, dateText.ink, dateSize, gravity, dateText.font)
        }
    }
}

private fun compactWeatherViews(context: Context, weather: WeatherReport?, style: WidgetStyle,
    fahrenheit: Boolean, showCondition: Boolean
) = RemoteViews(context.packageName, R.layout.widget_clock_weather).apply {
    val sign = weather?.let { weatherSign(it.code) }
    show(R.id.clock_weather_icon, sign != null)
    if (sign != null) setImageViewResource(R.id.clock_weather_icon, sign.icon)
    val value = weather?.let { temperature(it.temperature, fahrenheit) }
    show(R.id.clock_weather_degrees, value != null)
    if (value != null) text(R.id.clock_weather_degrees, value, style.ink, style.partText(WidgetPart.WEATHER).size(23), Gravity.END, style.font)
    val condition = sign?.let { context.getString(it.caption) } ?: context.getString(R.string.weather_unavailable)
    show(R.id.clock_weather_condition, showCondition || sign == null)
    text(R.id.clock_weather_condition, condition, style.ink, style.partText(WidgetPart.WEATHER).size(11), Gravity.END, style.font)
}

internal fun RemoteViews.show(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)

private fun inFont(text: CharSequence, font: WidgetFont): CharSequence {
    val family = font.family ?: return text
    return SpannableString(text).apply {
        setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
}

internal fun RemoteViews.text(
    id: Int, value: CharSequence?, ink: Int, size: Int, gravity: Int, font: WidgetFont = WidgetFont.SYSTEM
) {
    val supportsTextGravity = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    if (value != null) {
        val styled = inFont(value, font)
        val centered = gravity and Gravity.HORIZONTAL_GRAVITY_MASK == Gravity.CENTER_HORIZONTAL
        val displayText = if (!supportsTextGravity && centered && styled.isNotEmpty()) {
            SpannableString(styled).apply {
                setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, length, Spanned.SPAN_PARAGRAPH)
            }
        } else styled
        setTextViewText(id, displayText)
    }
    setTextColor(id, ink)
    setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size.toFloat())
    // Android 11 has TextView.setGravity, but RemoteViews cannot call it until Android 12.
    if (supportsTextGravity) setInt(id, "setGravity", gravity)
}

private fun line(context: Context, label: CharSequence, style: WidgetStyle, gravity: Int, lines: Int) =
    RemoteViews(context.packageName, R.layout.widget_line).apply {
        text(R.id.line, label, style.ink, style.bodySize, gravity, style.font)
        setInt(R.id.line, "setMaxLines", lines)
    }

private fun batteryPercent(context: Context): Int? =
    context.getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }

private fun weatherRow(
    context: Context, lead: String, sign: WeatherSign, tail: String, style: WidgetStyle, large: Boolean = false
) = RemoteViews(context.packageName, R.layout.widget_weather_row).apply {
    val gravity = if (style.align == WidgetAlign.CENTER) Gravity.CENTER else Gravity.START
    setInt(R.id.weather_row, "setGravity", gravity or Gravity.CENTER_VERTICAL)
    text(R.id.weather_before, lead, style.ink, style.bodySize, Gravity.START, style.font)
    text(R.id.weather_after, tail, style.ink, style.bodySize, Gravity.START, style.font)
    show(R.id.weather_after, tail.isNotBlank())
    setImageViewResource(R.id.weather_icon, sign.icon)
    if (large) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setViewLayoutWidth(R.id.weather_icon, 29f, TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutHeight(R.id.weather_icon, 29f, TypedValue.COMPLEX_UNIT_DIP)
        } else {
            val size = (29 * context.resources.displayMetrics.density).roundToInt()
            setInt(R.id.weather_icon, "setMaxWidth", size)
            setInt(R.id.weather_icon, "setMaxHeight", size)
        }
    }
    setContentDescription(R.id.weather_row, listOf(lead, context.getString(sign.caption), tail).filter(String::isNotBlank).joinToString(", "))
}

private fun monthBitmap(context: Context, widthDp: Int, ink: Int, date: LocalDate, font: WidgetFont, size: Int): Bitmap {
    val width = ((widthDp - 28) * 2).coerceIn(120, 600)
    val height = 208
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = minOf(size.toFloat(), 26f, width / 10f); color = ink; typeface = Typeface.create(font.family, Typeface.NORMAL) }
    val monthStart = date.withDayOfMonth(1)
    val cell = width / 7f
    WeekDay.entries.forEachIndexed { index, day ->
        paint.alpha = (ink ushr 24) * 160 / 255
        canvas.drawText(context.getString(day.compact), cell * (index + .5f), 21f, paint)
    }
    for (day in 1..date.lengthOfMonth()) {
        val position = monthStart.dayOfWeek.value - 1 + day - 1
        val x = cell * (position % 7 + .5f)
        val y = 52f + position / 7 * 28
        paint.alpha = ink ushr 24
        if (day == date.dayOfMonth) {
            paint.alpha = (ink ushr 24) * 65 / 255
            canvas.drawCircle(x, y - 7f, 14f, paint)
            paint.alpha = ink ushr 24
        }
        paint.typeface = Typeface.create(font.family, if (day == date.dayOfMonth) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText(day.toString(), x, y, paint)
    }
    return bitmap
}
