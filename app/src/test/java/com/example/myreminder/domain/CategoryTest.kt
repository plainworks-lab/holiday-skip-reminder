package com.example.myreminder.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class CategoryTest {
    @Test fun customNotificationOnlyCanUseWeekendTime() {
        val exercise = Category.custom(" 運動 ", false)
        val another = Category.custom("家事", false)
        val saturday = LocalDate.parse("2026-12-05")
        val atTen = LocalTime.of(10, 0)
        val item = ReminderItem("s", "ストレッチ", exercise, mapOf(DayOfWeek.MONDAY to listOf(LocalTime.of(21, 0))), listOf(atTen))
        val calendar = DayCalendar(JapanHolidays)
        assertFalse(exercise.repeats)
        assertEquals("運動", exercise.label)
        assertNotEquals(exercise.name, another.name)
        assertEquals(listOf(atTen), Planner.times(item, saturday, calendar, listOf(Pause(another, saturday, saturday))))
        assertTrue(Planner.times(item, saturday, calendar, listOf(Pause(exercise, saturday, saturday))).isEmpty())
        assertTrue(Planner.times(item.copy(category = Category.COMMUTE), saturday, calendar, emptyList()).isEmpty())
    }

    @Test fun completionModePreservesBuiltInBehavior() {
        assertTrue(Category.custom("運動", true).repeats)
        assertTrue(Category.MEDICINE.repeats)
        assertTrue(Category.PRESSURE.repeats)
        assertFalse(Category.COMMUTE.repeats)
        assertFalse(Category.COMMUTE.allowsHolidays)
    }
}
