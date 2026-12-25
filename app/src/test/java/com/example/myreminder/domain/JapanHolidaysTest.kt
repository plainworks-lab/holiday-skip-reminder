package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class JapanHolidaysTest {
    private fun date(value: String) = LocalDate.parse(value)
    private fun holidays(year: Int): Set<LocalDate> {
        var day = LocalDate.of(year, 1, 1)
        val result = mutableSetOf<LocalDate>()
        while (day.year == year) {
            if (JapanHolidays.isHoliday(day)) result.add(day)
            day = day.plusDays(1)
        }
        return result
    }

    @Test fun matchesEveryPublishedHolidayIn2026And2027() {
        val expected2026 = "2026-01-01 2026-01-12 2026-02-11 2026-02-23 2026-03-20 2026-04-29 " +
            "2026-05-03 2026-05-04 2026-05-05 2026-05-06 2026-07-20 2026-08-11 " +
            "2026-09-21 2026-09-22 2026-09-23 2026-10-12 2026-11-03 2026-11-23"
        val expected2027 = "2027-01-01 2027-01-11 2027-02-11 2027-02-23 2027-03-21 2027-03-22 " +
            "2027-04-29 2027-05-03 2027-05-04 2027-05-05 2027-07-19 2027-08-11 " +
            "2027-09-20 2027-09-23 2027-10-11 2027-11-03 2027-11-23"
        assertEquals(expected2026.split(" ").map(LocalDate::parse).toSet(), holidays(2026))
        assertEquals(expected2027.split(" ").map(LocalDate::parse).toSet(), holidays(2027))
    }

    @Test fun recurringHolidaysAndEquinoxesContinueIn2028() {
        listOf("2028-01-01", "2028-01-10", "2028-02-11", "2028-02-23",
            "2028-03-20", "2028-07-17", "2028-08-11", "2028-09-18", "2028-09-22",
            "2028-10-09", "2028-11-03", "2028-11-23").forEach {
            assertTrue(it, JapanHolidays.isHoliday(date(it)))
        }
        assertFalse(JapanHolidays.isHoliday(date("2028-01-11")))
        assertFalse(JapanHolidays.isHoliday(date("2028-03-21")))
        assertFalse(JapanHolidays.isHoliday(date("2028-09-23")))
    }

    @Test fun futureSubstitutesAndSandwichedDaysFollowLaw() {
        assertTrue(JapanHolidays.isHoliday(date("2029-04-30")))
        assertTrue(JapanHolidays.isHoliday(date("2029-09-24")))
        assertTrue(JapanHolidays.isHoliday(date("2032-09-21")))
        assertTrue(JapanHolidays.isHoliday(date("2050-03-21")))
        assertFalse(JapanHolidays.isHoliday(date("2032-09-23")))
    }

    @Test fun fixedAndMondayHolidaysRemainAfterEquinoxHorizon() {
        assertTrue(JapanHolidays.isHoliday(date("2051-01-01")))
        assertTrue(JapanHolidays.isHoliday(date("2051-01-09")))
        assertTrue(JapanHolidays.isHoliday(date("2051-11-23")))
        assertFalse(JapanHolidays.isHoliday(date("2051-03-20")))
        assertFalse(JapanHolidays.isHoliday(date("2025-01-01")))
    }

    @Test fun no2027ExpiryWarningAndLaterWarningIsEquinoxSpecific() {
        assertNull(JapanHolidays.expiryWarningMessage(date("2027-12-31")))
        assertNull(JapanHolidays.expiryWarningMessage(date("2028-01-01")))
        assertNull(JapanHolidays.expiryWarningMessage(date("2050-10-01")))
        assertTrue(JapanHolidays.needsExpiryWarning(date("2050-10-02")))
        assertTrue(JapanHolidays.expiryWarningMessage(date("2051-01-01"))!!.contains("引き続き自動判定"))
    }

    @Test fun automaticHolidayDefaultsAndManualOverrideContinue() {
        val futureHoliday = date("2028-02-11")
        assertEquals(DayKind.HOLIDAY, DayCalendar(JapanHolidays).kind(futureHoliday))
        assertEquals(DayKind.WORK, DayCalendar(JapanHolidays, mapOf(futureHoliday to DayKind.WORK)).kind(futureHoliday))
        assertEquals(DayKind.WORK, DayCalendar(JapanHolidays, autoRule = CalendarAutoRule.DEFAULT.copy(includeHolidays = false)).kind(futureHoliday))
    }
}
