package com.example.myreminder.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.BackupRestorePlan
import com.example.myreminder.domain.ReminderBackup

class BackupActions(
    val export: ((Result<String>) -> Unit) -> Unit,
    val saveFile: () -> Unit,
    val preview: (String, Boolean, (Result<BackupRestorePlan>) -> Unit) -> Unit,
    val restore: (String, Boolean, BackupRestorePlan, (Result<Boolean>) -> Unit) -> Unit
)

@Composable
internal fun BackupSettings(actions: BackupActions, enabled: Boolean) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var message by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    OutlinedCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("バックアップと復元", style = MaterialTheme.typography.titleMedium)
            Text("休日の設定、カテゴリー、予定、通知の休止をテキストで保存できます。履歴と端末の権限は含みません。")
            Text("内容は暗号化されません。個人的な予定が含まれる場合は保存先にご注意ください。",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                exporting = true
                message = null
                actions.export { result ->
                    exporting = false
                    message = result.fold(onSuccess = { text ->
                        runCatching {
                            val clip = ClipData.newPlainText("休日スキップリマインダーのバックアップ", text)
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            checkNotNull(clipboard).setPrimaryClip(clip)
                        }.fold(
                            onSuccess = { "コピーしました。メモやテキストファイルに貼り付けて保存してください。" },
                            onFailure = { "コピーできませんでした。もう一度お試しください。" }
                        )
                    }, onFailure = { "バックアップテキストを作成できませんでした。" })
                }
            }, enabled = enabled && !exporting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("バックアップテキストをコピー")
            }
            OutlinedButton(onClick = actions.saveFile, enabled = enabled && !exporting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("テキストファイルに保存（.txt）") }
            OutlinedButton(onClick = { message = null; dialog = true }, enabled = enabled && !exporting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("貼り付けて復元") }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (dialog) BackupRestoreDialog(actions, onDismiss = { dialog = false }, onRestored = { plan, rearmed ->
        dialog = false
        message = "復元しました。既存の予定は削除していません。" +
            (if (rearmed) "" else " 通知の再設定を確認できなかったため、右上の更新ボタンを押してください。") +
            (if (plan.conflicts == 0) "" else " 見送った${plan.conflicts}件は変更していません。")
    })
}

@Composable
private fun BackupRestoreDialog(
    actions: BackupActions,
    onDismiss: () -> Unit,
    onRestored: (BackupRestorePlan, Boolean) -> Unit
) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val keyboard = LocalSoftwareKeyboardController.current
    // Avoid putting reminder contents in the activity's saved-state bundle.
    var input by remember { mutableStateOf("") }
    var rule by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<BackupRestorePlan?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun setInput(value: String) {
        preview = null
        if (value.length > ReminderBackup.MAX_TEXT) {
            input = ""
            problem = "テキストが長すぎます。"
        } else {
            input = value
            problem = null
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("バックアップを復元") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("既存の予定・カテゴリー・日別設定は削除せず、内容が異なる同じデータは変更しません。")
                if (preview == null) {
                    OutlinedTextField(input, ::setInput, modifier = Modifier.fillMaxWidth(), enabled = !busy,
                        label = { Text("バックアップテキスト") }, minLines = 3, maxLines = 4)
                    TextButton(enabled = !busy, onClick = {
                        val clip = clipboard?.primaryClip
                        val value = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text else null
                        if (value == null) {
                            setInput("")
                            problem = "コピーしたテキストが見つかりません。"
                        } else setInput(value.toString())
                    }) { Text("クリップボードから貼り付け") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(rule, { rule = it }, enabled = !busy)
                        Text("曜日・祝日の自動休日ルールも入れ替える")
                    }
                    Text("自動休日ルールを入れ替えると、既存の予定が鳴る日も変わる場合があります。",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    val p = checkNotNull(preview)
                    Text("追加：日別設定 ${p.days.size}件／カテゴリー ${p.addCategories.size + p.reactivateCategories.size}件／予定 ${p.items.size}件")
                    if (p.olderBackupWithoutPauses) Text("このバックアップには通知の休止が含まれていません。")
                    else Text("追加：通知の休止 ${p.pauses.size}件")
                    if (p.updatePresets.isNotEmpty()) Text("未使用の初期カテゴリーを ${p.updatePresets.size}件更新")
                    if (p.rule != null) Text("曜日・祝日の自動休日ルールを置き換えます。")
                    Text("変更なし：登録済み ${p.alreadyPresent}件／見送り ${p.conflicts}件")
                    if (!p.hasChanges) Text("追加・変更するデータはありません。")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                if (preview != null) { preview = null; problem = null } else onDismiss()
            }) { Text(if (preview == null) "閉じる" else "戻る") }
        },
        confirmButton = {
            val plan = preview
            TextButton(enabled = !busy && input.isNotBlank() && (plan == null || plan.hasChanges),
                onClick = {
                    keyboard?.hide()
                    problem = null
                    busy = true
                    if (plan == null) {
                        actions.preview(input, rule) { result ->
                            busy = false
                            result.onSuccess { preview = it }.onFailure {
                                problem = "バックアップを読み取れません。コピーした全文と形式を確認してください。"
                            }
                        }
                    } else {
                        actions.restore(input, rule, plan) { result ->
                            busy = false
                            result.onSuccess { onRestored(plan, it) }.onFailure {
                                preview = null
                                problem = "復元できませんでした。もう一度内容を確認してください。"
                            }
                        }
                    }
                }) { Text(if (plan == null) "内容を確認" else "復元する") }
        })
}
