package com.example.myreminder.domain

import java.time.*

data class Category(val name: String, val label: String, val repeats: Boolean) {
    companion object {
        val MEDICINE = Category("MEDICINE", "服薬", true)
        val PRESSURE = Category("PRESSURE", "血圧測定", true)
        val COMMUTE = Category("COMMUTE", "通常日のルーティン", false)
        val entries = listOf(MEDICINE, PRESSURE, COMMUTE)
        fun custom(label: String, complete: Boolean): Category {
            val name = label.trim()
            require(name.isNotEmpty() && name.length <= 30) { "カテゴリー名は1～30文字で入力してください。" }
            return Category("custom_" + java.util.UUID.randomUUID(), name, complete)
        }
    }
    val allowsHolidays: Boolean get() = name != COMMUTE.name
}
enum class DayKind { WORK, HOLIDAY, PAID_LEAVE }
enum class Status(val label: String) {
    ACTIVE("未完了"), COMPLETED("完了"), SKIPPED("スキップ"), UNCONFIRMED("未確認"), NOTIFIED("通知済み")
}
data class ReminderItem(
    val id: String, val title: String, val category: Category,
    val weekly: Map<DayOfWeek, List<LocalTime>>, val holidayTimes: List<LocalTime>,
    val repeatMinutes: Int = 10, val enabled: Boolean = true,
    val sound: Boolean = true, val vibrate: Boolean = true,
    val commonTimes: List<LocalTime>? = null
) {
    init { require(title.isNotBlank()); require(repeatMinutes in 1..1440) }
    companion object {
        const val MAX_TITLE_LENGTH = 120
    }
}
data class Pause(val category: Category, val start: LocalDate, val end: LocalDate) {
    init { require(!end.isBefore(start)) }
    fun contains(date: LocalDate) = !date.isBefore(start) && !date.isAfter(end)
}
data class Planned(val key: String, val local: LocalDateTime, val instant: Instant)
data class Occurrence(
    val key: String, val itemId: String, val title: String, val category: Category,
    val due: Long, val status: Status, val retryAt: Long, val lastNotified: Long = 0,
    val finishedAt: Long = 0, val reason: String = ""
)
interface HolidaySource { fun isHoliday(date: LocalDate): Boolean }
interface CalendarSource { fun overrideFor(date: LocalDate): DayKind? }
class DayCalendar(
    private val holidays: HolidaySource,
    private val manual: Map<LocalDate, DayKind> = emptyMap(),
    private val external: CalendarSource = object : CalendarSource {
        override fun overrideFor(date: LocalDate): DayKind? = null
    },
    private val autoRule: CalendarAutoRule = CalendarAutoRule.DEFAULT
) {
    fun kind(date: LocalDate): DayKind = manual[date] ?: external.overrideFor(date)
        ?: autoRule.kind(date, holidays)
}
object Planner {
    fun times(item: ReminderItem, date: LocalDate, calendar: DayCalendar, pauses: List<Pause>): List<LocalTime> {
        if (!item.enabled || pauses.any { it.category.name == item.category.name && it.contains(date) }) return emptyList()
        val kind = calendar.kind(date)
        return (if (kind == DayKind.WORK) item.commonTimes ?: item.weekly[date.dayOfWeek].orEmpty()
            else if (!item.category.allowsHolidays) emptyList() else item.holidayTimes.ifEmpty { item.commonTimes.orEmpty() }).distinct().sorted()
    }
    fun hasScheduledTime(item: ReminderItem): Boolean {
        if (!item.enabled) return false
        val hasWork = item.commonTimes?.isNotEmpty() ?: item.weekly.values.any { it.isNotEmpty() }
        val hasHoliday = item.category.allowsHolidays && (item.holidayTimes.isNotEmpty() || item.commonTimes.orEmpty().isNotEmpty())
        return hasWork || hasHoliday
    }
    fun next(item: ReminderItem, after: Instant, zone: ZoneId, calendar: DayCalendar, pauses: List<Pause>): Planned? {
        if (!hasScheduledTime(item)) return null
        var date = after.atZone(zone).toLocalDate()
        // Skip long category pauses without a fixed short planning horizon.
        repeat(3700) {
            val pause = pauses.filter { it.category.name == item.category.name && it.contains(date) }.maxByOrNull { it.end }
            if (pause != null) date = pause.end.plusDays(1)
            for (time in times(item, date, calendar, pauses)) {
                val local = date.atTime(time)
                val instant = local.atZone(zone).toInstant()
                if (instant > after) return Planned(item.id + "@" + local, local, instant)
            }
            date = date.plusDays(1)
        }
        return null
    }
    fun retryAt(now: Long, intervalMinutes: Int, nextDue: Long?): Long? {
        val retry = now + intervalMinutes * 60_000L
        return if (nextDue != null && retry >= nextDue) null else retry
    }
    fun finish(current: Occurrence, status: Status, now: Long): Occurrence =
        if (current.status != Status.ACTIVE) current else {
            require(status in listOf(Status.COMPLETED, Status.SKIPPED, Status.UNCONFIRMED))
            current.copy(status = status, retryAt = 0, finishedAt = now)
        }
    fun parseTimes(text: String): List<LocalTime> =
        if (text.isBlank()) emptyList() else text.split(",").map { val part = it.trim(); require(Regex("[0-9]{2}:[0-9]{2}").matches(part)) { "時刻はHH:mmで入力してください。" }; LocalTime.parse(part) }.distinct().sorted()
}
