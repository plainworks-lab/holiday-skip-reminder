package com.example.myreminder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.myreminder.BuildConfig
import com.example.myreminder.R
import com.example.myreminder.domain.*

@Composable
internal fun SettingsScreen(
    state: UiSnapshot,
    permission: () -> Unit,
    exact: () -> Unit,
    notifications: () -> Unit,
    backupActions: BackupActions?,
    setCalendarAutoRule: (CalendarAutoRule) -> Unit,
    openHistory: () -> Unit,
    openGuide: () -> Unit,
    resetSetup: ((ResetPreview, (Result<Boolean>) -> Unit) -> Unit)?
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        OutlinedButton(onClick = openGuide, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("はじめての設定")
        }
        CalendarAutoRuleSettings(state.calendarAutoRule, setCalendarAutoRule)
        if (backupActions != null) BackupSettings(backupActions, state.ready)
        if (resetSetup != null) {
            ResetSettings(ResetPreview(state.overrides.size, state.categories.size, state.items.size,
                state.pauses.size, state.calendarAutoRule != CalendarAutoRule.DEFAULT), backupActions?.saveFile, resetSetup)
        }

        OutlinedCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("通知とアラーム", style = MaterialTheme.typography.titleMedium)
                Text("通知 " + if (state.notifications) "許可済み" else "未許可・端末側でオフ")
                Text("通知を拒否している間も予定は保存されますが、お知らせは表示できません。", style = MaterialTheme.typography.bodyMedium)
                if (!state.notifications) Button(onClick = permission, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        if (state.notificationPermissionAction == NotificationPermissionAction.OPEN_APP_SETTINGS) {
                            "設定画面で通知を許可する"
                        } else {
                            "通知を許可する"
                        }
                    )
                }
                OutlinedButton(onClick = notifications, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Androidの通知設定") }
                HorizontalDivider()
                Text("正確なアラーム " + if (state.exact) "利用可能" else "未許可")
                Text("未許可の場合は通知が遅れることがあります。", style = MaterialTheme.typography.bodyMedium)
                if (!state.exact) Button(onClick = exact, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("アラーム権限を設定する") }
            }
        }
        OutlinedButton(onClick = openHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.History, contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp)); Text("履歴")
        }
        OutlinedCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("通知の動作", style = MaterialTheme.typography.titleMedium)
                Text("音とバイブは「予定」内の各項目から変更できます。端末の通常・バイブ・サイレント・おやすみモードを尊重します。")
                Text("省電力制御により、分単位の催促間隔は保証されません。強制停止した場合は、アプリを開いて予定を復元してください。")
                Text("独自の夜間停止はありません。一時的に止めるときは「予定」→「$NOTIFICATION_PAUSE_TITLE」を使います。")
            }
        }
        OutlinedCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("カレンダーとアプリ情報", style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.calendar_holiday_policy))
                Text(stringResource(R.string.calendar_holiday_feedback))
                Text("日ごとの扱いは「予定」→「$DAY_CALENDAR_TITLE」で変更できます。外部カレンダーとの自動連携は未接続です。")
                Text(stringResource(R.string.app_version_details, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.app_build_date, BuildConfig.BUILD_DATE_JST),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
