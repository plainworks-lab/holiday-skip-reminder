package com.example.myreminder.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

data class DueEvaluation(val status: Status, val reason: String)

object OccurrenceRules {
    const val ONE_SHOT_MAX_DELAY_MILLIS: Long = 12 * 60 * 60_000L

    fun parseKeyDateTime(key: String): LocalDateTime? {
        val suffix = key.substringAfterLast('@', missingDelimiterValue = "")
        if (suffix.isEmpty()) return null
        return try {
            LocalDateTime.parse(suffix)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun scheduledDate(key: String, dueMillis: Long, zone: ZoneId): LocalDate =
        parseKeyDateTime(key)?.toLocalDate() ?: Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()

    fun isPausedOn(categoryId: String, scheduledDate: LocalDate, pauses: List<Pause>): Boolean =
        pauses.any { it.category.name == categoryId && it.contains(scheduledDate) }

    fun isActiveAllowed(
        occurrence: Occurrence,
        item: ReminderItem?,
        calendar: DayCalendar,
        pauses: List<Pause>
    ): Boolean {
        if (item == null || !item.enabled) return false
        val local = parseKeyDateTime(occurrence.key) ?: return false
        return Planner.times(item, local.toLocalDate(), calendar, pauses)
            .contains(local.toLocalTime().withSecond(0).withNano(0))
    }

    fun evaluateDue(
        item: ReminderItem,
        scheduledDate: LocalDate,
        dueMillis: Long,
        nowMillis: Long,
        nextDueMillis: Long?,
        pauses: List<Pause>,
        available: Boolean
    ): DueEvaluation {
        if (nextDueMillis != null && nextDueMillis <= nowMillis) {
            return DueEvaluation(Status.UNCONFIRMED, "次の予定時刻に到達")
        }
        if (isPausedOn(item.category.name, scheduledDate, pauses)) {
            return DueEvaluation(Status.UNCONFIRMED, "通知停止期間")
        }
        if (!item.category.repeats && (nowMillis - dueMillis) > ONE_SHOT_MAX_DELAY_MILLIS) {
            return DueEvaluation(Status.UNCONFIRMED, "遅延のため省略")
        }
        if (item.category.repeats) {
            return DueEvaluation(Status.ACTIVE, "")
        }
        return if (available) {
            DueEvaluation(Status.NOTIFIED, "")
        } else {
            DueEvaluation(Status.UNCONFIRMED, "通知が許可されていません")
        }
    }
}
