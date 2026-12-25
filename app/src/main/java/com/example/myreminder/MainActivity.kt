package com.example.myreminder

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Handler
import android.os.Looper
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.time.ZoneId
import androidx.compose.runtime.*
import androidx.core.net.toUri
import com.example.myreminder.domain.*
import com.example.myreminder.runtime.*
import com.example.myreminder.ui.*
import java.time.Instant
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var state by mutableStateOf(UiSnapshot())
    private var saveFeedback by mutableStateOf<SaveFeedback?>(null)
    private var saveSequence = 0L
    private var uiMessage by mutableStateOf<UiMessage?>(null)
    private var messageSequence = 0L
    private var pendingSkip by mutableStateOf<String?>(null)
    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }
    private val screenHandler = Handler(Looper.getMainLooper())
    private val updateScreen = object : Runnable {
        override fun run() { refresh(); screenHandler.postDelayed(this, 30_000) }
    }
    override fun onStart() { super.onStart(); screenHandler.postDelayed(updateScreen, 30_000) }
    override fun onStop() { screenHandler.removeCallbacks(updateScreen); super.onStop() }
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val backupFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) backupWork({ result ->
            val message = if (result.isSuccess) "バックアップをテキストファイルに保存しました。"
                else "バックアップを保存できませんでした。保存先と空き容量を確認してください。"
            uiMessage = UiMessage(++messageSequence, message)
        }) { engine ->
            val text = engine.exportBackup()
            checkNotNull(contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use {
                it.write(text)
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        pendingSkip = savedInstanceState?.getString(KEY_PENDING_SKIP)
        readAction(intent)
        setContent {
            ReminderTheme {
                ReminderApp(state, pendingSkip, saveFeedback,
                    save = { item -> work { engine ->
                        val nextDue = engine.save(item)?.due
                        runOnUiThread { saveFeedback = SaveFeedback(++saveSequence, nextDue) }
                    } },

                    backupActions = BackupActions(
                        export = { callback -> backupWork(callback) { it.exportBackup() } },
                        saveFile = {
                            try { backupFile.launch("my-reminder-backup-" + LocalDate.now() + ".txt") }
                            catch (_: android.content.ActivityNotFoundException) {
                                uiMessage = UiMessage(++messageSequence, "保存画面を開けません。テキストのコピーをお使いください。")
                            }
                        },
                        preview = { text, replace, callback -> backupWork(callback) { it.previewBackup(text, replace) } },
                        restore = { text, replace, plan, callback ->
                            backupWork(callback) { it.restoreBackup(text, replace, plan) }
                        }
                    ),
                    resetSetup = { confirmed, callback -> backupWork(callback) { it.applySetupReset(confirmed) } },
                    deleteItem = { id -> work { it.deleteItem(id) } },
                    finish = { key, status -> work { it.finish(key, status) }; pendingSkip = null },
                    cancelSkip = { pendingSkip = null },
                    setDay = { date, kind -> work { it.setDay(date, kind) } },
                    setCalendarAutoRule = { rule -> work { it.setCalendarAutoRule(rule) } },
                    createCategory = { name, complete -> work { it.createCategory(name, complete) } },
                    updateCategory = { id, name, complete -> work { it.updateCategory(id, name, complete) } },
                    archiveCategory = { id -> work { it.archiveCategory(id) } },
                    addPause = { pause -> work {
                        val added = it.addPause(pause)
                        val message = if (added) "${pause.category.label}の休止期間を追加しました。" else "同じ休止期間がすでに登録されています。"
                        runOnUiThread { uiMessage = UiMessage(++messageSequence, message) }
                    } },
                    addPauseForAll = { start, end -> work {
                        val added = it.addPauseForAll(start, end)
                        val message = if (added > 0) "${added}件のカテゴリーに休止期間を追加しました。" else "すべてのカテゴリーに同じ休止期間がすでに登録されています。"
                        runOnUiThread { uiMessage = UiMessage(++messageSequence, message) }
                    } },
                    removePause = { id -> work { it.removePause(id) } },
                    permission = {
                        if (notificationPermissionAction() == NotificationPermissionAction.REQUEST_RUNTIME_PERMISSION) {
                            prefs.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, true).apply()
                            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                        }
                    },
                    exact = {
                        if (Build.VERSION.SDK_INT >= 31) openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, ("package:" + packageName).toUri()))
                    },
                    channel = { id ->
                        openSettings(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, "item_" + id))
                    },
                    appNotifications = {
                        openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    },
                    refresh = { refresh() },
                    deleteHistory = { key -> work { synchronized(AppRuntime.lock) { AppRuntime.store(applicationContext).deleteHistoryEntry(key) } } },
                    deleteAllHistory = { work { synchronized(AppRuntime.lock) { AppRuntime.store(applicationContext).deleteAllHistory() } } },
                    feedback = uiMessage
                )
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingSkip?.let { outState.putString(KEY_PENDING_SKIP, it) }
    }
    override fun onResume() { super.onResume(); refresh() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); readAction(intent); refresh() }
    private fun readAction(intent: Intent) {
        val key = intent.getStringExtra("skipKey")
        if (key != null) {
            pendingSkip = key
            intent.removeExtra("skipKey")
        }
    }
    private fun notificationPermissionAction(): NotificationPermissionAction {
        val runtimeGranted = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val requestedBefore = prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, false)
        val shouldShowRationale = Build.VERSION.SDK_INT >= 33 &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        return NotificationPermissionPolicy.action(Build.VERSION.SDK_INT, runtimeGranted, requestedBefore, shouldShowRationale)
    }
    private fun openSettings(intent: Intent) {
        try { startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
            state = state.copy(error = "この端末では設定画面を開けません。Androidの設定から本アプリの権限を確認してください。")
        }
    }
    private fun work(action: (ReminderEngine) -> Unit) {
        AppRuntime.executor.execute {
            try { action(ReminderEngine(applicationContext)); loadState() }
            catch (e: Exception) { runOnUiThread { state = state.copy(ready = true, error = "処理に失敗しました：" + e.message) } }
        }
    }
    private fun <T> backupWork(callback: (Result<T>) -> Unit, action: (ReminderEngine) -> T) {
        AppRuntime.executor.execute {
            val result = try { Result.success(action(ReminderEngine(applicationContext))) }
                catch (e: Exception) { Result.failure(e) }
            runOnUiThread { if (!isDestroyed) callback(result) }
            if (result.isSuccess) runCatching { loadState() }
        }
    }
    private fun refresh() = work { it.tick() }
    private fun loadState() {
        val db = AppRuntime.store(applicationContext)
        val manager = getSystemService(NotificationManager::class.java)
        val allowed = manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        val exact = Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val now = System.currentTimeMillis()
        val nowMinute = truncateToMinute(now)
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val baseSnapshot = UiSnapshot(ready = true, items = db.items(), history = db.history(), plans = db.plans(),
            overrides = db.overrides(), calendarAutoRule = db.calendarAutoRule(), pauses = db.pauses(), notifications = allowed, exact = exact, active = db.occurrences(true),
            todayOccurrences = db.occurrencesOn(date, zone), processedToday = db.processedOn(date), historyCount = db.historyCount(), categories = db.categories(),
            today = date, nowMillis = nowMinute)
        runOnUiThread {
            state = baseSnapshot.copy(notificationPermissionAction = notificationPermissionAction())
        }
    }
    companion object {
        private const val KEY_PENDING_SKIP = "pending_skip"
        private const val PREFS_NAME = "my_reminder_ui"
        private const val KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
    }
}
