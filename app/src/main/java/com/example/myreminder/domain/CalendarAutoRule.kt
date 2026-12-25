package com.example.myreminder.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class CalendarAutoRule(
    private val restDayMask: Int,
    val includeHolidays: Boolean
) {
    init { require(restDayMask in 0 until HOLIDAY_BIT) }

    fun includes(day: DayOfWeek) = restDayMask and dayBit(day) != 0
    fun withDayToggled(day: DayOfWeek) = copy(restDayMask = restDayMask xor dayBit(day))

    fun kind(date: LocalDate, holidays: HolidaySource): DayKind =
        if (includes(date.dayOfWeek) || (includeHolidays && holidays.isHoliday(date))) DayKind.HOLIDAY else DayKind.WORK

    // One value in engine_state, with no schema migration; absent settings retain the old defaults.
    fun encode(): String = (restDayMask or (if (includeHolidays) HOLIDAY_BIT else 0)).toString()

    companion object {
        private const val HOLIDAY_BIT = 1 shl 7
        private fun dayBit(day: DayOfWeek) = 1 shl (day.value - 1)
        val DEFAULT = CalendarAutoRule(dayBit(DayOfWeek.SATURDAY) or dayBit(DayOfWeek.SUNDAY), true)

        fun decode(value: String?): CalendarAutoRule {
            val bits = value?.toIntOrNull()?.takeIf { it in 0 until (HOLIDAY_BIT shl 1) } ?: return DEFAULT
            return CalendarAutoRule(bits and (HOLIDAY_BIT - 1), bits and HOLIDAY_BIT != 0)
        }
    }
}
