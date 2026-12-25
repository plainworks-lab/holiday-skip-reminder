package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PlannerTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val weekday = LocalDate.of(2026, 11, 24)
    private fun item(category: Category = Category.MEDICINE, enabled: Boolean = true) =
        ReminderItem("one", "テスト", category,
            DayOfWeek.entries.associateWith { listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)) },
            listOf(LocalTime.of(10, 0)), enabled = enabled)
    private fun instant(date: LocalDate, hour: Int, minute: Int = 0) = date.atTime(hour, minute).atZone(zone).toInstant()
    private val calendar = DayCalendar(JapanHolidays)

    @Test fun weekdayUsesMultipleNormalTimes() { assertEquals(2, Planner.times(item(), weekday, calendar, emptyList()).size) }
    @Test fun holidaySwitchesMedicine() { assertEquals(listOf(LocalTime.of(10, 0)), Planner.times(item(), LocalDate.of(2026, 11, 23), calendar, emptyList())) }
    @Test fun pressureUsesHolidayTimes() { assertEquals(listOf(LocalTime.of(10, 0)), Planner.times(item(Category.PRESSURE), LocalDate.of(2026, 11, 23), calendar, emptyList())) }
    @Test fun weekendUsesHoliday() { assertEquals(listOf(LocalTime.of(10, 0)), Planner.times(item(), LocalDate.of(2026, 11, 28), calendar, emptyList())) }
    @Test fun paidLeaveOverridesWeekday() {
        val cal = DayCalendar(JapanHolidays, mapOf(weekday to DayKind.PAID_LEAVE))
        assertEquals(listOf(LocalTime.of(10, 0)), Planner.times(item(), weekday, cal, emptyList()))
    }
    @Test fun workOverrideWinsHoliday() {
        val date = LocalDate.of(2026, 11, 23)
        val cal = DayCalendar(JapanHolidays, mapOf(date to DayKind.WORK))
        assertEquals(2, Planner.times(item(), date, cal, emptyList()).size)
        assertEquals(2, Planner.times(item(Category.COMMUTE), date, cal, emptyList()).size)
    }
    @Test fun weekendWorkUsesActualWeekdayNotMonday() {
        val date = LocalDate.of(2026, 11, 28)
        val value = item().copy(weekly = mapOf(DayOfWeek.SATURDAY to listOf(LocalTime.NOON)))
        assertEquals(listOf(LocalTime.NOON), Planner.times(value, date, DayCalendar(JapanHolidays, mapOf(date to DayKind.WORK)), emptyList()))
    }
    @Test fun commuteIsOffOnHoliday() { assertTrue(Planner.times(item(Category.COMMUTE), LocalDate.of(2026, 11, 23), calendar, emptyList()).isEmpty()) }
    @Test fun commuteIsOffOnLeave() { assertTrue(Planner.times(item(Category.COMMUTE), weekday, DayCalendar(JapanHolidays, mapOf(weekday to DayKind.PAID_LEAVE)), emptyList()).isEmpty()) }
    @Test fun commuteNormalWeekdayOn() { assertEquals(2, Planner.times(item(Category.COMMUTE), weekday, calendar, emptyList()).size) }
    @Test fun disabledHasNoTimes() { assertTrue(Planner.times(item(enabled = false), weekday, calendar, emptyList()).isEmpty()) }
    @Test fun pauseIncludesBothEnds() {
        val pause = Pause(Category.MEDICINE, weekday, weekday.plusDays(1))
        assertTrue(Planner.times(item(), weekday, calendar, listOf(pause)).isEmpty())
        assertTrue(Planner.times(item(), weekday.plusDays(1), calendar, listOf(pause)).isEmpty())
        assertFalse(Planner.times(item(), weekday.plusDays(2), calendar, listOf(pause)).isEmpty())
    }
    @Test fun pauseDoesNotStopOtherCategory() {
        assertEquals(2, Planner.times(item(Category.PRESSURE), weekday, calendar, listOf(Pause(Category.MEDICINE, weekday, weekday))).size)
    }
    @Test fun pauseEndAutomaticallyResumes() {
        val next = Planner.next(item(), instant(weekday, 7), zone, calendar, listOf(Pause(Category.MEDICINE, weekday, weekday)))!!
        assertEquals(weekday.plusDays(1).atTime(8, 0), next.local)
    }
    @Test fun veryLongPauseIsSkippedWithoutLosingResumption() {
        val end = weekday.plusYears(20)
        val next = Planner.next(item(), instant(weekday, 7), zone, calendar, listOf(Pause(Category.MEDICINE, weekday, end)))!!
        assertTrue(next.local.toLocalDate() > end)
    }
    @Test fun overlappingPausesRemainStoppedUntilBothEnd() {
        val pauses = listOf(Pause(Category.MEDICINE, weekday, weekday.plusDays(2)), Pause(Category.MEDICINE, weekday.plusDays(1), weekday.plusDays(4)))
        assertEquals(weekday.plusDays(5), Planner.next(item(), instant(weekday, 7), zone, calendar, pauses)!!.local.toLocalDate())
    }
    @Test fun nextTimeExcludesExactBoundary() { assertEquals(20, Planner.next(item(), instant(weekday, 8), zone, calendar, emptyList())!!.local.hour) }
    @Test fun latestTimeRollsToNextDate() { assertEquals(weekday.plusDays(1), Planner.next(item(), instant(weekday, 21), zone, calendar, emptyList())!!.local.toLocalDate()) }
    @Test fun plannedKeyIsStableAcrossRepeatedEvaluation() {
        val first = Planner.next(item(), instant(weekday, 7), zone, calendar, emptyList())!!
        assertEquals(first, Planner.next(item(), instant(weekday, 7), zone, calendar, emptyList()))
    }
    @Test fun differentItemsHaveDifferentKeys() {
        val a = Planner.next(item(), instant(weekday, 7), zone, calendar, emptyList())!!
        val b = Planner.next(item().copy(id = "two"), instant(weekday, 7), zone, calendar, emptyList())!!
        assertNotEquals(a.key, b.key)
    }
    @Test fun timesAreSortedAndDeduplicated() { assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), Planner.parseTimes("20:00,08:00,08:00")) }
    @Test fun blankTimeDisablesDate() { assertTrue(Planner.parseTimes("").isEmpty()) }
    @Test(expected = IllegalArgumentException::class) fun secondsAreRejected() { Planner.parseTimes("08:00:30") }
    @Test(expected = RuntimeException::class) fun invalidTimeRejected() { Planner.parseTimes("25:00") }
    @Test(expected = IllegalArgumentException::class) fun reversedPauseRejected() { Pause(Category.MEDICINE, weekday, weekday.minusDays(1)) }
    @Test(expected = IllegalArgumentException::class) fun zeroIntervalRejected() { item().copy(repeatMinutes = 0) }
    @Test fun calendarAdapterIsUsed() {
        val source = object : CalendarSource { override fun overrideFor(date: LocalDate) = DayKind.PAID_LEAVE }
        assertEquals(DayKind.PAID_LEAVE, DayCalendar(JapanHolidays, external = source).kind(weekday))
    }
    @Test fun manualOverrideWinsCalendarAdapter() {
        val source = object : CalendarSource { override fun overrideFor(date: LocalDate) = DayKind.HOLIDAY }
        assertEquals(DayKind.WORK, DayCalendar(JapanHolidays, mapOf(weekday to DayKind.WORK), source).kind(weekday))
    }
    @Test fun substituteAndCitizensHolidaysIncluded() {
        assertTrue(JapanHolidays.isHoliday(LocalDate.of(2026, 5, 6)))
        assertTrue(JapanHolidays.isHoliday(LocalDate.of(2026, 9, 22)))
        assertTrue(JapanHolidays.isHoliday(LocalDate.of(2027, 3, 22)))
    }
    @Test fun dstGapResolvesForwardAndKeyRemainsLocal() {
        val date = LocalDate.of(2026, 3, 8)
        val value = item().copy(weekly = mapOf(DayOfWeek.SUNDAY to listOf(LocalTime.of(2, 30))))
        val cal = DayCalendar(JapanHolidays, mapOf(date to DayKind.WORK))
        val next = Planner.next(value, Instant.parse("2026-03-08T06:00:00Z"), ZoneId.of("America/New_York"), cal, emptyList())!!
        assertEquals(Instant.parse("2026-03-08T07:30:00Z"), next.instant)
    }
    @Test fun fallOverlapDoesNotRepeatSameLocalOccurrence() {
        val date = LocalDate.of(2026, 11, 1)
        val value = item().copy(weekly = mapOf(DayOfWeek.SUNDAY to listOf(LocalTime.of(1, 30))))
        val cal = DayCalendar(JapanHolidays, mapOf(date to DayKind.WORK))
        val first = Planner.next(value, Instant.parse("2026-11-01T04:00:00Z"), ZoneId.of("America/New_York"), cal, emptyList())!!
        val second = Planner.next(value, first.instant, ZoneId.of("America/New_York"), cal, emptyList())!!
        assertNotEquals(first.key, second.key)
    }
    @Test fun nextExitsEarlyWithoutScanningYearsWhenNoTimeCanEverFire() {
        var queries = 0
        val countingHolidays = object : HolidaySource {
            override fun isHoliday(date: LocalDate): Boolean { queries++; return false }
        }
        val cal = DayCalendar(countingHolidays)
        val emptyWeekly = ReminderItem("empty", "空", Category.MEDICINE, emptyMap(), emptyList())
        val emptyCommon = emptyWeekly.copy(commonTimes = emptyList())
        val commuteHolidayOnly = ReminderItem("commute", "通勤", Category.COMMUTE, emptyMap(), listOf(LocalTime.of(9, 0)))
        val disabled = item(enabled = false)

        listOf(emptyWeekly, emptyCommon, commuteHolidayOnly, disabled).forEach {
            assertFalse(Planner.hasScheduledTime(it))
            assertNull(Planner.next(it, instant(weekday, 7), zone, cal, emptyList()))
        }
        assertEquals(0, queries)
    }
}
