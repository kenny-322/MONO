package io.github.kenny322.mono

import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanReminderTest {
    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 16)

    private fun at(day: LocalDate, hour: Int, minute: Int) =
        day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun savesReminderAndLoadsPlansFromPreviousVersions() {
        val time = at(today, 16, 0)
        val plan = PlanItem("a", "Тренировка", reminderAt = time)
        assertEquals(plan, PlanItem.read(JSONObject(plan.json().toString())))
        val legacy = JSONObject("""{"id":"b","text":"Учёба","done":false}""")
        assertNull(PlanItem.read(legacy)?.reminderAt)
    }

    @Test
    fun displaysRelativeAndCalendarDatesInLocalTime() {
        assertEquals("Сегодня, 16:00", planReminderLabel(at(today, 16, 0), zone, today))
        assertEquals("Завтра, 12:30", planReminderLabel(at(today.plusDays(1), 12, 30), zone, today))
        assertEquals("20 дек., 18:00", planReminderLabel(at(today.plusDays(4), 18, 0), zone, today))
    }

    @Test
    fun schedulingChangesOnlyForNewChangedOrCancelledReminders() {
        val time = at(today, 16, 0)
        val plan = PlanItem("a", "Тренировка", reminderAt = time)
        assertEquals(setOf("a"), changedPlanReminders(emptyList(), listOf(plan)))
        assertEquals(emptySet<String>(), changedPlanReminders(listOf(plan), listOf(plan.copy(text = "Новая тренировка"))))
        assertEquals(setOf("a"), changedPlanReminders(listOf(plan), listOf(plan.copy(reminderAt = time + 60_000))))
        assertEquals(setOf("a"), changedPlanReminders(listOf(plan), listOf(plan.copy(reminderAt = null))))
        assertEquals(setOf("a"), changedPlanReminders(listOf(plan), listOf(plan.copy(done = true))))
        assertEquals(setOf("a"), changedPlanReminders(listOf(plan), emptyList()))
    }

    @Test
    fun backgroundDeliveryIgnoresEarlyDuplicateAndStaleCallbacks() {
        val time = at(today, 16, 0)
        val plan = PlanItem("a", "Тренировка", reminderAt = time)
        assertTrue(isReminderDue(plan, time, null, time))
        assertTrue(isReminderDue(plan, time, null, time + 60_000))
        assertFalse(isReminderDue(plan, time, null, time - 1))
        assertFalse(isReminderDue(plan, time, time, time))
        assertFalse(isReminderDue(plan.copy(reminderAt = time + 60_000), time, null, time))
        assertFalse(isReminderDue(plan.copy(done = true), time, null, time))
        assertFalse(isReminderDue(plan.copy(reminderAt = null), time, null, time))
        assertFalse(isReminderDue(null, time, null, time))
    }
}
