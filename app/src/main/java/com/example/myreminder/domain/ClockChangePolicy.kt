package com.example.myreminder.domain

import kotlin.math.abs

data class ClockBaseline(val offsetMillis: Long, val elapsedMillis: Long) {
    fun encode(): String = "$offsetMillis:$elapsedMillis"

    companion object {
        fun capture(wallMillis: Long, elapsedMillis: Long): ClockBaseline =
            ClockBaseline(wallMillis - elapsedMillis, elapsedMillis)

        fun decode(value: String?): ClockBaseline? {
            if (value.isNullOrBlank()) return null
            val parts = value.split(':')
            if (parts.size != 2) return null
            val offset = parts[0].toLongOrNull() ?: return null
            val elapsed = parts[1].toLongOrNull() ?: return null
            if (elapsed < 0L) return null
            return ClockBaseline(offset, elapsed)
        }
    }
}

object ClockChangePolicy {
    const val LARGE_JUMP_THRESHOLD_MILLIS: Long = 5 * 60_000L

    fun isLargeJump(
        previous: ClockBaseline?,
        currentWallMillis: Long,
        currentElapsedMillis: Long,
        thresholdMillis: Long = LARGE_JUMP_THRESHOLD_MILLIS
    ): Boolean {
        if (previous == null || currentElapsedMillis < previous.elapsedMillis) return false
        val diff = (currentWallMillis - currentElapsedMillis) - previous.offsetMillis
        val absDiff = if (diff == Long.MIN_VALUE) Long.MAX_VALUE else abs(diff)
        return absDiff >= thresholdMillis
    }
}
