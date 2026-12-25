package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.ResetPreview

@Composable
internal fun ResetSettings(
    snapshot: ResetPreview,
    backup: (() -> Unit)?,
    reset: (ResetPreview, (Result<Boolean>) -> Unit) -> Unit
) {
    var pending by remember { mutableStateOf<ResetPreview?>(null) }
    var checked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    OutlinedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("登録データの一括消去", style = MaterialTheme.typography.titleMedium)
            Text("休日設定、カテゴリー、リマインダーをまとめて消去します。履歴は残ります。")
            OutlinedButton(
                onClick = { pending = snapshot; checked = false; message = null },
                enabled = snapshot.hasData && !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("消去する内容を確認", color = if (snapshot.hasData) MaterialTheme.colorScheme.error else LocalContentColor.current) }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    pending?.let { preview ->
        AlertDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = { Text("登録データを一括消去しますか？") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("日別設定 ${preview.dates}件、カテゴリー ${preview.categories}件、リマインダー ${preview.reminders}件、通知休止 ${preview.pauses}件を消去します。停止中の予定や初期カテゴリーも対象です。")
                    Text("曜日・祝日のルールは初期値に戻り、予定の通知と催促は止まります。履歴、内蔵の日本の祝日、端末の通知権限は残ります。")
                    Text("元に戻すには、先にこの画面からバックアップを保存してください。古いバックアップには通知の休止が含まれません。")
                    if (backup != null) OutlinedButton(
                        onClick = { checked = false; backup() }, enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("先にバックアップを保存") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, { checked = it }, enabled = !busy)
                        Text("消去する内容を確認しました")
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }, enabled = !busy) { Text("キャンセル") }
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    reset(preview) { result ->
                        busy = false
                        pending = null
                        message = result.fold(
                            onSuccess = { cleared ->
                                if (cleared) "登録データを消去しました。履歴は残っています。"
                                else "登録データは消去済みです。通知を消すため右上の更新ボタンを押してください。"
                            },
                            onFailure = { "消去できませんでした。データは変更していません。内容を再確認してください。" }
                        )
                    }
                }, enabled = checked && !busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("一括消去する") }
            }
        )
    }
}
