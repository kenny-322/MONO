package io.github.kenny322.mono

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

internal data class PlanItem(
    val id: String,
    val text: String,
    val done: Boolean = false,
    val reminderAt: Long? = null
) {
    val pendingReminder get() = reminderAt?.takeIf { !done && text.isNotBlank() }

    fun json() = JSONObject().put("id", id).put("text", text).put("done", done).put("reminderAt", reminderAt)

    companion object {
        fun create(text: String, reminderAt: Long? = null) =
            PlanItem(UUID.randomUUID().toString(), text, reminderAt = reminderAt)

        fun read(json: JSONObject): PlanItem? {
            val id = json.optString("id")
            val text = json.optString("text").take(100)
            if (id.isBlank() || text.isBlank()) return null
            return PlanItem(id, text, json.optBoolean("done"), json.optLong("reminderAt").takeIf { it > 0 })
        }
    }
}

internal fun changedPlanReminders(previous: List<PlanItem>, next: List<PlanItem>): Set<String> {
    val before = previous.associateBy(PlanItem::id)
    val after = next.associateBy(PlanItem::id)
    return (before.keys + after.keys).filterTo(mutableSetOf()) { id ->
        before[id]?.pendingReminder != after[id]?.pendingReminder ||
            (after[id] == null && before[id]?.reminderAt != null)
    }
}

internal fun isReminderDue(plan: PlanItem?, expected: Long, sentAt: Long?, now: Long) =
    plan?.pendingReminder == expected && expected > 0 && expected <= now && sentAt != expected

internal fun planReminderLabel(
    time: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone),
    locale: Locale = Locale.forLanguageTag("ru"), todayLabel: String = "Сегодня", tomorrowLabel: String = "Завтра"
): String {
    val local = Instant.ofEpochMilli(time).atZone(zone)
    val day = when (local.toLocalDate()) {
        today -> todayLabel
        today.plusDays(1) -> tomorrowLabel
        else -> {
            val pattern = if (local.year == today.year) "d MMM" else "d MMM yyyy"
            local.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
    return "$day, ${local.format(DateTimeFormatter.ofPattern("HH:mm"))}"
}
