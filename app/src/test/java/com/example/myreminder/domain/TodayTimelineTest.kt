package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TodayTimelineTest {
    private val date = LocalDate.of(2026, 11, 24)
    private val zone = ZoneId.of("Asia/Tokyo")
    private val calendar = DayCalendar(JapanHolidays)
    private val item = ReminderItem("item", "テスト", Category.MEDICINE,
        mapOf(DayOfWeek.TUESDAY to listOf(LocalTime.of(8,0), LocalTime.of(20,0))),
        listOf(LocalTime.of(10,0)))
    private fun due(hour: Int) = date.atTime(hour,0).atZone(zone).toInstant().toEpochMilli()
    private fun key(hour: Int) = "item@" + date.atTime(hour,0)
    private fun rows(values: List<Occurrence> = emptyList(), receipts: Set<String> = emptySet()) =
        TodayTimeline.entries(date, zone, listOf(item), calendar, emptyList(), values, receipts)
    @Test fun includesAllTodaysTimesNotOnlyNextAlarm() {
        val values = rows()
        assertEquals(listOf(due(8), due(20)), values.map { it.due })
    }
    @Test fun completedOccurrenceReplacesForecastInsteadOfDuplicating() {
        val completed = Occurrence(key(8), "item", "保存済み名称", Category.MEDICINE, due(8), Status.COMPLETED, 0)
        val values = rows(listOf(completed), setOf(key(8)))
        assertEquals(2, values.size)
        assertEquals(1, values.count { it.status == Status.COMPLETED })
        assertEquals("保存済み名称", values.first().title)
    }
    @Test fun deletedHistoryDoesNotReappearAsNewForecast() {
        val values = rows(receipts = setOf(key(8)))
        assertEquals(1, values.size); assertEquals(key(20), values.single().key)
    }
    @Test fun forecastCannotBeCompletedBeforeActivation() { assertFalse(rows().first().canAct) }
    @Test fun activeCardCanCompleteOrSkip() {
        val active = Occurrence(key(8), "item", "テスト", Category.MEDICINE, due(8), Status.ACTIVE, due(8))
        assertTrue(rows(listOf(active)).first().canAct)
    }
    @Test fun completedCardCannotCompleteAgain() {
        val completed = Occurrence(key(8), "item", "テスト", Category.MEDICINE, due(8), Status.COMPLETED, 0)
        assertFalse(rows(listOf(completed)).first().canAct)
    }
    @Test fun carryOverIsVisibleButYesterdayCompletedIsNotCounted() {
        val yesterday = date.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val active = Occurrence("carry", item.id, "前日", item.category, yesterday, Status.ACTIVE, due(8))
        val completed = active.copy(key = "old-completed", status = Status.COMPLETED)
        val values = rows(listOf(active, completed))
        assertTrue(values.any { it.key == "carry" })
        assertFalse(values.any { it.key == "old-completed" })
    }
    @Test fun resetDoesNotShowPreservedHistoryOnTodaysScheduleOrInItsCount() {
        val history = listOf(Status.COMPLETED, Status.SKIPPED, Status.UNCONFIRMED, Status.NOTIFIED, Status.ACTIVE)
            .mapIndexed { index, status ->
                Occurrence(key(8 + index), item.id, item.title, item.category, due(8 + index), status, 0)
            }
        val values = TodayTimeline.entries(date, zone, emptyList(), calendar, emptyList(),
            history, history.map { it.key }.toSet())
        assertTrue(values.isEmpty())
        assertEquals(0, TodayTimeline.pendingCount(values, due(12)))
    }

    @Test fun removedReminderIsHiddenEvenWhenAnotherReminderRemains() {
        val removed = Occurrence("removed@" + date.atTime(8, 0), "removed", "消去済み", item.category,
            due(8), Status.COMPLETED, 0)
        val completed = Occurrence(key(8), item.id, item.title, item.category, due(8), Status.COMPLETED, 0)
        val values = rows(listOf(removed, completed))
        assertEquals(listOf(completed.key, key(20)), values.map { it.key })
        assertEquals(1, values.count { it.status == Status.COMPLETED })
    }

    @Test fun disabledItemStillKeepsActualCompletedCard() {
        val completed = Occurrence(key(8), "item", "テスト", Category.MEDICINE, due(8), Status.COMPLETED, 0)
        val values = TodayTimeline.entries(date, zone, listOf(item.copy(enabled = false)), calendar, emptyList(), listOf(completed), emptySet())
        assertEquals(1, values.size); assertEquals(Status.COMPLETED, values.single().status)
    }
    @Test fun manualHolidayAndCategoryPauseAffectForecast() {
        val holiday = DayCalendar(JapanHolidays, mapOf(date to DayKind.PAID_LEAVE))
        val values = TodayTimeline.entries(date, zone, listOf(item), holiday, emptyList(), emptyList(), emptySet())
        assertEquals(date.atTime(10,0).atZone(zone).toInstant().toEpochMilli(), values.single().due)
        assertTrue(TodayTimeline.entries(date, zone, listOf(item), holiday,
            listOf(Pause(Category.MEDICINE, date, date)), emptyList(), emptySet()).isEmpty())
    }
    @Test fun pendingSummaryIncludesFutureSchedulesAndActiveCarryOver() {
        val future = TodayEntry("future", "item", "test", Category.MEDICINE, due(20))
        val active = future.copy(key = "active", due = due(8), status = Status.ACTIVE)
        val done = future.copy(key = "done", status = Status.COMPLETED)
        assertEquals(2, TodayTimeline.pendingCount(listOf(future, active, done), due(12)))
    }
    @Test fun unscheduledElapsedTimesAreNotCountedAsPending() {
        val elapsed = TodayEntry("elapsed", "item", "test", Category.MEDICINE, due(8))
        assertEquals(0, TodayTimeline.pendingCount(listOf(elapsed), due(12)))
    }
}
