package com.example.myreminder.runtime

import android.app.*
import android.content.*
import android.os.Build
import android.os.SystemClock
import com.example.myreminder.data.*
import com.example.myreminder.domain.*
import java.time.*
import java.util.concurrent.Executors

object AppRuntime {
    val executor = Executors.newSingleThreadExecutor()
    val lock = Any()
    @Volatile private var database: ReminderStore? = null
    fun store(context: Context): ReminderStore = synchronized(lock) {
        database ?: ReminderStore(context.applicationContext).also { database = it }
    }
}

class ReminderEngine(private val context: Context) {
    private val db = AppRuntime.store(context)
    private val notifier = ReminderNotifier(context)
    fun save(item: ReminderItem) = synchronized(AppRuntime.lock) {
        val cancelKeys = mutableListOf<String>()
        db.transaction {
            closeActive(item.id, "予定を変更", System.currentTimeMillis(), cancelKeys)
            db.saveItem(item)
            db.deletePlan(item.id)
        }
        cancelKeys.distinct().forEach(notifier::cancel)
        notifier.ensureChannel(item)
        tick()
        db.plans().firstOrNull { it.itemId == item.id }
    }
    fun deleteItem(itemId: String) = synchronized(AppRuntime.lock) {
        db.deleteItem(itemId, System.currentTimeMillis())
        try {
            notifier.removeItem(itemId)
        } finally {
            // Replace the shared alarm for remaining items, or cancel it when none remain.
            tick()
        }
    }
    fun setDay(date: LocalDate, kind: DayKind?) = synchronized(AppRuntime.lock) {
        db.transaction { db.setOverride(date, kind); db.clearPlans() }
        tick()
    }
    fun setCalendarAutoRule(rule: CalendarAutoRule) = synchronized(AppRuntime.lock) {
        if (db.calendarAutoRule() != rule) {
            db.transaction { db.saveCalendarAutoRule(rule); db.clearPlans() }
            tick()
        }
    }
    fun createCategory(label: String, complete: Boolean) = synchronized(AppRuntime.lock) {
        db.createCategory(label, complete)
    }
    fun updateCategory(id: String, label: String, complete: Boolean) = synchronized(AppRuntime.lock) {
        val cancelKeys = mutableListOf<String>()
        val affectedItems = db.transaction {
            val previous = db.updateCategory(id, label, complete)
            val categoryItems = db.items().filter { it.category.name == id }
            if (previous.repeats && !complete) {
                val now = System.currentTimeMillis()
                categoryItems.forEach {
                    closeActive(it.id, "カテゴリーを通知のみに変更", now, cancelKeys)
                }
            }
            categoryItems
        }
        cancelKeys.distinct().forEach(notifier::cancel)
        affectedItems.forEach(notifier::ensureChannel)
        tick()
    }

    private fun backupSnapshot() = ReminderBackup(db.calendarAutoRule(), db.overrides(), db.categories(), db.items(),
        db.pauses().map { it.pause })

    fun exportBackup(): String = synchronized(AppRuntime.lock) { backupSnapshot().encode() }

    private fun backupPlan(input: ReminderBackup, replaceRule: Boolean): BackupRestorePlan {
        val current = backupSnapshot()
        val used = current.items.map { it.category.name }.toSet() + current.pauses.orEmpty().map { it.category.name }
        return BackupRestorePlan.prepare(input, current, db.archivedCategoryIds(), replaceRule,
            Category.entries.map { it.name }.toSet() - used, db.resetRestorableIds())
    }

    fun previewBackup(text: String, replaceRule: Boolean): BackupRestorePlan =
        synchronized(AppRuntime.lock) { backupPlan(ReminderBackup.decode(text), replaceRule) }

    fun restoreBackup(text: String, replaceRule: Boolean, confirmed: BackupRestorePlan) = synchronized(AppRuntime.lock) {
        val input = ReminderBackup.decode(text)
        db.transaction {
            val plan = backupPlan(input, replaceRule)
            check(plan == confirmed) { "Backup plan changed" }
            plan.addCategories.forEach(db::addBackupCategory)
            plan.reactivateCategories.forEach(db::restoreResetCategory)
            plan.updatePresets.forEach { db.updateCategory(it.name, it.label, it.repeats) }
            plan.items.forEach(db::saveItem)
            plan.pauses.forEach { check(db.addPause(it)) }
            plan.days.forEach { (date, kind) -> db.setOverride(date, kind) }
            plan.rule?.let(db::saveCalendarAutoRule)
            if (plan.days.isNotEmpty() || plan.rule != null || plan.pauses.isNotEmpty()) db.clearPlans()
        }
        // Persistence already succeeded; a notification error must not be reported as a failed restore.
        runCatching {
            confirmed.items.forEach(notifier::ensureChannel)
            tick()
        }.isSuccess
    }

    fun applySetupReset(confirmed: ResetPreview): Boolean = synchronized(AppRuntime.lock) {
        db.resetUserSetup(confirmed, System.currentTimeMillis())
        runCatching { tick() }.isSuccess
    }

    fun archiveCategory(id: String) = synchronized(AppRuntime.lock) {
        db.archiveCategory(id)
    }
    fun addPause(pause: Pause): Boolean = synchronized(AppRuntime.lock) {
        val added = db.transaction {
            db.addPause(pause).also { if (it) db.clearPlans() }
        }
        if (added) tick()
        added
    }
    fun addPauseForAll(start: LocalDate, end: LocalDate): Int = synchronized(AppRuntime.lock) {
        val added = db.transaction {
            db.addPauseForAll(start, end).also { if (it > 0) db.clearPlans() }
        }
        if (added > 0) tick()
        added
    }
    fun removePause(id: Long) = synchronized(AppRuntime.lock) {
        db.transaction { db.removePause(id); db.clearPlans() }
        tick()
    }
    fun finish(key: String, status: Status) = synchronized(AppRuntime.lock) {
        tick() // Reconcile a delayed next occurrence before accepting an old action.
        require(status == Status.COMPLETED || status == Status.SKIPPED)
        db.transaction {
            val current = db.getOccurrence(key)
            if (current != null && current.status == Status.ACTIVE) {
                db.saveOccurrence(Planner.finish(current, status, System.currentTimeMillis()))
            }
        }
        notifier.cancel(key)
        tick()
    }
    fun timeChanged() = synchronized(AppRuntime.lock) {
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val previous = ClockBaseline.decode(db.state("clock_baseline"))
        if (ClockChangePolicy.isLargeJump(previous, now, elapsed)) {
            clockChanged()
        } else {
            tick()
        }
    }
    fun clockChanged() = synchronized(AppRuntime.lock) {
        val cancelKeys = mutableListOf<String>()
        db.transaction {
            val now = System.currentTimeMillis()
            db.occurrences(true).forEach {
                db.saveOccurrence(Planner.finish(it, Status.UNCONFIRMED, now).copy(reason = "端末の時刻・タイムゾーン変更"))
                cancelKeys.add(it.key)
            }
            db.clearPlans()
        }
        cancelKeys.distinct().forEach(notifier::cancel)
        tick()
    }
    private fun closeActive(itemId: String, reason: String, now: Long, cancelKeys: MutableList<String>) {
        db.occurrences(true).filter { it.itemId == itemId }.forEach {
            db.saveOccurrence(Planner.finish(it, Status.UNCONFIRMED, now).copy(reason = reason))
            cancelKeys.add(it.key)
        }
    }
    fun tick(repostActive: Boolean = false) = synchronized(AppRuntime.lock) {
        if (db.state("reset_notifications_pending") == "1") {
            notifier.cancelAllReminders()
            db.saveState("reset_notifications_pending", "0")
        }
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val instant = Instant.ofEpochMilli(now)
        val zone = ZoneId.systemDefault()
        val items = db.items()
        val pauses = db.pauses().map { it.pause }
        val calendar = DayCalendar(JapanHolidays, db.overrides(), autoRule = db.calendarAutoRule())
        val send = mutableListOf<Pair<ReminderItem, Occurrence>>()
        val cancelKeys = mutableListOf<String>()
        db.transaction {
            val previousZone = db.state("zone")
            if (previousZone != null && previousZone != zone.id) {
                db.occurrences(true).forEach {
                    db.saveOccurrence(Planner.finish(it, Status.UNCONFIRMED, now).copy(reason = "タイムゾーン変更から復元"))
                    cancelKeys.add(it.key)
                }
                db.clearPlans()
            }
            db.saveState("zone", zone.id)
            db.saveState("clock_baseline", ClockBaseline.capture(now, elapsed).encode())
            for (old in db.occurrences(true)) {
                val item = items.find { it.id == old.itemId }
                val parsed = OccurrenceRules.parseKeyDateTime(old.key)
                if (parsed == null) {
                    db.saveOccurrence(Planner.finish(old, Status.UNCONFIRMED, now).copy(reason = "予定データの形式が不正です"))
                    cancelKeys.add(old.key)
                } else if (!OccurrenceRules.isActiveAllowed(old, item, calendar, pauses)) {
                    db.saveOccurrence(Planner.finish(old, Status.UNCONFIRMED, now).copy(reason = "通知停止または日程変更"))
                    cancelKeys.add(old.key)
                }
            }
            for (item in items) {
                if (!item.enabled) { db.deletePlan(item.id); continue }
                var saved = db.plans().find { it.itemId == item.id }
                if (saved == null) {
                    Planner.next(item, instant, zone, calendar, pauses)?.let { db.savePlan(item.id, it) }
                    saved = db.plans().find { it.itemId == item.id }
                }
                var count = 0
                while (saved != null && saved.due <= now && count++ < 256) {
                    val due = saved
                    val next = Planner.next(item, Instant.ofEpochMilli(due.due), zone, calendar, pauses)
                    if (!db.hasOccurred(due.key)) {
                        closeActive(item.id, "次の予定時刻に到達", now, cancelKeys)
                        val scheduledDate = OccurrenceRules.scheduledDate(due.key, due.due, zone)
                        val evaluation = OccurrenceRules.evaluateDue(
                            item = item,
                            scheduledDate = scheduledDate,
                            dueMillis = due.due,
                            nowMillis = now,
                            nextDueMillis = next?.instant?.toEpochMilli(),
                            pauses = pauses,
                            available = notifier.available(item)
                        )
                        val status = evaluation.status
                        val value = Occurrence(due.key, item.id, item.title, item.category, due.due, status,
                            if (status == Status.ACTIVE) now else 0, finishedAt = if (status == Status.ACTIVE) 0 else now,
                            reason = evaluation.reason)
                        db.saveOccurrence(value)
                        if (status == Status.NOTIFIED) send.add(item to value)
                    }
                    if (next == null) db.deletePlan(item.id) else db.savePlan(item.id, next)
                    saved = db.plans().find { it.itemId == item.id }
                }
                // Bound recovery work after a very long power-off period, rather than an unbounded receiver.
                if (saved != null && saved.due <= now) {
                    closeActive(item.id, "長期停止から復元（古い予定を省略）", now, cancelKeys)
                    val next = Planner.next(item, instant, zone, calendar, pauses)
                    if (next == null) db.deletePlan(item.id) else db.savePlan(item.id, next)
                }
            }
            for (active in db.occurrences(true)) {
                val item = items.find { it.id == active.itemId } ?: continue
                val nextDue = db.plans().find { it.itemId == item.id }?.due
                val decision = DeliveryRules.tick(active, now, nextDue, item.repeatMinutes, notifier.available(item), repost = repostActive)
                if (decision.occurrence != active) db.saveOccurrence(decision.occurrence)
                if (decision.notify) send.add(item to decision.occurrence)
                if (decision.occurrence.status != Status.ACTIVE) cancelKeys.add(active.key)
            }
        }
        cancelKeys.distinct().forEach(notifier::cancel)
        // A superseded catch-up occurrence must not notify alongside its replacement.
        send.filter { (_, value) ->
            val stored = db.getOccurrence(value.key)
            stored?.status == Status.ACTIVE || stored?.status == Status.NOTIFIED
        }.forEach { (item, value) -> notifier.show(item, value) }
        arm(now, zone, items.isNotEmpty())
    }
    private fun arm(now: Long, zone: ZoneId, hasItems: Boolean) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(context, 0, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!hasItems) { manager.cancel(intent); return }
        val midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val time = (db.plans().map { it.due } + db.occurrences(true).map { it.retryAt }.filter { it > now } + midnight)
            .filter { it > now }.minOrNull() ?: midnight
        try {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        AppRuntime.executor.execute {
            try {
                val engine = ReminderEngine(context.applicationContext)
                when (intent.action) {
                    Intent.ACTION_TIME_CHANGED -> engine.timeChanged()
                    Intent.ACTION_TIMEZONE_CHANGED -> engine.clockChanged()
                    Intent.ACTION_BOOT_COMPLETED -> engine.tick(repostActive = true)
                    ACTION_COMPLETE -> intent.getStringExtra("key")?.let { engine.finish(it, Status.COMPLETED) }
                    else -> engine.tick()
                }
            } catch (e: Exception) {
                android.util.Log.e("MyReminder", "Alarm restore failed; reopen the app to retry", e)
            } finally { pending.finish() }
        }
    }
    companion object { const val ACTION_COMPLETE = "com.example.myreminder.COMPLETE" }
}
