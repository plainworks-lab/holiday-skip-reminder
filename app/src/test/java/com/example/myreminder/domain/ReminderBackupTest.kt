package com.example.myreminder.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReminderBackupTest {
    private val date = LocalDate.of(2027, 1, 4)
    private val custom = Category("custom_10000000-0000-0000-0000-000000000001", "テスト・夜", true)
    private val standard = Category.COMMUTE
    private val preset = standard.copy(label = "朝の予定")
    private val id = "20000000-0000-0000-0000-000000000001"
    private val item = ReminderItem(id, "日本語「確認」 / \"abc\"\n次の行", custom,
        DayOfWeek.entries.associateWith { if (it == DayOfWeek.MONDAY) listOf(LocalTime.of(9, 10)) else emptyList() },
        listOf(LocalTime.of(10, 0)), repeatMinutes = 21, enabled = false, sound = false,
        vibrate = true, commonTimes = emptyList())
    private val rule = CalendarAutoRule(1, false)
    private val source = ReminderBackup(rule, mapOf(date to DayKind.PAID_LEAVE), listOf(custom, preset), listOf(item))
    private val fresh = ReminderBackup(CalendarAutoRule.DEFAULT, emptyMap(), Category.entries, emptyList())

    @Test fun roundTripsJapaneseTextAndAllScheduleSettings() {
        assertEquals(source, ReminderBackup.decode("\uFEFF" + source.encode().replace("\n", "\r\n")))
        val separateWeekdayTimes = source.copy(items = listOf(item.copy(commonTimes = null)))
        assertEquals(separateWeekdayTimes, ReminderBackup.decode(separateWeekdayTimes.encode()))
        assertEquals(fresh, ReminderBackup.decode(fresh.encode()))
    }

    @Test fun addsMissingDataAndRestoresOnlyUnusedDefaultPresets() {
        val attachPreset = source.copy(items = source.items + item.copy(
            id = "20000000-0000-0000-0000-000000000002", category = preset))
        val plan = BackupRestorePlan.prepare(attachPreset, fresh, emptySet(), true, setOf(standard.name))
        assertTrue(plan.hasChanges)
        assertEquals(source.days, plan.days)
        assertEquals(rule, plan.rule)
        assertEquals(listOf(custom), plan.addCategories)
        assertEquals(listOf(preset), plan.updatePresets)
        assertEquals(attachPreset.items, plan.items)
        assertFalse(plan.items.last().category.allowsHolidays)
        assertEquals(0, plan.conflicts)
    }

    @Test fun repeatedRestoreIsNoOpIncludingSparseWeekdays() {
        val saved = source.copy(items = listOf(item.copy(weekly = item.weekly.filterValues { it.isNotEmpty() })))
        val plan = BackupRestorePlan.prepare(source, saved, emptySet(), true, emptySet())
        assertFalse(plan.hasChanges)
        assertEquals(4, plan.alreadyPresent)
        assertEquals(0, plan.conflicts)
    }

    @Test fun keepsExistingCalendarAndChangedSchedulesWhenMerging() {
        val existing = source.copy(rule = fresh.rule, days = mapOf(date to DayKind.WORK),
            items = listOf(item.copy(title = "既存の予定")))
        val plan = BackupRestorePlan.prepare(source, existing, emptySet(), false, emptySet())
        assertFalse(plan.hasChanges)
        assertEquals(2, plan.conflicts)
    }

    @Test fun skipsAnArchivedCategoryOrDifferentCategoryWithSameLabel() {
        val archived = BackupRestorePlan.prepare(source, fresh, setOf(custom.name), false, emptySet())
        assertTrue(archived.items.isEmpty())
        assertEquals(3, archived.conflicts)
        val sameLabel = fresh.copy(categories = fresh.categories + custom.copy(name = "other"))
        val conflict = BackupRestorePlan.prepare(source, sameLabel, emptySet(), false, emptySet())
        assertTrue(conflict.addCategories.isEmpty())
        assertEquals(3, conflict.conflicts)
    }

    @Test fun resetAllowsExactBackupCategoryIdsAndTheirSchedulesToBeRestored() {
        val reset = fresh.copy(categories = emptyList())
        val archived = setOf(custom.name, preset.name)
        val backup = ReminderBackup.decode(source.encode())
        val plan = BackupRestorePlan.prepare(backup, reset, archived, true, emptySet(), archived)
        assertEquals(source.categories, plan.reactivateCategories)
        assertEquals(source.items, plan.items)
        assertEquals(source.days, plan.days)
        assertEquals(source.rule, plan.rule)
        assertEquals(0, plan.conflicts)
        val ordinaryArchive = BackupRestorePlan.prepare(backup, reset, archived, true, emptySet(), emptySet())
        assertTrue(ordinaryArchive.reactivateCategories.isEmpty())
        assertTrue(ordinaryArchive.items.isEmpty())
    }

    @Test fun pauseSurvivesResetAndPreventsRestoredReminderFromFiring() {
        val pause = Pause(custom, date, date.plusDays(2))
        val enabledItem = item.copy(enabled = true, commonTimes = listOf(LocalTime.of(9, 10)))
        val input = source.copy(items = listOf(enabledItem), pauses = listOf(pause))
        val parsed = ReminderBackup.decode(input.encode())
        assertEquals(listOf(pause), parsed.pauses)
        val ids = input.categories.map { it.name }.toSet()
        val plan = BackupRestorePlan.prepare(parsed, fresh.copy(categories = emptyList()), ids, true, emptySet(), ids)
        assertEquals(listOf(pause), plan.pauses)
        val calendar = DayCalendar(JapanHolidays, autoRule = input.rule)
        assertTrue(Planner.times(plan.items.single(), date, calendar, plan.pauses).isEmpty())
        val repeated = BackupRestorePlan.prepare(parsed, input, emptySet(), true, emptySet())
        assertFalse(repeated.hasChanges)
        assertFalse(repeated.olderBackupWithoutPauses)
    }

    @Test fun oldBackupsWithoutPausesRemainImportableAndReportOmission() {
        val old = JSONObject(source.encode()).apply { remove("notificationPauses") }.toString()
        val parsed = ReminderBackup.decode(old)
        val plan = BackupRestorePlan.prepare(parsed, fresh, emptySet(), true, setOf(standard.name))
        assertEquals(source.items, plan.items)
        assertTrue(plan.pauses.isEmpty())
        assertTrue(plan.olderBackupWithoutPauses)
    }

    @Test fun previewBecomesStaleWhenCalendarRuleChanges() {
        val plan = BackupRestorePlan.prepare(source, fresh, emptySet(), true, emptySet())
        val changed = BackupRestorePlan.prepare(source, fresh.copy(rule = CalendarAutoRule(2, false)),
            emptySet(), true, emptySet())
        assertNotEquals(plan, changed)
    }

    @Test fun rejectsUnsupportedOrMalformedBackupBeforeWriting() {
        val good = source.encode()
        val bad = listOf(
            good + "extra",
            good.take(good.length - 2),
            "[".repeat(400),
            " ".repeat(ReminderBackup.MAX_TEXT + 1),
            JSONObject(good).put("version", 2).toString(),
            JSONObject(good).put("useJapaneseHolidays", "false").toString(),
            JSONObject(good).apply {
                getJSONArray("schedules").getJSONObject(0).put("category", "missing")
            }.toString(),
            JSONObject(good).apply {
                getJSONArray("schedules").getJSONObject(0).put("repeatMinutes", 0)
            }.toString(),
            JSONObject(good).apply {
                getJSONArray("categories").put(getJSONArray("categories").getJSONObject(0))
            }.toString()
        )
        bad.forEachIndexed { i, input -> assertTrue("input $i", runCatching { ReminderBackup.decode(input) }.isFailure) }
    }
}
