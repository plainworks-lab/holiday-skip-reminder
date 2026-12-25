package com.example.myreminder.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class CommuteSetupExampleTest {
    @Test fun notifiesAtBothWeekdayTimesButNotOnWeekendsOrPublicHolidays() {
        val category = Category.custom("通勤", false)
        val examples = listOf("電車に乗る" to LocalTime.of(8, 0), "乗り換え" to LocalTime.of(8, 30))
        val items = examples.mapIndexed { id, (title, time) ->
            ReminderItem(id.toString(), title, category,
                DayOfWeek.entries.take(5).associateWith { listOf(time) }, emptyList(), commonTimes = null)
        }
        val calendar = DayCalendar(JapanHolidays)
        fun times(date: String) = items.flatMap { Planner.times(it, LocalDate.parse(date), calendar, emptyList()) }
        assertEquals(examples.map { it.second }, times("2027-01-04"))
        assertEquals(emptyList<LocalTime>(), times("2027-01-09"))
        assertEquals(emptyList<LocalTime>(), times("2027-01-10"))
        assertEquals(emptyList<LocalTime>(), times("2027-01-11"))
        assertFalse(category.repeats)
    }

    @Test fun recurringHealthReminderUsesTheCommonTimeOnWeekdaysAndHolidays() {
        val category = Category.custom("血圧測定", true)
        val time = LocalTime.of(7, 0)
        val item = ReminderItem("health-example", "朝の血圧測定", category, emptyMap(), emptyList(), commonTimes = listOf(time))
        val calendar = DayCalendar(JapanHolidays)
        for (date in listOf("2027-01-04", "2027-01-09", "2027-01-11")) {
            assertEquals(listOf(time), Planner.times(item, LocalDate.parse(date), calendar, emptyList()))
        }
        assertEquals(true, category.repeats)
    }
}
