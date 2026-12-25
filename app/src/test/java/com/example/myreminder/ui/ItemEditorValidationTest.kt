package com.example.myreminder.ui

import com.example.myreminder.domain.Category
import com.example.myreminder.domain.ReminderItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class ItemEditorValidationTest {
    private val emptyWeek = List(7) { "" }

    private fun baseInput(
        originalId: String? = null,
        title: String = "朝の服薬",
        category: Category = Category.MEDICINE,
        commonMode: Boolean = true,
        common: String = "08:00",
        week: List<String> = emptyWeek,
        holidays: String = "",
        repeat: String = "10",
        enabled: Boolean = true,
        sound: Boolean = true,
        vibrate: Boolean = true
    ) = ItemEditorInput(
        originalId = originalId,
        title = title,
        category = category,
        commonMode = commonMode,
        common = common,
        week = week,
        holidays = holidays,
        repeat = repeat,
        enabled = enabled,
        sound = sound,
        vibrate = vibrate
    )

    private fun assertValid(result: ItemEditorValidationResult): ReminderItem {
        assertTrue("Expected Valid but got $result", result is ItemEditorValidationResult.Valid)
        return (result as ItemEditorValidationResult.Valid).item
    }

    private fun assertInvalid(expectedMessage: String, result: ItemEditorValidationResult) {
        assertTrue("Expected Invalid but got $result", result is ItemEditorValidationResult.Invalid)
        assertEquals(expectedMessage, (result as ItemEditorValidationResult.Invalid).message)
    }

    @Test
    fun validNewItemInCommonModeTrimsTitleSortsTimesAndUsesGeneratedId() {
        val result = validateItemEditorInput(
            baseInput(
                title = "  朝の服薬  ",
                common = "20:00,08:00,08:00",
                holidays = "10:00,09:00,09:00",
                repeat = "15",
                enabled = false,
                sound = false,
                vibrate = true
            ),
            generateId = { "generated-id" }
        )

        val item = assertValid(result)
        assertEquals("generated-id", item.id)
        assertEquals("朝の服薬", item.title)
        assertEquals(Category.MEDICINE, item.category)
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), item.commonTimes)
        assertEquals(listOf(LocalTime.of(9, 0), LocalTime.of(10, 0)), item.holidayTimes)
        assertEquals(15, item.repeatMinutes)
        assertEquals(false, item.enabled)
        assertEquals(false, item.sound)
        assertEquals(true, item.vibrate)
    }

    @Test
    fun validEditPreservesOriginalIdWithoutCallingGenerator() {
        val result = validateItemEditorInput(
            baseInput(originalId = "existing-id"),
            generateId = { throw AssertionError("generateId should not be called when editing") }
        )

        val item = assertValid(result)
        assertEquals("existing-id", item.id)
    }

    @Test
    fun validWeeklyModeSetsCommonTimesToNullAndIgnoresInvalidCommonString() {
        val week = emptyWeek.toMutableList().apply {
            this[DayOfWeek.MONDAY.value - 1] = "12:00,07:30,07:30"
        }
        val result = validateItemEditorInput(
            baseInput(
                commonMode = false,
                common = "invalid-common",
                week = week
            )
        )

        val item = assertValid(result)
        assertNull(item.commonTimes)
        assertEquals(
            listOf(LocalTime.of(7, 30), LocalTime.of(12, 0)),
            item.weekly[DayOfWeek.MONDAY]
        )
        assertTrue(item.weekly[DayOfWeek.TUESDAY].orEmpty().isEmpty())
    }

    @Test
    fun validHolidayOnlyTimesForCategoryAllowingHolidays() {
        val result = validateItemEditorInput(
            baseInput(
                category = Category.MEDICINE,
                commonMode = true,
                common = "",
                holidays = "10:00"
            )
        )

        val item = assertValid(result)
        assertEquals(emptyList<LocalTime>(), item.commonTimes)
        assertEquals(listOf(LocalTime.of(10, 0)), item.holidayTimes)
    }

    @Test
    fun nonRepeatingCategoryIgnoresInvalidAndOutOfRangeRepeatAndDefaultsToTen() {
        listOf("", "abc", "0", "1441").forEach { repeatValue ->
            val result = validateItemEditorInput(
                baseInput(category = Category.COMMUTE, repeat = repeatValue)
            )
            assertEquals(10, assertValid(result).repeatMinutes)
        }
    }

    @Test
    fun titleLengthBoundaryRespectsTrimmedMaxLength() {
        val exactMax = "  " + "あ".repeat(ReminderItem.MAX_TITLE_LENGTH) + "  "
        val validItem = assertValid(validateItemEditorInput(baseInput(title = exactMax)))
        assertEquals(ReminderItem.MAX_TITLE_LENGTH, validItem.title.length)

        val overMax = "  " + "あ".repeat(ReminderItem.MAX_TITLE_LENGTH + 1) + "  "
        assertInvalid(
            "項目名は${ReminderItem.MAX_TITLE_LENGTH}文字までです。",
            validateItemEditorInput(baseInput(title = overMax))
        )
    }

    @Test
    fun repeatBoundariesAcceptOneTo1440AndRejectOutsideRange() {
        assertEquals(1, assertValid(validateItemEditorInput(baseInput(repeat = "1"))).repeatMinutes)
        assertEquals(1440, assertValid(validateItemEditorInput(baseInput(repeat = "1440"))).repeatMinutes)

        listOf("0", "-1", "1441").forEach { repeatValue ->
            assertInvalid(
                "催促間隔は1～1440分で入力してください。",
                validateItemEditorInput(baseInput(repeat = repeatValue))
            )
        }
    }

    @Test
    fun nonIntegerRepeatReturnsIntegerErrorMessage() {
        listOf("", "abc", " 10 ").forEach { repeatValue ->
            assertInvalid(
                "催促間隔を分単位の整数で入力してください。",
                validateItemEditorInput(baseInput(repeat = repeatValue))
            )
        }
    }

    @Test
    fun blankTitleIsRejected() {
        listOf("", "   ").forEach { titleValue ->
            assertInvalid(
                "項目名を入力してください。",
                validateItemEditorInput(baseInput(title = titleValue))
            )
        }
    }

    @Test
    fun missingTimesRejectedInCommonWeeklyAndCommuteHolidayOnlyCases() {
        val weekWithTime = emptyWeek.toMutableList().apply {
            this[DayOfWeek.MONDAY.value - 1] = "08:00"
        }
        assertInvalid(
            "通知する時刻を1つ以上追加してください。",
            validateItemEditorInput(baseInput(commonMode = true, common = "", week = weekWithTime))
        )
        assertInvalid(
            "通知する時刻を1つ以上追加してください。",
            validateItemEditorInput(baseInput(commonMode = false, common = "08:00", week = emptyWeek))
        )
        assertInvalid(
            "通知する時刻を1つ以上追加してください。",
            validateItemEditorInput(
                baseInput(
                    category = Category.COMMUTE,
                    commonMode = true,
                    common = "",
                    holidays = "10:00"
                )
            )
        )
    }

    @Test
    fun invalidTimeFormatInWeeklyHolidaysAndCommonIsRejected() {
        val badWeek = emptyWeek.toMutableList().apply {
            this[DayOfWeek.MONDAY.value - 1] = "8:00"
        }
        assertInvalid(
            "時刻はHH:mmで入力してください。",
            validateItemEditorInput(baseInput(week = badWeek))
        )
        assertInvalid(
            "時刻はHH:mmで入力してください。",
            validateItemEditorInput(baseInput(holidays = "08:00:30"))
        )
        assertInvalid(
            "時刻はHH:mmで入力してください。",
            validateItemEditorInput(baseInput(commonMode = true, common = "8:00"))
        )
    }

    @Test
    fun validationOrderMatchesOriginalBehavior() {
        val badWeek = emptyWeek.toMutableList().apply {
            this[DayOfWeek.WEDNESDAY.value - 1] = "8:00"
        }
        // Bad time format wins over blank title and bad repeat.
        assertInvalid(
            "時刻はHH:mmで入力してください。",
            validateItemEditorInput(baseInput(title = "   ", week = badWeek, common = "", repeat = "abc"))
        )
        // Blank title wins over missing times and bad repeat.
        assertInvalid(
            "項目名を入力してください。",
            validateItemEditorInput(baseInput(title = "   ", common = "", repeat = "abc"))
        )
        // Over-length title wins over missing times and bad repeat.
        assertInvalid(
            "項目名は${ReminderItem.MAX_TITLE_LENGTH}文字までです。",
            validateItemEditorInput(
                baseInput(
                    title = "あ".repeat(ReminderItem.MAX_TITLE_LENGTH + 1),
                    common = "",
                    repeat = "abc"
                )
            )
        )
        // Missing times wins over non-integer and out-of-range repeat.
        assertInvalid(
            "通知する時刻を1つ以上追加してください。",
            validateItemEditorInput(baseInput(common = "", repeat = "abc"))
        )
        assertInvalid(
            "通知する時刻を1つ以上追加してください。",
            validateItemEditorInput(baseInput(common = "", repeat = "0"))
        )
    }
}
