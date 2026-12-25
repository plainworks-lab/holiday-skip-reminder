package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test

class DeliveryRulesTest {
    private val value = Occurrence("item@date", "item", "服薬", Category.MEDICINE, 1000, Status.ACTIVE, 1000)
    @Test fun dueNotificationRepeatsAtMinuteInterval() {
        val first = DeliveryRules.tick(value, 1000, null, 5, true)
        assertTrue(first.notify); assertEquals(301000L, first.occurrence.retryAt)
    }
    @Test fun duplicateDeliveryBeforeRetryDoesNotNotify() {
        val first = DeliveryRules.tick(value, 1000, null, 5, true)
        assertFalse(DeliveryRules.tick(first.occurrence, 1001, null, 5, true).notify)
    }
    @Test fun retryAtBoundaryNotifiesOnce() {
        val first = DeliveryRules.tick(value, 1000, null, 5, true)
        assertTrue(DeliveryRules.tick(first.occurrence, 301000, null, 5, true).notify)
    }
    @Test fun completeCancelsRemainingRetries() {
        val completed = Planner.finish(value, Status.COMPLETED, 2000)
        assertEquals(0L, completed.retryAt)
        assertFalse(DeliveryRules.tick(completed, 999999, null, 1, true).notify)
    }
    @Test fun skipIsDistinctFromCompletion() {
        assertEquals(Status.SKIPPED, Planner.finish(value, Status.SKIPPED, 2000).status)
    }
    @Test fun nextOccurrenceExpiresOldOneBeforeRetry() {
        val result = DeliveryRules.tick(value, 5000, 5000, 1, true)
        assertEquals(Status.UNCONFIRMED, result.occurrence.status); assertFalse(result.notify)
    }
    @Test fun noRetryCanCrossNextOccurrence() {
        val result = DeliveryRules.tick(value, 1000, 61000, 1, true)
        assertEquals(0L, result.occurrence.retryAt)
    }
    @Test fun completionIsIdempotent() {
        val completed = Planner.finish(value, Status.COMPLETED, 2000)
        assertEquals(completed, Planner.finish(completed, Status.SKIPPED, 3000))
    }
    @Test fun oldActionCannotCompleteNextOccurrence() {
        val old = Planner.finish(value, Status.UNCONFIRMED, 2000)
        val next = value.copy(key = "item@next", due = 2000)
        assertEquals(old, Planner.finish(old, Status.COMPLETED, 3000))
        assertEquals(Status.ACTIVE, next.status)
    }
    @Test fun deniedPermissionDoesNotClaimDelivery() {
        val result = DeliveryRules.tick(value, 1000, null, 5, false)
        assertFalse(result.notify); assertEquals(0L, result.occurrence.lastNotified)
        assertEquals(301000L, result.occurrence.retryAt)
    }
    @Test fun restoredActiveContinuesFromPersistedRetry() {
        val persisted = DeliveryRules.tick(value, 1000, null, 5, true).occurrence
        assertFalse(DeliveryRules.tick(persisted, 300000, 900000, 5, true).notify)
        assertTrue(DeliveryRules.tick(persisted, 301000, 900000, 5, true).notify)
    }
    @Test fun unnotifiedActiveNotifiesImmediatelyWhenPermissionIsRestored() {
        val denied = DeliveryRules.tick(value, 1000, 900000, 5, false).occurrence
        assertFalse(denied.lastNotified > 0)
        assertEquals(301000L, denied.retryAt)
        val grantedLater = DeliveryRules.tick(denied, 2000, 900000, 5, true)
        assertTrue(grantedLater.notify)
        assertEquals(2000L, grantedLater.occurrence.lastNotified)
        assertEquals(302000L, grantedLater.occurrence.retryAt)
    }
    @Test fun bootRepostsAlreadyNotifiedActiveWithoutResettingRetrySchedule() {
        val notified = DeliveryRules.tick(value, 1000, 900000, 5, true).occurrence
        val reposted = DeliveryRules.tick(notified, 2000, 900000, 5, true, repost = true)
        assertTrue(reposted.notify)
        assertEquals(301000L, reposted.occurrence.retryAt)
        assertEquals(2000L, reposted.occurrence.lastNotified)

        val blockedWhenDenied = DeliveryRules.tick(notified, 2000, 900000, 5, false, repost = true)
        assertFalse(blockedWhenDenied.notify)
    }
}
