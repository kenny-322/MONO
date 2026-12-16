package io.github.kenny322.mono

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
internal fun PlanReminderLabel(time: Long) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(R.drawable.ic_plan_bell), stringResource(R.string.reminder), Modifier.size(14.dp), tint = ink)
        Text(planReminderLabel(time, locale = LocalContext.current.studioDateLocale,
            todayLabel = stringResource(R.string.today), tomorrowLabel = stringResource(R.string.tomorrow)), style = MaterialTheme.typography.bodySmall, color = ink)
    }
}

@Composable
internal fun PlanReminderField(value: Long?, enabled: Boolean = true, change: (Long?) -> Unit) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { pickPlanReminder(context, value) { change(it) } }, enabled = enabled,
            modifier = Modifier.weight(1f, fill = false)) {
            if (value == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_plan_bell), null, Modifier.size(16.dp))
                    Text(stringResource(R.string.reminder))
                }
            } else {
                PlanReminderLabel(value)
            }
        }
        if (value != null) {
            TextButton(onClick = { change(null) }) { Text(stringResource(R.string.remove)) }
        }
    }
}

@Composable
internal fun PlanReminderAccess(revision: Int) {
    val context = LocalContext.current
    // Recheck the OS when this screen is resumed from Settings.
    val access = remember(context, revision) {
        planNotificationsEnabled(context) to exactPlanAlarmsEnabled(context)
    }
    when {
        !access.first -> Column {
            Text(stringResource(R.string.reminder_notifications_help), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                openReminderSettings(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.notification_settings)) }
        }
        !access.second -> Column {
            Text(stringResource(R.string.reminder_exact_help), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                openReminderSettings(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.fromParts("package", context.packageName, null)))
            }) { Text(stringResource(R.string.allow_exact_reminders)) }
        }
    }
}

private fun openReminderSettings(context: Context, intent: Intent) {
    if (runCatching { context.startActivity(intent) }.isFailure) {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null))) }
    }
}

private fun pickPlanReminder(context: Context, value: Long?, select: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val existing = value?.takeIf { it > System.currentTimeMillis() }?.let { Instant.ofEpochMilli(it).atZone(zone) }
    val start = existing ?: now.plusHours(1)
    val picker = DatePickerDialog(context, { _, year, month, dayOfMonth ->
        val date = LocalDate.of(year, month + 1, dayOfMonth)
        TimePickerDialog(context, { _, hour, minute ->
            val time = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
            if (time > System.currentTimeMillis()) select(time)
            else Toast.makeText(context, context.getString(R.string.pick_future_time), Toast.LENGTH_SHORT).show()
        }, start.hour, start.minute, true).show()
    }, start.year, start.monthValue - 1, start.dayOfMonth)
    picker.datePicker.minDate = now.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    picker.show()
}
