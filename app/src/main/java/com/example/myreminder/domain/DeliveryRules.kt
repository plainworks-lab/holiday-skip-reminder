package com.example.myreminder.domain

data class DeliveryDecision(val occurrence: Occurrence, val notify: Boolean)
object DeliveryRules {
    fun tick(
        value: Occurrence,
        now: Long,
        nextDue: Long?,
        minutes: Int,
        permitted: Boolean,
        repost: Boolean = false
    ): DeliveryDecision {
        if (value.status != Status.ACTIVE) return DeliveryDecision(value, false)
        if (nextDue != null && now >= nextDue) {
            return DeliveryDecision(Planner.finish(value, Status.UNCONFIRMED, now).copy(reason = "次の予定時刻に到達"), false)
        }
        val neverNotified = value.lastNotified == 0L && now >= value.due
        val retryDue = value.retryAt != 0L && value.retryAt <= now
        if (permitted && (neverNotified || retryDue)) {
            return DeliveryDecision(
                value.copy(
                    retryAt = Planner.retryAt(now, minutes, nextDue) ?: 0,
                    lastNotified = now
                ),
                true
            )
        }
        if (!permitted && retryDue) {
            return DeliveryDecision(
                value.copy(retryAt = Planner.retryAt(now, minutes, nextDue) ?: 0),
                false
            )
        }
        if (repost && permitted) {
            return DeliveryDecision(value.copy(lastNotified = now), true)
        }
        return DeliveryDecision(value, false)
    }
}
