package com.example.myreminder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun LazyListScope.todaySection(
    state: UiSnapshot,
    onComplete: (String) -> Unit,
    onSkip: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDayCalendar: () -> Unit
) {
    val date = state.today
    val rows = TodayTimeline.entries(date, ZoneId.systemDefault(), state.items,
        DayCalendar(JapanHolidays, state.overrides, autoRule = state.calendarAutoRule), state.pauses.map { it.pause },
        (state.todayOccurrences + state.active).distinctBy { it.key }, state.processedToday)
    item {
        Text(date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.JAPANESE)),
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CountCard("未完了", TodayTimeline.pendingCount(rows, state.nowMillis), true, Modifier.weight(1f))
            CountCard("完了", rows.count { it.status == Status.COMPLETED }, false, Modifier.weight(1f))
        }
    }
    if (!state.notifications || !state.exact) item {
        NoticeCard(if (!state.notifications) "通知がオフです。設定から通知を許可してください。"
            else "正確なアラームが未許可です。通知が遅れる場合があります。",
            action = onOpenSettings, actionLabel = "設定を開く")
    }
    JapanHolidays.expiryWarningMessage(state.today)?.let { warning ->
        item {
            NoticeCard(
                text = warning,
                action = onOpenDayCalendar,
                actionLabel = "例外カレンダーを開く"
            )
        }
    }
    item { Text("今日の予定", style = MaterialTheme.typography.titleMedium) }
    if (rows.isEmpty()) item {
        val emptyMessage = if (state.categories.isEmpty()) {
            "下の「カテゴリーを追加」からカテゴリーを作成すると、リマインダーを登録できます。"
        } else {
            "下の「リマインダーを追加」から、毎日のリマインダーを登録しましょう。"
        }
        EmptyState(Icons.Outlined.EventAvailable, "今日は予定がありません", emptyMessage)
    }
    items(rows, key = { it.key }) { row ->
        TodayCard(row, state.today, state.nowMillis, complete = { onComplete(row.key) }, skip = { onSkip(row.key) })
    }
}

@Composable
private fun CountCard(title: String, count: Int, emphasis: Boolean, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor =
        if (emphasis) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(count.toString() + " 件", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

internal enum class TodayCardVisualState {
    COMPLETED,
    ACTIVE,
    UPCOMING,
    ELAPSED,
    SKIPPED,
    UNCONFIRMED,
    NOTIFIED
}

internal fun todayCardVisualState(row: TodayEntry, nowMillis: Long): TodayCardVisualState = when (row.status) {
    Status.COMPLETED -> TodayCardVisualState.COMPLETED
    Status.ACTIVE -> TodayCardVisualState.ACTIVE
    Status.SKIPPED -> TodayCardVisualState.SKIPPED
    Status.UNCONFIRMED -> TodayCardVisualState.UNCONFIRMED
    Status.NOTIFIED -> TodayCardVisualState.NOTIFIED
    null -> if (row.due > nowMillis) TodayCardVisualState.UPCOMING else TodayCardVisualState.ELAPSED
}

internal fun todayCardStatusLabel(row: TodayEntry, nowMillis: Long): String =
    row.status?.label ?: if (row.due > nowMillis) "これから" else "時刻経過"

internal fun isMutedTodayCardVisualState(state: TodayCardVisualState): Boolean =
    state == TodayCardVisualState.COMPLETED || state == TodayCardVisualState.NOTIFIED

@Composable
private fun TodayCard(row: TodayEntry, today: LocalDate, nowMillis: Long, complete: () -> Unit, skip: () -> Unit) {
    val scheduled = Instant.ofEpochMilli(row.due).atZone(ZoneId.systemDefault())
    val visualState = todayCardVisualState(row, nowMillis)
    val muted = isMutedTodayCardVisualState(visualState)
    val label = todayCardStatusLabel(row, nowMillis)
    val colors = MaterialTheme.colorScheme
    val cardContainerColor = if (muted) {
        colors.surfaceContainerLow
    } else {
        colors.surface
    }
    val cardBorder = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> BorderStroke(1.dp, colors.outlineVariant)
        TodayCardVisualState.ACTIVE -> BorderStroke(2.dp, colors.primary)
        TodayCardVisualState.UPCOMING -> BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.6f))
        TodayCardVisualState.ELAPSED -> BorderStroke(1.5.dp, colors.outline)
        TodayCardVisualState.SKIPPED -> BorderStroke(1.dp, colors.outline)
        TodayCardVisualState.UNCONFIRMED -> BorderStroke(1.5.dp, colors.outline)
    }
    val markContainerColor = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> colors.surfaceContainerHigh
        TodayCardVisualState.ACTIVE -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val markContentColor = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> colors.onSurfaceVariant
        TodayCardVisualState.ACTIVE -> colors.onPrimaryContainer
        else -> colors.onSecondaryContainer
    }
    val statusIcon = when (visualState) {
        TodayCardVisualState.COMPLETED -> Icons.Outlined.CheckCircle
        TodayCardVisualState.ACTIVE -> Icons.Outlined.NotificationsActive
        TodayCardVisualState.UPCOMING -> Icons.Outlined.Schedule
        TodayCardVisualState.ELAPSED -> Icons.Outlined.ErrorOutline
        TodayCardVisualState.SKIPPED -> Icons.Outlined.SkipNext
        TodayCardVisualState.UNCONFIRMED -> Icons.Outlined.ErrorOutline
        TodayCardVisualState.NOTIFIED -> Icons.Outlined.Notifications
    }
    val badgeColor = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> colors.surfaceContainerHigh
        TodayCardVisualState.ACTIVE -> colors.primaryContainer
        TodayCardVisualState.UPCOMING -> colors.secondaryContainer
        TodayCardVisualState.ELAPSED -> colors.surfaceContainerHighest
        TodayCardVisualState.SKIPPED -> colors.surfaceContainerHighest
        TodayCardVisualState.UNCONFIRMED -> colors.errorContainer
    }
    val badgeContentColor = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> colors.onSurfaceVariant
        TodayCardVisualState.ACTIVE -> colors.onPrimaryContainer
        TodayCardVisualState.UPCOMING -> colors.onSecondaryContainer
        TodayCardVisualState.ELAPSED -> colors.onSurface
        TodayCardVisualState.SKIPPED -> colors.onSurface
        TodayCardVisualState.UNCONFIRMED -> colors.onErrorContainer
    }
    val badgeBorder = when (visualState) {
        TodayCardVisualState.COMPLETED, TodayCardVisualState.NOTIFIED -> BorderStroke(1.dp, colors.outlineVariant)
        TodayCardVisualState.ELAPSED, TodayCardVisualState.SKIPPED -> BorderStroke(1.dp, colors.outline)
        else -> null
    }
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = cardContainerColor),
        border = cardBorder
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryMark(row.category, containerColor = markContainerColor, contentColor = markContentColor)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Text(row.category.label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = badgeColor,
                    contentColor = badgeContentColor,
                    border = badgeBorder
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(statusIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (muted) FontWeight.Medium else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(scheduled.format(DateTimeFormatter.ofPattern("HH:mm")),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            if (scheduled.toLocalDate() != today) {
                Text("前日以前からの完了待ち / " + timeText(row.due), style = MaterialTheme.typography.bodySmall)
            }
            if (row.category.repeats) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = complete, enabled = row.canAct, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp)); Text("完了")
                    }
                    OutlinedButton(onClick = skip, enabled = row.canAct, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("スキップ") }
                }
                if (row.status == null) Text("予定時刻になったら完了・スキップを操作できます。", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CategoryMark(
    category: Category,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor
    ) {
        Icon(categoryIcon(category), contentDescription = null, Modifier.padding(12.dp).size(24.dp))
    }
}
