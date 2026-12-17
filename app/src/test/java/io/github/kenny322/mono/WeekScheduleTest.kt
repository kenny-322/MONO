package io.github.kenny322.mono

import java.time.LocalDate
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekScheduleTest {
    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun daysNavigateToTheSameWeek() {
        assertEquals(WeekDay.MONDAY, WeekDay.of(monday))
        assertEquals(monday, WeekDay.MONDAY.inWeekOf(monday.plusDays(6)))
        assertEquals(monday.plusDays(6), WeekDay.SUNDAY.inWeekOf(monday))
        assertEquals(WeekDay.MONDAY, WeekDay.of(monday.plusDays(7)))
    }

    @Test
    fun createEditMoveAndDeleteKeepTimeOrder() {
        val schedule = WeekSchedule()
            .save(null, WeekDay.MONDAY, "Вечером", 19 * 60, EventTint.SAND)
            .save(null, WeekDay.MONDAY, "Утром", 8 * 60 + 15, EventTint.BLUE)
        val morning = schedule.eventsOn(WeekDay.MONDAY).first()
        assertEquals("Утром", morning.text)
        assertEquals("08:15", scheduleTime(morning, true, Locale.US))
        assertEquals("8:15 AM", scheduleTime(morning, false, Locale.US))
        val moved = schedule.save(morning.id, WeekDay.TUESDAY, "Встреча", 600, EventTint.SAGE)
        assertEquals(listOf("Вечером"), moved.eventsOn(WeekDay.MONDAY).map { it.text })
        assertEquals("Встреча", moved.eventsOn(WeekDay.TUESDAY).single().text)
        assertTrue(moved.remove(morning.id).eventsOn(WeekDay.TUESDAY).isEmpty())
    }

    @Test
    fun copiesHaveIndependentIdsAndCompletionMarks() {
        val original = WeekSchedule().save(null, WeekDay.MONDAY, "Урок", 525, EventTint.SAND)
        val id = original.events.single().id
        val copy = original.toggle(id, monday).copyTo(id, setOf(WeekDay.MONDAY, WeekDay.WEDNESDAY, WeekDay.SUNDAY))
        assertEquals(3, copy.events.size)
        val sunday = copy.eventsOn(WeekDay.SUNDAY).single()
        assertNotEquals(id, sunday.id)
        assertEquals(525, sunday.minute)
        assertEquals(EventTint.SAND, sunday.tint)
        assertFalse(sunday.isDone(monday.plusDays(6)))
    }

    @Test
    fun hiddenTimeSurvivesSavingAndCopyingAndCanBeShownAgain() {
        val schedule = WeekSchedule().save(null, WeekDay.MONDAY, "Урок", 525, EventTint.SAND, showTime = false)
        val id = schedule.events.single().id
        val restored = WeekSchedule.read(schedule.copyTo(id, setOf(WeekDay.TUESDAY)).json().toString())

        assertFalse(restored.event(id)!!.showTime)
        assertFalse(restored.eventsOn(WeekDay.TUESDAY).single().showTime)
        val enabled = restored.save(id, WeekDay.MONDAY, "Урок", restored.event(id)!!.minute, EventTint.SAND, showTime = true)
        assertTrue(enabled.event(id)!!.showTime)
        assertEquals(525, enabled.event(id)!!.minute)
    }

    @Test
    fun eventsRepeatButOccurrenceCompletionPersistsSeparately() {
        val schedule = WeekSchedule().save(null, WeekDay.MONDAY, "Урок", 540, EventTint.DEFAULT)
        val id = schedule.events.single().id
        val marked = schedule.toggle(id, monday)
        assertEquals(marked, marked.toggle(id, monday.plusDays(1)))
        val restored = WeekSchedule.read(marked.json().toString())
        assertEquals(marked, restored)
        assertTrue(restored.event(id)!!.isDone(monday))
        assertFalse(restored.event(id)!!.isDone(monday.plusWeeks(1)))
        assertFalse(restored.toggle(id, monday).event(id)!!.isDone(monday))
    }

    @Test
    fun legacyImportKeepsHiddenWeekendEventsAndDeduplicatesWidgetCopies() {
        val legacy = JSONObject("""
            {"weekends":false,"events":{
              "MONDAY":[{"id":"a","text":"Урок","done":true}],
              "SATURDAY":[{"id":"b","text":"Кружок","tint":"BLUE"}]
            }}
        """.trimIndent())
        val migrated = WeekSchedule.fromLegacy(listOf(legacy, legacy), monday)
        assertEquals(2, migrated.events.size)
        assertEquals(DEFAULT_EVENT_TIME, migrated.event("a")!!.minute)
        assertTrue(migrated.event("a")!!.showTime)
        assertTrue(migrated.event("a")!!.isDone(monday))
        assertEquals("Кружок", migrated.eventsOn(WeekDay.SATURDAY).single().text)
        assertEquals(EventTint.BLUE, migrated.event("b")!!.tint)
    }

    @Test
    fun pagesShowEveryEventInOrderAndWrapAfterTheLastPage() {
        val pages = generateSequence(schedulePage(13, 95, 20, 0)) { page ->
            page.nextOffset?.takeIf { it > 0 }?.let { schedulePage(13, 95, 20, it) }
        }.toList()

        assertEquals((0 until 13).toList(), pages.flatMap { it.start until it.endExclusive })
        assertEquals(5, pages.size)
        assertEquals(0, pages.last().nextOffset)
        assertTrue(pages.all { (it.endExclusive - it.start) * it.rowHeight + it.buttonHeight <= 95 })
    }

    @Test
    fun pageNavigationFitsInShortWidgetsAndDisappearsWhenAllEventsFit() {
        val compact = scheduleLayout(90, 65, 15, 1f, false)
        val first = schedulePage(3, compact.eventsHeight, compact.rowHeight, 0)
        assertEquals(1, first.endExclusive)
        assertTrue(first.buttonHeight > 0)
        assertTrue(first.buttonHeight + first.rowHeight <= compact.eventsHeight)
        assertEquals(SchedulePageSlice(0, 3, 20), schedulePage(3, 60, 20, 12))
        assertEquals(1, schedulePage(2, 20, 20, 12).start)
        assertEquals(SchedulePageSlice(0, 0, 20), schedulePage(0, 20, 20, 0))
    }

    @Test
    fun smallWidgetFitsFourEventsAndItsPageArrow() {
        val layout = scheduleLayout(160, 146, 13, 1f, false)
        val page = schedulePage(7, layout.eventsHeight, layout.rowHeight, 0, layout.pageButtonMaxHeight)
        assertEquals(4, page.endExclusive)
        assertEquals(4, page.nextOffset)
        assertTrue(page.endExclusive * page.rowHeight + page.buttonHeight <= layout.eventsHeight)
    }

    @Test
    fun largerScheduleTextUsesTallerRowsAndMovesEventsToTheNextPage() {
        val layout = scheduleLayout(160, 146, 30, 1f, false)
        val first = schedulePage(7, layout.eventsHeight, layout.rowHeight, 0, layout.pageButtonMaxHeight)
        assertEquals(30, layout.eventSize)
        assertEquals(1, first.endExclusive)
        assertEquals(1, first.nextOffset)
        val next = schedulePage(7, layout.eventsHeight, layout.rowHeight, 1, layout.pageButtonMaxHeight)
        assertEquals(1, next.start)
        assertEquals(2, next.endExclusive)
    }

    @Test
    fun widgetResizingKeepsRoomForTheDateAndShowsTheWeekWhenItFits() {
        val narrow = scheduleLayout(105, 74, 15, 1f, false)
        val small = scheduleLayout(160, 146, 15, 1f, false)
        val wide = scheduleLayout(300, 240, 15, 1f, false)
        assertFalse(small.showsWeek)
        assertTrue(small.shortDate)
        assertEquals(48, small.arrowWidth)
        assertTrue(105 - 2 * narrow.horizontalPadding - 2 * narrow.arrowWidth >= 35)
        assertTrue(wide.showsWeek)
        assertFalse(wide.shortDate)
        assertTrue(wide.eventsHeight > small.eventsHeight)
    }

}
