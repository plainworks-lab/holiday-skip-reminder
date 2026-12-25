package com.example.myreminder.domain

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CalendarAutoRuleTest {
    private val wednesday = LocalDate.parse("2026-12-16")
    private val saturday = LocalDate.parse("2026-12-19")
    private val holiday = LocalDate.parse("2026-12-18")
    private val holidays = object : HolidaySource { override fun isHoliday(date: LocalDate) = date == holiday }

    @Test fun absentOrInvalidSettingPreservesWeekdayWeekendAndHolidayDefaults() {
        listOf(null, "invalid", "-1", "256").forEach {
            val calendar = DayCalendar(holidays, autoRule = CalendarAutoRule.decode(it))
            assertEquals(DayKind.WORK, calendar.kind(wednesday))
            assertEquals(DayKind.HOLIDAY, calendar.kind(saturday))
            assertEquals(DayKind.HOLIDAY, calendar.kind(holiday))
        }
    }

    @Test fun customWeekdayAndHolidayFlagRoundTripAndAllDaysMayBeNormal() {
        val custom = CalendarAutoRule.decode("0").withDayToggled(DayOfWeek.WEDNESDAY)
        assertEquals(custom, CalendarAutoRule.decode(custom.encode()))
        val calendar = DayCalendar(holidays, autoRule = custom)
        assertEquals(DayKind.HOLIDAY, calendar.kind(wednesday))
        assertEquals(DayKind.WORK, calendar.kind(saturday))
        assertEquals(DayKind.WORK, calendar.kind(holiday))
        assertEquals(DayKind.HOLIDAY, DayCalendar(holidays, autoRule = custom.copy(includeHolidays = true)).kind(holiday))
        assertEquals("0", CalendarAutoRule.decode("0").encode())
        assertEquals(DayKind.WORK, DayCalendar(holidays, autoRule = CalendarAutoRule.decode("0")).kind(wednesday))
    }

    @Test fun explicitDatesOverrideTheWeeklyRuleAndRemovingThemRestoresIt() {
        val custom = CalendarAutoRule.decode("0").withDayToggled(DayOfWeek.WEDNESDAY)
        val manual = mapOf(wednesday to DayKind.WORK, saturday to DayKind.PAID_LEAVE)
        val calendar = DayCalendar(holidays, manual, autoRule = custom)
        assertEquals(DayKind.WORK, calendar.kind(wednesday))
        assertEquals(DayKind.PAID_LEAVE, calendar.kind(saturday))
        assertEquals(DayKind.HOLIDAY, DayCalendar(holidays, manual - wednesday, autoRule = custom).kind(wednesday))
    }

    @Test fun schedulingUsesHolidayTimeOnCustomRestDayAndNormalTimeOnSaturday() {
        val custom = CalendarAutoRule.decode("0").withDayToggled(DayOfWeek.WEDNESDAY)
        val calendar = DayCalendar(holidays, autoRule = custom)
        val normal = LocalTime.of(7, 0)
        val rest = LocalTime.of(9, 0)
        val item = ReminderItem("demo", "Demo", Category.MEDICINE, emptyMap(), listOf(rest), commonTimes = listOf(normal))
        assertEquals(listOf(rest), Planner.times(item, wednesday, calendar, emptyList()))
        assertEquals(listOf(normal), Planner.times(item, saturday, calendar, emptyList()))
        assertEquals(emptyList<LocalTime>(), Planner.times(item.copy(category = Category.COMMUTE), wednesday, calendar, emptyList()))
        val zone = ZoneOffset.UTC
        assertEquals(wednesday.atTime(rest), Planner.next(item, wednesday.atStartOfDay().toInstant(zone), zone, calendar, emptyList())?.local)
    }
}
