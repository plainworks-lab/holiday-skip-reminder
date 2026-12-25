package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.Occurrence

internal fun LazyListScope.historySection(
    state: UiSnapshot,
    onDeleteAll: () -> Unit,
    onDeleteItem: (String) -> Unit
) {
    item {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("これまでの記録", style = MaterialTheme.typography.titleMedium)
                Text("全" + state.historyCount + "件", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onDeleteAll, enabled = state.historyCount > 0,
                modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp)); Text("すべて削除")
            }
        }
    }
    if (state.history.isEmpty()) item {
        EmptyState(Icons.Outlined.History, "履歴はまだありません", "完了・スキップ・未確認になった予定を、ここで振り返れます。")
    }
    items(state.history, key = { it.key }) { value ->
        HistoryCard(value, onDelete = { onDeleteItem(value.key) })
    }
    if (state.historyCount > 500) item {
        Text("最新500件を表示しています。一括削除は表示外を含むすべての確定済み履歴が対象です。",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HistoryCard(value: Occurrence, onDelete: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(value.title, style = MaterialTheme.typography.titleMedium)
                Text(value.status.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("予定 " + timeText(value.due) + if (value.finishedAt > 0) "  ·  記録 " + timeText(value.finishedAt) else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (value.reason.isNotBlank()) Text(value.reason, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = value.title + "の履歴を削除")
            }
        }
    }
}
