package com.example.myreminder.ui

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import com.example.myreminder.data.SavedPause
import com.example.myreminder.domain.*

class UiSnapshotTest {
    @Test fun snapshotInequalityReflectsDateRolloverAndMinuteTicks() {
        val day1 = UiSnapshot(ready = true, today = LocalDate.of(2026, 12, 18), nowMillis = 60_000L)
        val day2 = day1.copy(today = LocalDate.of(2026, 12, 19))
        val nextMinute = day1.copy(nowMillis = 120_000L)

        assertNotEquals(day1, day2)
        assertNotEquals(day1, nextMinute)
    }

    @Test fun opensSetupOnlyAfterAReadableAndEmptySnapshot() {
        assertFalse(shouldOpenSetupOnLaunch(UiSnapshot()))
        assertFalse(shouldOpenSetupOnLaunch(UiSnapshot(ready = true, error = "test database failure")))
        assertTrue(shouldOpenSetupOnLaunch(UiSnapshot(ready = true)))
    }

    @Test fun anyIndividualKindOfSavedDataKeepsTodayAsTheStartingScreen() {
        val empty = UiSnapshot(ready = true)
        val day = LocalDate.of(2027, 1, 4)
        val disabled = ReminderItem("item", "テスト", Category.MEDICINE, emptyMap(), emptyList(), enabled = false)
        val data = listOf(
            empty.copy(historyCount = 1),
            empty.copy(overrides = mapOf(day to DayKind.PAID_LEAVE)),
            empty.copy(calendarAutoRule = CalendarAutoRule.DEFAULT.copy(includeHolidays = false)),
            empty.copy(categories = listOf(Category.MEDICINE)),
            empty.copy(items = listOf(disabled)),
            empty.copy(pauses = listOf(SavedPause(1L, Pause(Category.MEDICINE, day, day)))),
            empty.copy(active = listOf(Occurrence("key", "item", "テスト", Category.MEDICINE, 0, Status.ACTIVE, 0)))
        )
        data.forEachIndexed { index, snapshot ->
            assertFalse("case $index", shouldOpenSetupOnLaunch(snapshot))
        }
    }

    @Test fun truncateToMinuteFloorsToMinuteBoundary() {
        assertEquals(60_000L, truncateToMinute(60_000L))
        assertEquals(60_000L, truncateToMinute(119_999L))
        assertEquals(120_000L, truncateToMinute(120_000L))
    }

    @Test fun todayCardVisualStateAndLabelDistinguishAllStatuses() {
        val now = 100_000L
        val base = TodayEntry("k", "item", "テスト", Category.MEDICINE, due = now + 60_000L, status = null)

        val cases = listOf(
            Triple(base.copy(status = Status.COMPLETED), TodayCardVisualState.COMPLETED, "完了"),
            Triple(base.copy(status = Status.ACTIVE), TodayCardVisualState.ACTIVE, "未完了"),
            Triple(base.copy(due = now + 1L, status = null), TodayCardVisualState.UPCOMING, "これから"),
            Triple(base.copy(due = now, status = null), TodayCardVisualState.ELAPSED, "時刻経過"),
            Triple(base.copy(due = now - 1L, status = null), TodayCardVisualState.ELAPSED, "時刻経過"),
            Triple(base.copy(status = Status.SKIPPED), TodayCardVisualState.SKIPPED, "スキップ"),
            Triple(base.copy(status = Status.UNCONFIRMED), TodayCardVisualState.UNCONFIRMED, "未確認"),
            Triple(base.copy(status = Status.NOTIFIED), TodayCardVisualState.NOTIFIED, "通知済み")
        )
        cases.forEach { (entry, expectedState, expectedLabel) ->
            assertEquals(expectedState, todayCardVisualState(entry, now))
            assertEquals(expectedLabel, todayCardStatusLabel(entry, now))
        }
        assertNotEquals(TodayCardVisualState.COMPLETED, todayCardVisualState(base.copy(due = now, status = null), now))
        assertNotEquals(TodayCardVisualState.COMPLETED, todayCardVisualState(base.copy(status = Status.SKIPPED), now))
    }

    @Test fun todayCardVisualStateSwitchesWhenEntryBecomesCompleted() {
        val now = 100_000L
        val active = TodayEntry("k", "item", "テスト", Category.MEDICINE, due = now - 1_000L, status = Status.ACTIVE)
        val completed = active.copy(status = Status.COMPLETED)

        assertEquals(TodayCardVisualState.ACTIVE, todayCardVisualState(active, now))
        assertEquals("未完了", todayCardStatusLabel(active, now))
        assertEquals(TodayCardVisualState.COMPLETED, todayCardVisualState(completed, now))
        assertEquals("完了", todayCardStatusLabel(completed, now))
    }

    @Test fun todayCardMutedStyleAppliesOnlyToCompletedAndNotified() {
        assertTrue(isMutedTodayCardVisualState(TodayCardVisualState.COMPLETED))
        assertTrue(isMutedTodayCardVisualState(TodayCardVisualState.NOTIFIED))
        assertFalse(isMutedTodayCardVisualState(TodayCardVisualState.ACTIVE))
        assertFalse(isMutedTodayCardVisualState(TodayCardVisualState.UPCOMING))
        assertFalse(isMutedTodayCardVisualState(TodayCardVisualState.ELAPSED))
        assertFalse(isMutedTodayCardVisualState(TodayCardVisualState.SKIPPED))
        assertFalse(isMutedTodayCardVisualState(TodayCardVisualState.UNCONFIRMED))
    }
}
