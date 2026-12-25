package com.example.myreminder.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.ConcurrentHashMap

/**
 * Current holiday law (Article 2 and Article 3) for 2026 and later.
 * https://www8.cao.go.jp/chosei/shukujitsu/gaiyou.html
 * Equinoxes: announced 2026–2027; National Astronomical Observatory estimates
 * for 2028–2050 (https://www.nao.ac.jp/faq/a0301.html).
 * Future law changes and special holidays require an app update or a manual override.
 */
object JapanHolidays : HolidaySource {
    private const val FIRST_YEAR = 2026
    private val equinoxThrough = LocalDate.of(2050, 12, 31)
    private val warningStartDate = equinoxThrough.minusDays(90)
    private val years = ConcurrentHashMap<Int, Set<LocalDate>>()

    // Only the equinox estimates have a finite horizon; recurring holidays still work.
    fun needsExpiryWarning(today: LocalDate): Boolean = !today.isBefore(warningStartDate)

    fun expiryWarningMessage(today: LocalDate): String? = when {
        today.isAfter(equinoxThrough) ->
            "春分の日・秋分の日の予測収録は2050年までです。固定日や曜日で決まる祝日は引き続き自動判定します。春分・秋分は「例外カレンダー」で設定してください。"
        needsExpiryWarning(today) ->
            "春分の日・秋分の日の予測収録は2050年までです。2051年以降はアプリ更新または「例外カレンダー」で設定してください。"
        else -> null
    }

    // The NAOJ published forecasts account for irregular leap-year patterns.
    private val spring21 = setOf(2027, 2031, 2035, 2039, 2043, 2047)
    private val autumn22 = setOf(2028, 2032, 2036, 2040, 2044, 2045, 2048, 2049)

    private fun calculate(year: Int): Set<LocalDate> {
        fun date(month: Int, day: Int) = LocalDate.of(year, month, day)
        fun monday(month: Int, ordinal: Int) =
            date(month, 1).with(TemporalAdjusters.dayOfWeekInMonth(ordinal, DayOfWeek.MONDAY))

        val national = mutableSetOf(
            date(1, 1), monday(1, 2), date(2, 11), date(2, 23),
            date(4, 29), date(5, 3), date(5, 4), date(5, 5),
            monday(7, 3), date(8, 11), monday(9, 3), monday(10, 2),
            date(11, 3), date(11, 23),
        )
        if (year <= equinoxThrough.year) {
            national.add(date(3, if (year in spring21) 21 else 20))
            national.add(date(9, if (year in autumn22) 22 else 23))
        }

        val holidays = national.toMutableSet()
        for (day in national) {
            // Article 3(2): the first later day that is not itself a national holiday.
            if (day.dayOfWeek == DayOfWeek.SUNDAY) {
                var substitute = day.plusDays(1)
                while (substitute in national) substitute = substitute.plusDays(1)
                holidays.add(substitute)
            }
            // Article 3(3): a non-national-holiday day between two national holidays.
            val between = day.plusDays(1)
            if (between !in national && between.plusDays(1) in national) {
                holidays.add(between)
            }
        }
        return holidays
    }

    override fun isHoliday(date: LocalDate): Boolean =
        date.year >= FIRST_YEAR && date in years.computeIfAbsent(date.year, ::calculate)
}
