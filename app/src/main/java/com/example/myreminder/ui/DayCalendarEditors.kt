package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.*
import java.time.DayOfWeek
import java.time.LocalDate

private fun dayKindLabel(kind: DayKind?): String = when (kind) {
    null -> "自動"
    DayKind.WORK -> "通常"
    DayKind.HOLIDAY -> "休日"
    DayKind.PAID_LEAVE -> "有休"
}

@Composable
internal fun DayEditor(state: UiSnapshot, setDay: (LocalDate, DayKind?) -> Unit) {
    var selectedDate by rememberSaveable { mutableStateOf(state.today.toString()) }
    val day = LocalDate.parse(selectedDate)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(DAY_CALENDAR_TITLE, style = MaterialTheme.typography.titleMedium)
        Text("日付を選ぶと、その日だけの通知時刻の扱いを変更できます。",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        JapanHolidays.expiryWarningMessage(state.today)?.let { NoticeCard(it) }
        DateField("変更する日", day) { selectedDate = it.toString() }
        val autoKind = state.calendarAutoRule.kind(day, JapanHolidays)
        val autoTime = if (autoKind == DayKind.WORK) "通常の時刻" else "休日用の時刻"
        val savedKind = state.overrides[day]
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CalendarDayOption("いつもの設定どおりに通知する", "この日は「$autoTime」を使います。",
                example = "平日は出勤、土日祝は休み",
                selected = savedKind == null) { setDay(day, null) }
            CalendarDayOption("この日だけ通常の時刻にする", "休みの曜日や祝日でも、通常の時刻を使います。",
                example = "普段は休みの土曜に、出勤",
                selected = savedKind == DayKind.WORK) { setDay(day, DayKind.WORK) }
            CalendarDayOption("この日だけ休日の時刻にする",
                if (savedKind == DayKind.PAID_LEAVE) "登録済みの「有休」です。通常の日だけの通知は鳴りません。"
                else "休日用の時刻を使います。通常の日だけの通知は鳴りません。",
                example = "普段は出勤の月曜に有休",
                selected = savedKind == DayKind.HOLIDAY || savedKind == DayKind.PAID_LEAVE) {
                setDay(day, DayKind.HOLIDAY)
            }
        }
        if (state.overrides.isNotEmpty()) Text("個別に変更した日", style = MaterialTheme.typography.titleSmall)
        state.overrides.forEach { (date, kind) ->
            OutlinedCard {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(date.toString(), style = MaterialTheme.typography.bodyLarge)
                        Text(dayKindLabel(kind),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = { setDay(date, null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("自動に戻す") }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayOption(title: String, description: String, example: String, selected: Boolean, onSelect: () -> Unit) {
    OutlinedCard(colors = CardDefaults.outlinedCardColors(
        containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    )) {
        Row(Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = { if (!selected) onSelect() })
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("（例：$example）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val calendarWeekdayNames = listOf("月", "火", "水", "木", "金", "土", "日")

private fun CalendarAutoRule.summary(): String {
    val days = DayOfWeek.values().filter(::includes).map { calendarWeekdayNames[it.value - 1] }
    val parts = days + if (includeHolidays) listOf("祝日") else emptyList()
    return if (parts.isEmpty()) "休日扱いにする日なし" else "休日扱い：${parts.joinToString("・")}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalendarAutoRuleSettings(rule: CalendarAutoRule, save: (CalendarAutoRule) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftValue by rememberSaveable { mutableStateOf(rule.encode()) }
    val draft = CalendarAutoRule.decode(draftValue)
    OutlinedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("いつもの休み", style = MaterialTheme.typography.titleMedium)
            Text(rule.summary())
            Text("選んだ日は休日用の時刻を使います。特定の日だけ変える場合は「例外カレンダー」を使います。",
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { draftValue = rule.encode(); editing = true },
                modifier = Modifier.heightIn(min = 48.dp)) { Text("休みの曜日・祝日を変更") }
        }
    }
    if (editing) AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text("いつもの休み") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("休日用の時刻を使う曜日を選んでください。何も選ばなければ、曜日では切り替えません。")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.values().forEach { day ->
                        val name = calendarWeekdayNames[day.value - 1]
                        FilterChip(selected = draft.includes(day),
                            onClick = { draftValue = draft.withDayToggled(day).encode() },
                            label = { Text(name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .semantics { contentDescription = name + "曜日" })
                    }
                }
                SwitchRow("祝日も休日扱いにする", draft.includeHolidays) {
                    draftValue = draft.copy(includeHolidays = it).encode()
                }
                Text("保存すると、登録済みの予定にも適用されます。例外カレンダーで個別に設定した日はその設定が優先されます。")
                TextButton(onClick = { draftValue = CalendarAutoRule.DEFAULT.encode() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("初期設定（土日祝）に戻す") }
            }
        },
        confirmButton = { TextButton(onClick = { editing = false; save(draft) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("保存") } },
        dismissButton = { TextButton(onClick = { editing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("キャンセル") } }
    )
}
