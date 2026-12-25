package com.example.myreminder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.*
import java.time.DayOfWeek
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TimeRow(label: String, text: String, emptyText: String = "通知なし", change: (String) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val times = Planner.parseTimes(text)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("時刻を追加")
            }
        }
        if (times.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            times.forEach { time ->
                InputChip(selected = false, onClick = { change(times.filter { it != time }.joinToString(",")) },
                    label = { Text(time.toString()) },
                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label + " " + time + "を削除" })
            }
        }
    }
    if (picking) {
        val now = LocalTime.now().plusMinutes(5)
        val picker = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute, is24Hour = true)
        AlertDialog(onDismissRequest = { picking = false }, title = { Text(label + "の時刻") },
            text = { TimeInput(picker) },
            confirmButton = { TextButton(onClick = {
                change((times + LocalTime.of(picker.hour, picker.minute)).distinct().sorted().joinToString(","))
                picking = false
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text("追加") } },
            dismissButton = { TextButton(onClick = { picking = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("戻る") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemEditorScreen(original: ReminderItem?, categories: List<Category>, onSave: (ReminderItem) -> Unit, cancel: () -> Unit, channel: (String) -> Unit) {
    val defaultCategory = categories.firstOrNull { it.name == Category.MEDICINE.name } ?: categories.firstOrNull() ?: return
    var title by rememberSaveable(original?.id) { mutableStateOf(original?.title ?: "") }
    var categoryId by rememberSaveable(original?.id) { mutableStateOf((original?.category ?: defaultCategory).name) }
    val category = categories.firstOrNull { it.name == categoryId } ?: defaultCategory
    var commonMode by rememberSaveable(original?.id) { mutableStateOf(original == null || original.commonTimes != null) }
    var common by rememberSaveable(original?.id) { mutableStateOf(original?.commonTimes?.joinToString(",").orEmpty()) }
    var week by rememberSaveable(original?.id) {
        mutableStateOf(DayOfWeek.values().map { original?.weekly?.get(it).orEmpty().joinToString(",") })
    }
    var holidays by rememberSaveable(original?.id) { mutableStateOf(original?.holidayTimes?.joinToString(",") ?: "") }
    var repeat by rememberSaveable(original?.id) { mutableStateOf((original?.repeatMinutes ?: 10).toString()) }
    var enabled by rememberSaveable(original?.id) { mutableStateOf(original?.enabled ?: true) }
    var sound by rememberSaveable(original?.id) { mutableStateOf(original?.sound ?: true) }
    var vibrate by rememberSaveable(original?.id) { mutableStateOf(original?.vibrate ?: true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val dirty = title != (original?.title ?: "") || category.name != (original?.category ?: defaultCategory).name ||
        commonMode != (original == null || original.commonTimes != null) ||
        common != original?.commonTimes?.joinToString(",").orEmpty() ||
        week != DayOfWeek.values().map { original?.weekly?.get(it).orEmpty().joinToString(",") } ||
        holidays != (original?.holidayTimes?.joinToString(",") ?: "") || repeat != (original?.repeatMinutes ?: 10).toString() ||
        enabled != (original?.enabled ?: true) || sound != (original?.sound ?: true) || vibrate != (original?.vibrate ?: true)
    val goBack = { if (dirty) discard = true else cancel() }
    BackHandler { goBack() }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(title = { Text(if (original == null) "リマインダーを追加" else "リマインダーを編集") },
                navigationIcon = {
                    IconButton(onClick = goBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "保存せず戻る")
                    }
                })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    Button(onClick = {
                        when (
                            val result = validateItemEditorInput(
                                ItemEditorInput(
                                    originalId = original?.id,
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
                            )
                        ) {
                            is ItemEditorValidationResult.Valid -> {
                                keyboard?.hide()
                                onSave(result.item)
                            }
                            is ItemEditorValidationResult.Invalid -> {
                                error = result.message
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp)); Text("予定を保存")
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (original == null) {
                Text("使いたいカテゴリーがなければ、先に「カテゴリー」タブで作ります。ここでカテゴリーを選び、名前と通知時刻を設定してください。",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("カテゴリー", style = MaterialTheme.typography.titleSmall)
                CategoryPicker(category, categories, wrap = true) { categoryId = it.name }
            }
            val trimmedTitleLength = title.trim().length
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= ReminderItem.MAX_TITLE_LENGTH || it.length < title.length) title = it },
                label = { Text("項目名を入力（必須）") },
                placeholder = { Text("例：朝の服薬") },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                isError = trimmedTitleLength > ReminderItem.MAX_TITLE_LENGTH,
                supportingText = {
                    Text(
                        if (trimmedTitleLength > ReminderItem.MAX_TITLE_LENGTH) {
                            "項目名は${ReminderItem.MAX_TITLE_LENGTH}文字までです。"
                        } else {
                            "$trimmedTitleLength / ${ReminderItem.MAX_TITLE_LENGTH}文字"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )
            if (!category.repeats) Text("通知のみ", style = MaterialTheme.typography.labelLarge)
            SwitchRow("この予定の通知", enabled) { enabled = it }
            OutlinedCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("通知する時刻", style = MaterialTheme.typography.titleMedium)
                    SwitchRow("曜日ごとに変える", !commonMode) { commonMode = !it }
                    if (commonMode) {
                        TimeRow(if (category.allowsHolidays) "共通の時刻" else "通常日の共通時刻", common) { common = it }
                    } else {
                        for (index in 0..6) {
                            TimeRow(weekdays[index] + "曜日", week[index]) { updated ->
                                week = week.toMutableList().apply { this[index] = updated }
                            }
                            if (index < 6) HorizontalDivider()
                        }
                    }
                }
            }
            if (category.allowsHolidays) {
                OutlinedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TimeRow("休日・祝日・休暇", holidays, if (commonMode && common.isNotBlank()) "共通の時刻を使う" else "通知なし") { holidays = it }
                        Text(if (commonMode) "休日だけ時刻を変えたいときに指定します。" else "例外カレンダーで「通常」にした日は、曜日別の時刻を使います。",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                NoticeCard(if (commonMode) "通常の日だけ通知します。" else "通常の日だけ通知します。土日などを「通常」にする場合も、その曜日の時刻を登録してください。")
            }
            if (category.repeats) {
                OutlinedTextField(repeat, { repeat = it }, label = { Text("完了までの催促間隔") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = { Text("分") }, supportingText = { Text("1～1440分。端末の省電力制御により遅れる場合があります。") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            OutlinedCard {
                Column(Modifier.padding(16.dp)) {
                    Text("音とバイブ", style = MaterialTheme.typography.titleMedium)
                    if (original == null) {
                        SwitchRow("通知音", sound) { sound = it }
                        SwitchRow("バイブ", vibrate) { vibrate = it }
                    } else {
                        Text("音・バイブの変更はAndroidの通知設定で行います。端末で選んだ設定を優先します。",
                            modifier = Modifier.padding(vertical = 12.dp))
                        OutlinedButton(onClick = { channel(original.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("この項目の通知設定")
                        }
                    }
                }
            }
            if (original != null) Text("保存すると、この項目の完了待ちは未確認として終了し、次の予定から再計算します。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("変更を破棄しますか？") },
        text = { Text("編集内容はまだ保存されていません。") },
        confirmButton = { TextButton(onClick = cancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("破棄して戻る") } },
        dismissButton = { TextButton(onClick = { discard = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("編集を続ける") } })
}
