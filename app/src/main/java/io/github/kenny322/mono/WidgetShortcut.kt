package io.github.kenny322.mono

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings

internal const val EXTRA_WIDGET_SHORTCUT = "io.github.kenny322.mono.WIDGET_SHORTCUT"

internal enum class WidgetShortcut {
    CLOCK, WEATHER, CALENDAR, BATTERY, NOTE, PLAN, SCHEDULE;

    fun openSystemApp(context: Context): Boolean = when (this) {
        CLOCK -> context.tryOpen(Intent(AlarmClock.ACTION_SHOW_ALARMS)) ||
            context.openInstalled(clockPackages)
        CALENDAR -> context.tryOpen(Intent(Intent.ACTION_VIEW,
            ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"),
                System.currentTimeMillis()).build())) ||
            context.tryOpen(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
        WEATHER -> context.openInstalled(weatherPackages) || context.tryOpen(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, "android.intent.category.APP_WEATHER"))
        BATTERY -> context.tryOpen(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        else -> false
    }
}

private val clockPackages = listOf(
    "com.android.deskclock", "com.sec.android.app.clockpackage", "com.huawei.deskclock",
    "com.hihonor.deskclock", "com.coloros.alarmclock", "com.oplus.clock", "com.vivo.alarmclock",
    "com.google.android.deskclock"
)

private val weatherPackages = listOf(
    "com.miui.weather2", "com.huawei.android.totemweather", "com.hihonor.android.totemweather",
    "com.sec.android.daemonapp", "com.samsung.android.weather", "com.coloros.weather2",
    "com.oplus.weather", "com.vivo.weather", "com.google.android.apps.weather",
    "com.motorola.timeweatherwidget", "com.oneplus.weather", "com.sonyericsson.android.weather"
)

private fun Context.openInstalled(packages: List<String>) = packages.any { name ->
    packageManager.getLaunchIntentForPackage(name)?.let(::tryOpen) == true
}

private fun Context.tryOpen(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

internal fun widgetShortcut(context: Context, id: Int, shortcut: WidgetShortcut): PendingIntent {
    val intent = Intent(context, MainActivity::class.java)
        .setData(Uri.parse("mono://widget/$id/${shortcut.name.lowercase()}"))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(EXTRA_WIDGET_SHORTCUT, shortcut.name)
    return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
