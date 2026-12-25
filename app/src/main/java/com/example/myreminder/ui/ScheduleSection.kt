package com.example.myreminder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.*
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
internal fun ScheduleSection(
    state: UiSnapshot,
    scheduleSection: Int,
    onSelectSection: (Int) -> Unit,
    scheduleCategoryId: String?,
    onSelectCategoryId: (String?) -> Unit,
    showsAddButton: Boolean,
    onEditItem: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    setDay: (LocalDate, DayKind?) -> Unit,
    addPause: (Pause) -> Unit,
    addPauseForAll: (LocalDate, LocalDate) -> Unit,
    removePause: (Long) -> Unit
) {
    val reminderListState = rememberLazyListState()
    val dayListState = rememberLazyListState()
    val pauseListState = rememberLazyListState()
    val selectedCategoryId = scheduleCategoryId?.takeIf { id ->
        state.categories.any { it.name == id }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxCategoryFilterHeight = maxHeight * 0.45f
        Column(Modifier.fillMaxSize()) {
            ScheduleSectionTabs(scheduleSection, onSelectSection)
            if (scheduleSection == 0) {
                ScheduleCategoryFilter(
                    categories = state.categories,
                    selectedId = selectedCategoryId,
                    onSelect = onSelectCategoryId,
                    modifier = Modifier
                        .heightIn(max = maxCategoryFilterHeight)
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
                )
            }
            key(scheduleSection) {
                LazyColumn(
                    state = when (scheduleSection) {
                        0 -> reminderListState
                        1 -> dayListState
                        else -> pauseListState
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(
                        start = 20.dp, end = 20.dp,
                        top = if (scheduleSection == 0) 4.dp else 12.dp,
                        bottom = if (showsAddButton) 112.dp else 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (scheduleSection == 0) 8.dp else 16.dp)
                ) {
                    state.error?.let { error -> item { NoticeCard(error, true) } }
                    when (scheduleSection) {
                        0 -> {
                            val visibleItems = scheduleDisplayOrder(state.items, selectedCategoryId)
                            if (state.items.isEmpty()) item {
                                val emptyScheduleDesc = if (state.categories.isEmpty()) {
                                    "まず下の「カテゴリーを追加」からカテゴリーを作成してください。"
                                } else {
                                    "曜日や時刻を選んで、通知したい予定を登録できます。"
                                }
                                EmptyState(Icons.Outlined.AddAlarm, "最初の予定を登録", emptyScheduleDesc)
                            } else if (visibleItems.isEmpty()) item {
                                EmptyState(Icons.Outlined.EventAvailable, "このカテゴリーに予定はありません",
                                    "「すべて」を選ぶと、登録した予定をすべて表示します。")
                            }
                            items(visibleItems, key = { it.id }) { item ->
                                ItemCard(item, edit = { onEditItem(item.id) }, channel = { onOpenChannel(item.id) },
                                    onDelete = { onDeleteItem(item.id) })
                            }
                        }
                        1 -> item { DayEditor(state, setDay) }
                        2 -> item { PauseEditor(state, addPause, addPauseForAll, removePause) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSectionTabs(selected: Int, onSelect: (Int) -> Unit) {
    PrimaryTabRow(
        selectedTabIndex = selected,
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        listOf("リマインダー", DAY_CALENDAR_TAB_LABEL, NOTIFICATION_PAUSE_TITLE).forEachIndexed { index, title ->
            Tab(
                selected = selected == index,
                onClick = { onSelect(index) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    title,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleCategoryFilter(
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "カテゴリーで絞り込む",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedId == null,
                    onClick = { onSelect(null) },
                    label = { Text("すべて") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                categories.forEach { category ->
                    key(category.name) {
                        FilterChip(
                            selected = selectedId == category.name,
                            onClick = { onSelect(category.name) },
                            label = { Text(category.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemCard(item: ReminderItem, edit: () -> Unit, channel: () -> Unit, onDelete: () -> Unit) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val time = scheduleDisplayTime(item)?.toString() ?: "時刻なし"
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(time + if (item.enabled) " · 有効" else " · 停止",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (item.category.repeats) "完了ボタンあり" else "通知のみ",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "詳細を閉じる" else "詳細を表示")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = item.title + "の操作")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("編集") }, onClick = { menuOpen = false; edit() })
                        DropdownMenuItem(text = { Text("音・バイブの設定") }, onClick = { menuOpen = false; channel() })
                        DropdownMenuItem(text = { Text("削除") }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
            if (expanded) ScheduleDetails(item)
        }
    }
}

@Composable
private fun ScheduleDetails(item: ReminderItem) {
    HorizontalDivider()
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.category.label, style = MaterialTheme.typography.labelLarge)
        if (item.commonTimes != null) {
            Text((if (item.category.allowsHolidays) "共通  " else "通常日  ") + item.commonTimes.joinToString(" / ").ifEmpty { "通知なし" },
                style = MaterialTheme.typography.bodyMedium)
        } else {
            val groups = DayOfWeek.entries.filter { item.weekly[it].orEmpty().isNotEmpty() }.groupBy { item.weekly[it] }
            groups.forEach { (times, days) ->
                Text(days.joinToString("・") { weekdays[it.value - 1] } + "  " + times.orEmpty().joinToString(" / "),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (item.category.allowsHolidays) {
            Text("休日・祝日・休暇  " + item.holidayTimes.joinToString(" / ").ifEmpty {
                if (item.commonTimes.orEmpty().isEmpty()) "通知なし" else "共通の時刻"
            },
                style = MaterialTheme.typography.bodyMedium)
        }
        if (item.category.repeats) {
            Text("催促 " + item.repeatMinutes + "分ごと", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
