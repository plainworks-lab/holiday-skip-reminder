package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test

class ClockChangePolicyTest {
    @Test fun baselineEncodesAndDecodesAndRejectsMalformedValues() {
        val baseline = ClockBaseline.capture(wallMillis = 1_700_000_000_000L, elapsedMillis = 123_456L)
        assertEquals(baseline, ClockBaseline.decode(baseline.encode()))
        assertNull(ClockBaseline.decode(null))
        assertNull(ClockBaseline.decode(""))
        assertNull(ClockBaseline.decode("123"))
        assertNull(ClockBaseline.decode("123:456:789"))
        assertNull(ClockBaseline.decode("abc:456"))
        assertNull(ClockBaseline.decode("123:-1"))
    }

    @Test fun smallAdjustmentDoesNotTriggerLargeJump() {
        val baseline = ClockBaseline.capture(wallMillis = 1_000_000L, elapsedMillis = 10_000L)
        assertFalse(ClockChangePolicy.isLargeJump(baseline, 1_005_000L, 15_000L))
        assertFalse(ClockChangePolicy.isLargeJump(baseline, 1_005_000L + 4 * 60_000L + 59_999L, 15_000L))
        assertFalse(ClockChangePolicy.isLargeJump(baseline, 1_005_000L - (4 * 60_000L + 59_999L), 15_000L))
    }

    @Test fun forwardOrBackwardJumpOfFiveMinutesOrMoreTriggersReset() {
        val baseline = ClockBaseline.capture(wallMillis = 1_000_000L, elapsedMillis = 10_000L)
        assertTrue(ClockChangePolicy.isLargeJump(baseline, 1_005_000L + 5 * 60_000L, 15_000L))
        assertTrue(ClockChangePolicy.isLargeJump(baseline, 1_005_000L - 5 * 60_000L, 15_000L))
    }

    @Test fun missingBaselineOrRebootResetDoesNotTriggerLargeJump() {
        val baseline = ClockBaseline.capture(wallMillis = 1_000_000L, elapsedMillis = 50_000L)
        assertFalse(ClockChangePolicy.isLargeJump(null, 2_000_000L, 10_000L))
        assertFalse(ClockChangePolicy.isLargeJump(baseline, 2_000_000L, 10_000L))
    }
}
