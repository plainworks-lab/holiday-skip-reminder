package com.example.myreminder.ui

import com.example.myreminder.domain.Category
import com.example.myreminder.domain.Planner
import com.example.myreminder.domain.ReminderItem
import java.time.DayOfWeek
import java.util.UUID

internal data class ItemEditorInput(
    val originalId: String?,
    val title: String,
    val category: Category,
    val commonMode: Boolean,
    val common: String,
    val week: List<String>,
    val holidays: String,
    val repeat: String,
    val enabled: Boolean,
    val sound: Boolean,
    val vibrate: Boolean
)

internal sealed class ItemEditorValidationResult {
    data class Valid(val item: ReminderItem) : ItemEditorValidationResult()
    data class Invalid(val message: String) : ItemEditorValidationResult()
}

internal fun validateItemEditorInput(
    input: ItemEditorInput,
    generateId: () -> String = { UUID.randomUUID().toString() }
): ItemEditorValidationResult = try {
    val weekly = DayOfWeek.values().associateWith { Planner.parseTimes(input.week[it.value - 1]) }
    val holidayTimes = Planner.parseTimes(input.holidays)
    val commonTimes = if (input.commonMode) Planner.parseTimes(input.common) else null
    val trimmedTitle = input.title.trim()
    require(trimmedTitle.isNotEmpty()) { "項目名を入力してください。" }
    require(trimmedTitle.length <= ReminderItem.MAX_TITLE_LENGTH) {
        "項目名は${ReminderItem.MAX_TITLE_LENGTH}文字までです。"
    }
    val hasWorkTimes = commonTimes?.isNotEmpty() ?: weekly.values.any { it.isNotEmpty() }
    require(hasWorkTimes || (input.category.allowsHolidays && holidayTimes.isNotEmpty())) {
        "通知する時刻を1つ以上追加してください。"
    }
    val minutes = if (input.category.repeats) input.repeat.toInt() else 10
    require(minutes in 1..1440) { "催促間隔は1～1440分で入力してください。" }
    ItemEditorValidationResult.Valid(
        ReminderItem(
            input.originalId ?: generateId(),
            trimmedTitle,
            input.category,
            weekly,
            holidayTimes,
            minutes,
            input.enabled,
            input.sound,
            input.vibrate,
            commonTimes
        )
    )
} catch (_: NumberFormatException) {
    ItemEditorValidationResult.Invalid("催促間隔を分単位の整数で入力してください。")
} catch (e: IllegalArgumentException) {
    ItemEditorValidationResult.Invalid(e.message ?: "入力内容を確認してください。")
}
