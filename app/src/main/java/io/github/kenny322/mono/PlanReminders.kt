package io.github.kenny322.mono

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal const val EXTRA_PLAN_RECORD = "io.github.kenny322.mono.PLAN_RECORD"
internal const val PLAN_REMINDER_CHANNEL = "plan_reminders"
internal val planRecordLock = Any()
private val reminderExecutor = Executors.newSingleThreadExecutor()

private const val EXTRA_TASK_ID = "task"
private const val EXTRA_TIME = "time"

private data class ReminderKey(val recordId: String, val taskId: String) {
    val tag get() = "plan-reminder:$recordId:$taskId"

    fun uri() = Uri.Builder().scheme("mono").authority("reminder")
        .appendPath(recordId).appendPath(taskId).build()
}

internal fun planNotificationsEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    val notifications = context.getSystemService(NotificationManager::class.java)
    return notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(PLAN_REMINDER_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

internal fun exactPlanAlarmsEnabled(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

internal fun reconcilePlanReminders(context: Context, pending: BroadcastReceiver.PendingResult? = null) {
    val app = context.applicationContext
    runReminderTask(pending) {
        val records = RecordStore(app).list()
        val reminders = PlanReminders(app)
        records.filter { it.kind == WidgetKind.PLAN }.forEach { record ->
            record.source.tasks.filter { it.pendingReminder != null }.forEach { plan ->
                reminders.sync(ReminderKey(record.id, plan.id), replace = false)
            }
        }
    }
}

internal fun planRecordChanged(context: Context, before: StudioRecord?, after: StudioRecord?) {
    if (before?.kind != WidgetKind.PLAN && after?.kind != WidgetKind.PLAN) return
    val recordId = after?.id ?: before?.id ?: return
    val changed = changedPlanReminders(before?.source?.tasks.orEmpty(), after?.source?.tasks.orEmpty())
    if (changed.isEmpty()) return
    val app = context.applicationContext
    runReminderTask {
        val reminders = PlanReminders(app)
        changed.forEach { reminders.sync(ReminderKey(recordId, it), replace = true) }
    }
}

private fun runReminderTask(pending: BroadcastReceiver.PendingResult? = null, block: () -> Unit) {
    reminderExecutor.execute {
        try {
            block()
        } finally {
            pending?.finish()
        }
    }
}

private class PlanReminders(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val delivered = context.getSharedPreferences("plan_reminder_delivery", Context.MODE_PRIVATE)

    private fun current(key: ReminderKey) = RecordStore(context).get(key.recordId)
        ?.takeIf { it.kind == WidgetKind.PLAN }?.source?.tasks?.firstOrNull { it.id == key.taskId }

    fun sync(key: ReminderKey, replace: Boolean) = synchronized(planRecordLock) {
        val plan = current(key)
        val time = plan?.pendingReminder
        val work = WorkManager.getInstance(context)
        if (replace) notifications.cancel(key.tag, 1)
        if (time == null || delivered.getLong(key.tag, 0) == time) {
            alarmIntent(key, 0, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
            work.cancelUniqueWork(key.tag)
            if (plan == null) delivered.edit().remove(key.tag).apply()
            return@synchronized
        }

        val now = System.currentTimeMillis()
        if (time <= now) {
            deliver(key, time)
            return@synchronized
        }

        val fallback = OneTimeWorkRequestBuilder<PlanReminderWorker>()
            .setInputData(workDataOf(EXTRA_PLAN_RECORD to key.recordId, EXTRA_TASK_ID to key.taskId, EXTRA_TIME to time))
            .setInitialDelay(time - now, TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(key.tag, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, fallback)
        val intent = alarmIntent(key, time, PendingIntent.FLAG_UPDATE_CURRENT) ?: return@synchronized
        setAlarm(time, intent)
    }

    @SuppressLint("ScheduleExactAlarm")
    private fun setAlarm(time: Long, intent: PendingIntent) {
        if (exactPlanAlarmsEnabled(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
                return
            } catch (_: SecurityException) {
                // Android can revoke the grant between the permission check and registration.
            }
        }
        runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent) }
    }

    @SuppressLint("MissingPermission")
    fun deliver(key: ReminderKey, time: Long): Boolean = synchronized(planRecordLock) {
        val plan = current(key) ?: return@synchronized false
        if (!isReminderDue(plan, time, delivered.getLong(key.tag, 0), System.currentTimeMillis())) return@synchronized false
        if (!planNotificationsEnabled(context)) return@synchronized false

        val localized = SettingsStore(context).language().applyTo(context)
        notifications.createNotificationChannel(NotificationChannel(
            PLAN_REMINDER_CHANNEL, localized.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT
        ))
        val content = Intent(context, MainActivity::class.java).setData(key.uri())
            .putExtra(EXTRA_PLAN_RECORD, key.recordId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(context, 0, content, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, PLAN_REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_plan_bell)
            .setContentTitle(plan.text)
            .setContentText(localized.getString(R.string.reminder_notification))
            .setStyle(Notification.BigTextStyle().bigText(plan.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            notifications.notify(key.tag, 1, notification)
        } catch (_: SecurityException) {
            return@synchronized false
        }
        delivered.edit().putLong(key.tag, time).commit()
        true
    }

    private fun alarmIntent(key: ReminderKey, time: Long, flags: Int): PendingIntent? {
        val intent = Intent(context, PlanReminderReceiver::class.java).setData(key.uri())
            .putExtra(EXTRA_PLAN_RECORD, key.recordId).putExtra(EXTRA_TASK_ID, key.taskId).putExtra(EXTRA_TIME, time)
        return PendingIntent.getBroadcast(context, 0, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }
}

class PlanReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val record = intent.getStringExtra(EXTRA_PLAN_RECORD) ?: return
        val task = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val time = intent.getLongExtra(EXTRA_TIME, 0)
        val app = context.applicationContext
        runReminderTask(goAsync()) { PlanReminders(app).deliver(ReminderKey(record, task), time) }
    }
}

class PlanReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        reconcilePlanReminders(context, goAsync())
    }
}

class PlanReminderWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val record = inputData.getString(EXTRA_PLAN_RECORD) ?: return Result.failure()
        val task = inputData.getString(EXTRA_TASK_ID) ?: return Result.failure()
        val time = inputData.getLong(EXTRA_TIME, 0)
        if (time > System.currentTimeMillis()) return Result.retry()
        PlanReminders(applicationContext).deliver(ReminderKey(record, task), time)
        return Result.success()
    }
}
