package com.example.myreminder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.myreminder.R
import com.example.myreminder.data.*
import com.example.myreminder.domain.*
import java.time.*
import java.time.format.DateTimeFormatter

data class UiSnapshot(
    val ready: Boolean = false, val items: List<ReminderItem> = emptyList(),
    val history: List<Occurrence> = emptyList(), val plans: List<SavedPlan> = emptyList(),
    val overrides: Map<LocalDate, DayKind> = emptyMap(), val pauses: List<SavedPause> = emptyList(),
    val calendarAutoRule: CalendarAutoRule = CalendarAutoRule.DEFAULT,
    val notifications: Boolean = false, val exact: Boolean = false, val error: String? = null,
    val active: List<Occurrence> = emptyList(), val todayOccurrences: List<Occurrence> = emptyList(),
    val processedToday: Set<String> = emptySet(), val historyCount: Int = 0, val categories: List<Category> = emptyList(),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val nowMillis: Long = 0L,
    val notificationPermissionAction: NotificationPermissionAction = NotificationPermissionAction.REQUEST_RUNTIME_PERMISSION
)
data class SaveFeedback(val sequence: Long, val due: Long?)
data class UiMessage(val sequence: Long, val text: String)

internal fun truncateToMinute(epochMillis: Long): Long =
    epochMillis - Math.floorMod(epochMillis, 60_000L)

internal fun shouldOpenSetupOnLaunch(state: UiSnapshot): Boolean =
    state.ready &&
        state.error == null &&
        state.historyCount == 0 &&
        state.overrides.isEmpty() &&
        state.calendarAutoRule == CalendarAutoRule.DEFAULT &&
        state.categories.isEmpty() &&
        state.items.isEmpty() &&
        state.pauses.isEmpty() &&
        state.active.isEmpty()

internal fun timeText(epoch: Long): String = Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("M/d HH:mm"))
internal val weekdays = listOf("月", "火", "水", "木", "金", "土", "日")
internal fun categoryIcon(category: Category): ImageVector = when (category.name) {
    Category.MEDICINE.name -> Icons.Outlined.Medication
    Category.PRESSURE.name -> Icons.Outlined.MonitorHeart
    Category.COMMUTE.name -> Icons.AutoMirrored.Outlined.DirectionsWalk
    else -> Icons.AutoMirrored.Outlined.Label
}
private val tabNames = listOf("今日", "予定", "カテゴリー", "設定")
private val tabIcons = listOf(Icons.Outlined.Today, Icons.Outlined.CalendarMonth, Icons.AutoMirrored.Outlined.Label, Icons.Outlined.Settings)
private const val HISTORY_DESTINATION = 4
private const val DAY_CALENDAR_PREFIX = "例外"
private const val DAY_CALENDAR_SUFFIX = "カレンダー"
internal const val DAY_CALENDAR_TITLE = DAY_CALENDAR_PREFIX + DAY_CALENDAR_SUFFIX
internal const val DAY_CALENDAR_TAB_LABEL = DAY_CALENDAR_PREFIX + "\n" + DAY_CALENDAR_SUFFIX
internal const val NOTIFICATION_PAUSE_TITLE = "通知の休止"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderApp(
    state: UiSnapshot, requestedSkip: String?, saveFeedback: SaveFeedback?,
    save: (ReminderItem) -> Unit, finish: (String, Status) -> Unit, cancelSkip: () -> Unit,

    setDay: (LocalDate, DayKind?) -> Unit, setCalendarAutoRule: (CalendarAutoRule) -> Unit,
    createCategory: (String, Boolean) -> Unit,
    updateCategory: (String, String, Boolean) -> Unit, archiveCategory: (String) -> Unit, addPause: (Pause) -> Unit,
    addPauseForAll: (LocalDate, LocalDate) -> Unit, removePause: (Long) -> Unit,
    permission: () -> Unit, exact: () -> Unit, channel: (String) -> Unit,
    appNotifications: () -> Unit, refresh: () -> Unit,
    deleteHistory: (String) -> Unit, deleteAllHistory: () -> Unit, deleteItem: (String) -> Unit,
    feedback: UiMessage? = null,
    backupActions: BackupActions? = null,
    resetSetup: ((ResetPreview, (Result<Boolean>) -> Unit) -> Unit)? = null
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(saveFeedback?.sequence) {
        saveFeedback?.let { snackbar.showSnackbar(NextNotification.text(it.due, today = state.today), duration = SnackbarDuration.Long) }
    }
    LaunchedEffect(feedback?.sequence) {
        feedback?.let { snackbar.showSnackbar(it.text, duration = SnackbarDuration.Short) }
    }
    val pagerState = rememberPagerState { tabNames.size }
    val tab = pagerState.currentPage
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var guidePage by rememberSaveable { mutableStateOf<SetupGuidePage?>(null) }
    var initialRouteChosen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.ready, state.error) {
        if (!initialRouteChosen && state.ready && state.error == null) {
            initialRouteChosen = true
            if (guidePage == null && shouldOpenSetupOnLaunch(state)) {
                guidePage = SetupGuidePage.HOME
            }
        }
    }
    val showingHistory = tab == 3 && showHistory
    BackHandler(enabled = showingHistory) { showHistory = false }
    fun selectTab(index: Int) {
        showHistory = false
        pagerState.requestScrollToPage(index)
    }
    var scheduleSection by rememberSaveable { mutableIntStateOf(0) }
    fun showsAddButton(page: Int) = page == 0 || (page == 1 && scheduleSection == 0)
    var scheduleCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var skip by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteKey by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    var deletingItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val skipKey = requestedSkip ?: skip
    val editor = state.items.find { it.id == editingId }

    val guide = guidePage
    if (guide != null) {
        SetupGuide(guide, open = { guidePage = it }, close = {
            guidePage = null
        }, calendar = {
            CalendarAutoRuleSettings(state.calendarAutoRule, setCalendarAutoRule)
        }, categories = {
            CategoryEditor(state, createCategory, updateCategory, archiveCategory, showSetupExamples = true)
        })
    } else if (adding || editor != null) {
        ItemEditorScreen(editor, state.categories, onSave = { save(it); adding = false; editingId = null },
            cancel = { adding = false; editingId = null }, channel = channel)
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(title = {
                    val title = when {
                        showingHistory -> "履歴"
                        tab == 0 -> stringResource(R.string.app_name)
                        else -> tabNames[tab]
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                },
                    navigationIcon = {
                        if (showingHistory) IconButton(onClick = { showHistory = false }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "設定に戻る")
                        }
                    },
                    actions = {
                        IconButton(onClick = refresh, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "予定と表示を更新")
                        }
                    })
            },
            bottomBar = {
                NavigationBar {
                    tabNames.forEachIndexed { index, title ->
                        NavigationBarItem(selected = tab == index,
                            onClick = { selectTab(index) },
                            icon = { Icon(tabIcons[index], contentDescription = null) },
                            label = { Text(title) }, alwaysShowLabel = true)
                    }
                }
            },
            floatingActionButton = {
                if (state.ready && showsAddButton(tab)) {
                    ExtendedFloatingActionButton(onClick = { if (state.categories.isEmpty()) selectTab(2) else adding = true },
                        icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        text = { Text(if (state.categories.isEmpty()) "カテゴリーを追加" else "リマインダーを追加") })
                }
            }
        ) { insets ->
            val content = Modifier.padding(insets).consumeWindowInsets(insets).fillMaxSize()
            if (!state.ready) {
                Box(content, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                HorizontalPager(state = pagerState, modifier = content, userScrollEnabled = !showingHistory) { page ->
                    val destination = if (page == 3 && showHistory) HISTORY_DESTINATION else page
                    if (destination == 1) {
                        ScheduleSection(
                            state = state,
                            scheduleSection = scheduleSection,
                            onSelectSection = { scheduleSection = it },
                            scheduleCategoryId = scheduleCategoryId,
                            onSelectCategoryId = { scheduleCategoryId = it },
                            showsAddButton = showsAddButton(page),
                            onEditItem = { editingId = it },
                            onOpenChannel = channel,
                            onDeleteItem = { deletingItemId = it },
                            setDay = setDay,
                            addPause = addPause,
                            addPauseForAll = addPauseForAll,
                            removePause = removePause
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp,
                            bottom = if (showsAddButton(page)) 112.dp else 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            state.error?.let { error -> item { NoticeCard(error, true) } }
                            when (destination) {
                                0 -> todaySection(
                                    state = state,
                                    onComplete = { finish(it, Status.COMPLETED) },
                                    onSkip = { skip = it },
                                    onOpenSettings = { selectTab(3) },
                                    onOpenDayCalendar = {
                                        scheduleSection = 1
                                        selectTab(1)
                                    }
                                )
                                2 -> item { CategoryEditor(state, createCategory, updateCategory, archiveCategory) }
                                HISTORY_DESTINATION -> historySection(
                                    state = state,
                                    onDeleteAll = { deleteAll = true },
                                    onDeleteItem = { deleteKey = it }
                                )
                                else -> item {
                                    SettingsScreen(state, permission, exact, appNotifications, backupActions,
                                        setCalendarAutoRule, openHistory = { showHistory = true },
                                        openGuide = { guidePage = SetupGuidePage.HOME }, resetSetup = resetSetup)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.ready && skipKey != null) {
        val current = state.active.find { it.key == skipKey }
        AlertDialog(onDismissRequest = { skip = null; cancelSkip() },
            icon = { Icon(Icons.Outlined.SkipNext, contentDescription = null) },
            title = { Text("この予定をスキップしますか？") },
            text = { Text((current?.title ?: "この予定") + "をスキップとして記録し、今回の催促を止めます。") },
            confirmButton = {
                TextButton(onClick = { finish(skipKey, Status.SKIPPED); skip = null },
                    enabled = current?.status == Status.ACTIVE, modifier = Modifier.heightIn(min = 48.dp)) { Text("スキップする") }
            },
            dismissButton = { TextButton(onClick = { skip = null; cancelSkip() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("戻る") } })
    }
    state.items.find { it.id == deletingItemId }?.let { item ->
        AlertDialog(onDismissRequest = { deletingItemId = null },
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            title = { Text("リマインダーを削除しますか？") },
            text = { Text("「" + item.title + "」を削除します。今後の通知と現在の催促を停止します。過去の履歴は残り、完了待ちは「未確認」として記録されます。この操作は取り消せません。") },
            confirmButton = {
                TextButton(onClick = { deleteItem(item.id); deletingItemId = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("削除する") }
            },
            dismissButton = { TextButton(onClick = { deletingItemId = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("キャンセル") } })
    }
    if (deleteAll || deleteKey != null) {
        val all = deleteAll
        AlertDialog(onDismissRequest = { deleteAll = false; deleteKey = null },
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            title = { Text(if (all) "履歴をすべて削除しますか？" else "この履歴を削除しますか？") },
            text = { Text((if (all) "確定済みの履歴 " + state.historyCount + "件を削除します。" else "選択した履歴を削除します。") +
                "この操作は取り消せません。予定・設定・完了待ちの催促・未来の通知予約は残ります。") },
            confirmButton = { TextButton(onClick = {
                if (all) deleteAllHistory() else deleteKey?.let(deleteHistory)
                deleteAll = false; deleteKey = null
            }, modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("削除する") } },
            dismissButton = { TextButton(onClick = { deleteAll = false; deleteKey = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("戻る") } })
    }
}

@Composable
internal fun NoticeCard(text: String, error: Boolean = false, action: (() -> Unit)? = null, actionLabel: String = "") {
    Card(colors = CardDefaults.cardColors(containerColor =
        if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null) TextButton(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
internal fun EmptyState(icon: ImageVector, title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
