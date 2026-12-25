package com.example.myreminder.domain

import java.time.*

data class TodayEntry(
    val key: String, val itemId: String, val title: String, val category: Category,
    val due: Long, val status: Status? = null
) {
    val canAct: Boolean get() = status == Status.ACTIVE && category.repeats
}
object TodayTimeline {
    fun pendingCount(entries: List<TodayEntry>, now: Long): Int =
        entries.count { it.status == Status.ACTIVE || (it.status == null && it.due > now) }
    fun entries(
        date: LocalDate, zone: ZoneId, items: List<ReminderItem>,
        calendar: DayCalendar, pauses: List<Pause>, occurrences: List<Occurrence>,
        processedKeys: Set<String>
    ): List<TodayEntry> {
        val result = linkedMapOf<String, TodayEntry>()
        val registeredItemIds = items.mapTo(hashSetOf()) { it.id }
        // Removed reminders remain in History only. Keep carry-over for registered reminders.
        for (value in occurrences) {
            if (value.itemId !in registeredItemIds) continue
            if (value.status == Status.ACTIVE || Instant.ofEpochMilli(value.due).atZone(zone).toLocalDate() == date) {
                result[value.key] = TodayEntry(value.key, value.itemId, value.title, value.category, value.due, value.status)
            }
        }
        for (item in items) for (time in Planner.times(item, date, calendar, pauses)) {
            val local = date.atTime(time)
            val key = item.id + "@" + local
            if (key !in result && key !in processedKeys) {
                result[key] = TodayEntry(key, item.id, item.title, item.category, local.atZone(zone).toInstant().toEpochMilli())
            }
        }
        return result.values.sortedBy { it.due }
    }
}
