package com.example.myreminder.domain

import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleDisplayTest {
    private fun times(vararg values: String) = values.map(LocalTime::parse)
    private fun item(
        id: String, common: List<LocalTime>? = null,
        weekly: Map<DayOfWeek, List<LocalTime>> = emptyMap(), holiday: List<LocalTime> = emptyList(),
        category: Category = Category.MEDICINE, enabled: Boolean = true
    ) = ReminderItem(id, id, category, weekly, holiday, commonTimes = common, enabled = enabled)

    @Test fun regularTimeTakesPrecedenceOverHolidayOverride() {
        val mixed = item("mixed", times("09:00", "07:00"), holiday = times("05:00"))
        assertEquals(LocalTime.parse("07:00"), scheduleDisplayTime(mixed))
    }

    @Test fun earliestWeeklyTimeOrdersEvenDisabledItems() {
        val weekly = item("weekly", weekly = mapOf(
            DayOfWeek.MONDAY to times("10:00"), DayOfWeek.WEDNESDAY to times("09:00", "06:00")
        ), enabled = false)
        val common = item("common", times("07:00"))
        assertEquals(listOf(weekly, common), scheduleDisplayOrder(listOf(common, weekly)))
    }

    @Test fun holidayFallbackRespectsCategoryAndMissingTimesSortLast() {
        val holiday = item("holiday", holiday = times("08:00"))
        val commute = item("commute", holiday = times("05:00"), category = Category.COMMUTE)
        val missing = item("missing")
        assertNull(scheduleDisplayTime(commute))
        assertEquals(listOf(holiday, commute, missing), scheduleDisplayOrder(listOf(commute, missing, holiday)))
    }

    @Test fun filteringUsesCategoryIdAndKeepsChronologicalOrder() {
        val a = item("a", times("12:00"), category = Category("same-id", "Renamed", true))
        val b = item("b", times("09:00"), category = Category("same-id", "Old name", true))
        val c = item("same-id", times("08:00"), category = Category("other-id", "Renamed", false))
        val items = listOf(a, b, c)
        assertEquals(listOf(b, a), scheduleDisplayOrder(items, "same-id"))
        assertEquals(listOf(c, b, a), scheduleDisplayOrder(items))
        assertEquals(emptyList<ReminderItem>(), scheduleDisplayOrder(items, "unused-id"))
    }

    @Test fun equalTimesKeepTheirInputOrder() {
        val a = item("a", times("07:00"))
        val b = item("b", times("07:00"))
        assertEquals(listOf(b, a), scheduleDisplayOrder(listOf(b, a)))
    }
}
