package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.myreminder.R
import com.example.myreminder.domain.Category

@Composable
internal fun CategoryEditor(
    state: UiSnapshot, create: (String, Boolean) -> Unit,
    update: (String, String, Boolean) -> Unit, archive: (String) -> Unit,
    showSetupExamples: Boolean = false
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var complete by rememberSaveable { mutableStateOf(false) }
    fun inUse(id: String) = state.items.any { it.category.name == id } || state.pauses.any { it.pause.category.name == id }
    val trimmed = name.trim()
    val duplicate = state.categories.any { it.name != editingId && it.label.equals(trimmed, ignoreCase = true) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(
            onClick = { editingId = null; name = ""; complete = false; open = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("カテゴリーを追加")
        }
        if (showSetupExamples) {
            CategorySetupExamples()
        } else if (state.categories.isEmpty()) {
            NoticeCard("カテゴリーはまだありません。予定をまとめるカテゴリーを追加できます。")
        }
        state.categories.forEach { category ->
            key(category.name) {
                CategorySummaryCard(
                    category = category,
                    inUse = inUse(category.name),
                    onEdit = {
                        editingId = category.name; name = category.label; complete = category.repeats; open = true
                    },
                    onDelete = { removeId = category.name }
                )
            }
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(if (editingId == null) "カテゴリーを追加" else "カテゴリーを編集") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("カテゴリー名") },
                    placeholder = { Text("例：運動") }, singleLine = true, isError = duplicate || trimmed.length > 30)
                if (duplicate) Text("同じ名前のカテゴリーがあります。", color = MaterialTheme.colorScheme.error)
                else if (trimmed.length > 30) Text("カテゴリー名は30文字までです。", color = MaterialTheme.colorScheme.error)
                SwitchRow("完了ボタンを付ける", complete) { complete = it }
                Text(if (complete) "完了するまで催促します。" else "通知のみ。完了ボタンや催促はありません。")
                if (editingId != null) {
                    Text("設定の変更はこのカテゴリーの予定に適用されます。通知のみにすると、現在の催促も止まります。")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = trimmed.isNotEmpty() && trimmed.length <= 30 && !duplicate, onClick = {
                val id = editingId
                if (id == null) create(trimmed, complete) else update(id, trimmed, complete)
                open = false
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (editingId == null) "追加" else "保存") }
        },
        dismissButton = { TextButton(onClick = { open = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("キャンセル") } }
    )
    val pending = state.categories.firstOrNull { it.name == removeId }
    if (pending != null) AlertDialog(
        onDismissRequest = { removeId = null },
        title = { Text("カテゴリーを削除しますか？") },
        text = { Text("「" + pending.label + "」を一覧から削除します。過去の履歴は残ります。") },
        confirmButton = { TextButton(enabled = !inUse(pending.name), onClick = {
            archive(pending.name)
            removeId = null
        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("削除") } },
        dismissButton = { TextButton(onClick = { removeId = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("キャンセル") } }
    )
}

@Composable
private fun CategorySetupExamples() {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.commute_setup_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.commute_setup_scenario), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.commute_setup_category), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.commute_setup_days_off), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.commute_setup_reminders), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.commute_setup_days_and_times), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            Text(stringResource(R.string.health_setup_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.health_setup_example), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySummaryCard(category: Category, inUse: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = shapes.medium,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(categoryIcon(category), contentDescription = null, Modifier.size(19.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(category.label, style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = shapes.small,
                        color = if (category.repeats) colors.secondaryContainer else colors.surfaceContainerHighest,
                        contentColor = if (category.repeats) colors.onSecondaryContainer else colors.onSurfaceVariant
                    ) {
                        Text(
                            if (category.repeats) "完了ボタンあり" else "通知のみ",
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    if (inUse) {
                        Text(
                            "利用中",
                            modifier = Modifier.semantics { contentDescription = "利用中のため削除できません" },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
            TextButton(
                onClick = onEdit,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = category.label + "を編集" }
            ) { Text("編集") }
            if (!inUse) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = category.label + "を削除")
                }
            }
        }
    }
}
