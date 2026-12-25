package com.example.myreminder.domain

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CommonScheduleTest {
    private val weekday = LocalDate.parse("2026-12-07")
    private val saturday = LocalDate.parse("2026-12-05")
    private val evening = LocalTime.of(21, 0)
    private val morning = LocalTime.of(10, 0)
    private val category = Category.custom("運動", false)
    private val item = ReminderItem("workout", "ストレッチ", category,
        mapOf(DayOfWeek.MONDAY to listOf(morning)), emptyList(), commonTimes = listOf(evening))
    private val calendar = DayCalendar(JapanHolidays)

    @Test fun commonTimeAppliesToWorkAndHolidaysWithoutOverride() {
        assertEquals(listOf(evening), Planner.times(item, weekday, calendar, emptyList()))
        assertEquals(listOf(evening), Planner.times(item, saturday, calendar, emptyList()))
    }

    @Test fun holidayOverrideReplacesCommonTimeAndManualWorkDayUsesCommonTime() {
        val withOverride = item.copy(holidayTimes = listOf(morning))
        assertEquals(listOf(morning), Planner.times(withOverride, saturday, calendar, emptyList()))
        val manual = DayCalendar(JapanHolidays, mapOf(saturday to DayKind.WORK))
        assertEquals(listOf(evening), Planner.times(withOverride, saturday, manual, emptyList()))
    }

    @Test fun legacyTimesAndCommuteExclusionsRemainUnchanged() {
        val legacy = item.copy(commonTimes = null)
        assertEquals(listOf(morning), Planner.times(legacy, weekday, calendar, emptyList()))
        assertTrue(Planner.times(legacy, saturday, calendar, emptyList()).isEmpty())
        assertTrue(Planner.times(item.copy(category = Category.COMMUTE), saturday, calendar, emptyList()).isEmpty())
    }
}
