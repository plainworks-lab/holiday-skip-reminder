package com.example.myreminder.domain

import java.time.*
import org.junit.Assert.assertEquals
import org.junit.Test

class NextNotificationTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.parse("2026-12-05")
    private fun due(instant: String): Long = Instant.parse(instant).toEpochMilli()
    @Test fun todayAndTomorrowUseDeviceZone() {
        assertEquals("次回：今日21:00", NextNotification.text(due("2026-12-05T12:00:00Z"), tokyo, today))
        assertEquals("次回：明日01:00", NextNotification.text(due("2026-12-05T16:00:00Z"), tokyo, today))
    }
    @Test fun laterAndNoPlanAreClear() {
        assertEquals("次回：12/7 10:00", NextNotification.text(due("2026-12-07T01:00:00Z"), tokyo, today))
        assertEquals("次回通知予定なし", NextNotification.text(null, tokyo, today))
    }
}
