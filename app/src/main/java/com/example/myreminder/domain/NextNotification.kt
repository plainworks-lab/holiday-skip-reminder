package com.example.myreminder.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal object NextNotification {
    fun text(due: Long?, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
        if (due == null) return "次回通知予定なし"
        val slot = Instant.ofEpochMilli(due).atZone(zone)
        val day = when (slot.toLocalDate()) {
            today -> "今日"
            today.plusDays(1) -> "明日"
            else -> slot.format(DateTimeFormatter.ofPattern("M/d")) + " "
        }
        return "次回：$day" + slot.format(DateTimeFormatter.ofPattern("HH:mm"))
    }
}
