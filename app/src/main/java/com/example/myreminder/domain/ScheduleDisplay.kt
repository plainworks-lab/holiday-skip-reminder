package com.example.myreminder.domain

import java.time.LocalTime

/** A stable display key independent of the current date and notification state. */
internal fun scheduleDisplayTime(item: ReminderItem): LocalTime? {
    val regular = item.commonTimes ?: item.weekly.values.flatten()
    return regular.minOrNull() ?: if (item.category.allowsHolidays) item.holidayTimes.minOrNull() else null
}

internal fun scheduleDisplayOrder(items: List<ReminderItem>, categoryId: String? = null): List<ReminderItem> {
    val visible = if (categoryId == null) items else items.filter { it.category.name == categoryId }
    return visible.sortedWith(compareBy<ReminderItem>({ scheduleDisplayTime(it) == null }, { scheduleDisplayTime(it) }))
}
