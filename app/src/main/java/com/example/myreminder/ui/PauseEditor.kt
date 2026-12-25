package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun PauseEditor(
    state: UiSnapshot, add: (Pause) -> Unit, addForAll: (LocalDate, LocalDate) -> Unit,
    remove: (Long) -> Unit
) {
    val defaultCategory = state.categories.firstOrNull { it.name == Category.MEDICINE.name } ?: state.categories.firstOrNull()
    if (defaultCategory == null) {
        NoticeCard("通知を休止するには、「カテゴリー」からカテゴリーを追加してください。")
        return
    }
    var categoryId by rememberSaveable { mutableStateOf(defaultCategory.name) }
    val category = state.categories.firstOrNull { it.name == categoryId } ?: defaultCategory
    var allCategories by rememberSaveable { mutableStateOf(false) }
    var confirmAll by rememberSaveable { mutableStateOf(false) }
    var start by rememberSaveable { mutableStateOf(state.today.toString()) }
    var end by rememberSaveable { mutableStateOf(state.today.toString()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(NOTIFICATION_PAUSE_TITLE, style = MaterialTheme.typography.titleMedium)
        Text("カテゴリーごとに通知を一時停止できます。終了日の翌日から自動で再開します。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        CategoryPicker(
            value = category.takeUnless { allCategories },
            categories = state.categories,
            wrap = true,
            chooseAll = { allCategories = true }
        ) { categoryId = it.name; allCategories = false }
        DateField("開始日（この日を含む）", LocalDate.parse(start)) { start = it.toString() }
        DateField("終了日（この日を含む）", LocalDate.parse(end)) { end = it.toString() }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = {
            val startDate = LocalDate.parse(start)
            val endDate = LocalDate.parse(end)
            if (endDate.isBefore(startDate)) {
                error = "終了日は開始日以降にしてください。"
            } else {
                error = null
                if (allCategories) confirmAll = true else add(Pause(category, startDate, endDate))
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.PauseCircle, contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp)); Text("休止期間を追加")
        }
        if (state.pauses.isNotEmpty()) Text("登録した休止期間", style = MaterialTheme.typography.titleSmall)
        state.pauses.forEach { saved ->
            OutlinedCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(saved.pause.category.label, style = MaterialTheme.typography.titleSmall)
                    Text(saved.pause.start.toString() + " ～ " + saved.pause.end)
                    TextButton(onClick = { remove(saved.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("この休止期間を解除") }
                }
            }
        }
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("すべてのカテゴリーの通知を休止しますか？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("開始日：${LocalDate.parse(start).format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))}")
                    Text("終了日：${LocalDate.parse(end).format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))}（この日を含む）")
                    Text("登録時点のすべてのカテゴリーが対象です。すでに登録した休止期間はそのまま残ります。")
                }
            },
            confirmButton = { TextButton(onClick = {
                confirmAll = false
                addForAll(LocalDate.parse(start), LocalDate.parse(end))
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text("すべて休止") } },
            dismissButton = { TextButton(onClick = { confirmAll = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("キャンセル") } }
        )
    }
}
