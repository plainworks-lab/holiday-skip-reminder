package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class OccurrenceRulesTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val calendar = DayCalendar(JapanHolidays)

    private fun dailyItem(category: Category) = ReminderItem(
        id = "item1",
        title = "テスト",
        category = category,
        weekly = emptyMap(),
        holidayTimes = emptyList(),
        commonTimes = listOf(LocalTime.of(23, 55))
    )

    @Test fun pauseCheckUsesScheduledDateRatherThanCurrentDateForLateNightCarryOver() {
        val scheduledDate = LocalDate.of(2026, 12, 10)
        val pauseFromNextDay = listOf(Pause(Category.COMMUTE, LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 15)))
        val due = scheduledDate.atTime(23, 55).atZone(zone).toInstant().toEpochMilli()
        val nowNextDay = LocalDate.of(2026, 12, 11).atTime(0, 1).atZone(zone).toInstant().toEpochMilli()

        val result = OccurrenceRules.evaluateDue(
            item = dailyItem(Category.COMMUTE),
            scheduledDate = scheduledDate,
            dueMillis = due,
            nowMillis = nowNextDay,
            nextDueMillis = due + 24 * 60 * 60_000L,
            pauses = pauseFromNextDay,
            available = true
        )
        assertEquals(Status.NOTIFIED, result.status)
    }

    @Test fun pauseOnScheduledDateSkipsOccurrenceAsUnconfirmed() {
        val scheduledDate = LocalDate.of(2026, 12, 10)
        val pause = listOf(Pause(Category.MEDICINE, scheduledDate, scheduledDate))
        val due = scheduledDate.atTime(23, 55).atZone(zone).toInstant().toEpochMilli()

        val result = OccurrenceRules.evaluateDue(
            item = dailyItem(Category.MEDICINE),
            scheduledDate = scheduledDate,
            dueMillis = due,
            nowMillis = due + 60_000L,
            nextDueMillis = null,
            pauses = pause,
            available = true
        )
        assertEquals(Status.UNCONFIRMED, result.status)
        assertEquals("通知停止期間", result.reason)
    }

    @Test fun activeCheckUsesScheduledDateRatherThanTodayPause() {
        val scheduledDate = LocalDate.of(2026, 12, 10)
        val item = dailyItem(Category.MEDICINE)
        val occurrence = Occurrence(
            key = "item1@${scheduledDate.atTime(23, 55)}",
            itemId = "item1",
            title = "テスト",
            category = Category.MEDICINE,
            due = scheduledDate.atTime(23, 55).atZone(zone).toInstant().toEpochMilli(),
            status = Status.ACTIVE,
            retryAt = 1L
        )
        val pauseFromNextDay = listOf(Pause(Category.MEDICINE, LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 12)))
        assertTrue(OccurrenceRules.isActiveAllowed(occurrence, item, calendar, pauseFromNextDay))

        val pauseIncludingScheduledDay = listOf(Pause(Category.MEDICINE, scheduledDate, scheduledDate))
        assertFalse(OccurrenceRules.isActiveAllowed(occurrence, item, calendar, pauseIncludingScheduledDay))
    }

    @Test fun oneShotOccurrenceHasTwelveHourDelayLimitWhileRepeatingDoesNot() {
        val scheduledDate = LocalDate.of(2026, 12, 10)
        val due = scheduledDate.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val atLimit = due + OccurrenceRules.ONE_SHOT_MAX_DELAY_MILLIS
        val overLimit = atLimit + 1L

        val withinLimit = OccurrenceRules.evaluateDue(
            item = dailyItem(Category.COMMUTE),
            scheduledDate = scheduledDate,
            dueMillis = due,
            nowMillis = atLimit,
            nextDueMillis = null,
            pauses = emptyList(),
            available = true
        )
        assertEquals(Status.NOTIFIED, withinLimit.status)

        val exceeded = OccurrenceRules.evaluateDue(
            item = dailyItem(Category.COMMUTE),
            scheduledDate = scheduledDate,
            dueMillis = due,
            nowMillis = overLimit,
            nextDueMillis = null,
            pauses = emptyList(),
            available = true
        )
        assertEquals(Status.UNCONFIRMED, exceeded.status)
        assertEquals("遅延のため省略", exceeded.reason)

        val repeatingExceeded = OccurrenceRules.evaluateDue(
            item = dailyItem(Category.MEDICINE),
            scheduledDate = scheduledDate,
            dueMillis = due,
            nowMillis = overLimit,
            nextDueMillis = null,
            pauses = emptyList(),
            available = true
        )
        assertEquals(Status.ACTIVE, repeatingExceeded.status)
    }

    @Test fun malformedOccurrenceKeyIsHandledSafelyWithoutThrowing() {
        assertNull(OccurrenceRules.parseKeyDateTime(""))
        assertNull(OccurrenceRules.parseKeyDateTime("no-separator"))
        assertNull(OccurrenceRules.parseKeyDateTime("item1@not-a-date"))
        val bad = Occurrence("item1@bad", "item1", "テスト", Category.MEDICINE, 1000L, Status.ACTIVE, 1000L)
        assertFalse(OccurrenceRules.isActiveAllowed(bad, dailyItem(Category.MEDICINE), calendar, emptyList()))
    }
}
