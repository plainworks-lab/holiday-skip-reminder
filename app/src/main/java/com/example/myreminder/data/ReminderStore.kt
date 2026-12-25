package com.example.myreminder.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.myreminder.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.*

data class SavedPlan(val itemId: String, val key: String, val due: Long)
data class SavedPause(val id: Long, val pause: Pause)

class ReminderStore(context: Context) : SQLiteOpenHelper(context, "reminders.db", null, 6) {
    companion object {
        internal const val CREATE_CATEGORIES = CategoryStorage.CREATE
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE items (id TEXT PRIMARY KEY, config TEXT NOT NULL)")
        db.execSQL("CREATE TABLE engine_state (name TEXT PRIMARY KEY, value TEXT NOT NULL)")
        db.execSQL("CREATE TABLE plans (itemId TEXT PRIMARY KEY, occurrenceKey TEXT NOT NULL, due INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE occurrences (occurrenceKey TEXT PRIMARY KEY, itemId TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, due INTEGER NOT NULL, status TEXT NOT NULL, retryAt INTEGER NOT NULL, lastNotified INTEGER NOT NULL, finishedAt INTEGER NOT NULL, reason TEXT NOT NULL)")
        db.execSQL("CREATE INDEX occurrence_status ON occurrences(status, due)")
        db.execSQL("CREATE TABLE day_overrides (day TEXT PRIMARY KEY, kind TEXT NOT NULL)")
        db.execSQL(PauseSql.CREATE)
        db.execSQL(HistorySql.CREATE_RECEIPTS)
        db.execSQL(CREATE_CATEGORIES)
        db.execSQL(ResetSql.CREATE_RESTORABLE)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..5 && newVersion == 6) { "Explicit database migration required" }
        if (oldVersion <= 4) {
            if (oldVersion == 1) {
                db.execSQL(HistorySql.CREATE_RECEIPTS)
                db.execSQL(HistorySql.SEED_RECEIPTS)
            }
            CategoryStorage.schemaChangesBeforePresets(oldVersion).forEach { db.execSQL(it) }
            seedDefaultCategories(db, keepLegacyNames = true)
        }
        db.execSQL(ResetSql.CREATE_RESTORABLE)
    }
    private fun seedDefaultCategories(db: SQLiteDatabase, keepLegacyNames: Boolean = false) {
        Category.entries.forEach { category ->
            val label = if (keepLegacyNames && category.name == Category.COMMUTE.name) "通勤日のルーティン" else category.label
            db.execSQL(CategoryStorage.INSERT_PRESET, arrayOf<Any>(category.name, label, if (category.repeats) 1 else 0))
        }
    }
    fun <T> transaction(block: () -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try { val value = block(); db.setTransactionSuccessful(); return value } finally { db.endTransaction() }
    }
    private fun <T> query(sql: String, args: Array<String> = emptyArray(), map: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { cursor ->
            buildList { while (cursor.moveToNext()) add(map(cursor)) }
        }
    private fun values(vararg pairs: Pair<String, Any>): ContentValues = ContentValues().apply {
        for ((key, value) in pairs) when (value) {
            is String -> put(key, value)
            is Long -> put(key, value)
            is Int -> put(key, value)
        }
    }
    fun state(name: String): String? = query("SELECT value FROM engine_state WHERE name=?", arrayOf(name)) { it.getString(0) }.firstOrNull()
    fun saveState(name: String, value: String) {
        writableDatabase.insertWithOnConflict("engine_state", null, values("name" to name, "value" to value), SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun calendarAutoRule(): CalendarAutoRule = CalendarAutoRule.decode(state("calendar_auto_rule"))
    internal fun saveCalendarAutoRule(rule: CalendarAutoRule) {
        val db = writableDatabase
        check(db.insertWithOnConflict("engine_state", null, values("name" to "calendar_auto_rule", "value" to rule.encode()),
            SQLiteDatabase.CONFLICT_REPLACE) != -1L) { "休日の設定を保存できませんでした。" }
    }
    fun categories(): List<Category> = storedCategories(includeArchived = false)
    internal fun archivedCategoryIds(): Set<String> =
        query("SELECT id FROM categories WHERE archived=1") { it.getString(0) }.toSet()

    internal fun resetRestorableIds(): Set<String> =
        query("SELECT id FROM reset_restorable_categories") { it.getString(0) }.toSet()

    internal fun restoreResetCategory(category: Category) {
        val db = writableDatabase
        check(db.update("categories", values("archived" to 0, "label" to category.label,
            "complete" to if (category.repeats) 1 else 0),
            "id=? AND archived=1 AND id IN (SELECT id FROM reset_restorable_categories)", arrayOf(category.name)) == 1)
        check(db.delete("reset_restorable_categories", "id=?", arrayOf(category.name)) == 1)
    }

    internal fun resetPreview() = ResetPreview(overrides().size, categories().size, items().size, pauses().size,
        calendarAutoRule() != CalendarAutoRule.DEFAULT)

    // Caller holds the runtime lock. Never modify final history or duplicate-notification receipts.
    internal fun resetUserSetup(confirmed: ResetPreview, now: Long) = transaction {
        check(confirmed == resetPreview())
        val db = writableDatabase
        db.execSQL(ResetSql.CLOSE_ACTIVE, arrayOf(now))
        db.execSQL(ResetSql.MARK_RESTORABLE)
        db.execSQL(ResetSql.ARCHIVE_ALL)
        ResetSql.DELETES.forEach { db.execSQL(it) }
        saveCalendarAutoRule(CalendarAutoRule.DEFAULT)
        // Retried by the engine after a process restart, even if it dies right after this commit.
        saveState("reset_notifications_pending", "1")
    }

    internal fun addBackupCategory(category: Category) {
        writableDatabase.insertOrThrow("categories", null, values(
            "id" to category.name, "label" to category.label, "complete" to if (category.repeats) 1 else 0))
    }
    private fun storedCategories(includeArchived: Boolean): List<Category> =
        query("SELECT id,label,complete FROM categories" + (if (includeArchived) "" else " WHERE archived=0") +
            " ORDER BY CASE id WHEN 'MEDICINE' THEN 0 WHEN 'PRESSURE' THEN 1 WHEN 'COMMUTE' THEN 2 ELSE 3 END, rowid") {
            Category(it.getString(0), it.getString(1), it.getInt(2) != 0)
        }
    fun createCategory(label: String, complete: Boolean) = transaction {
        val category = Category.custom(label, complete)
        require(categories().none { it.label.equals(category.label, ignoreCase = true) }) { "同じ名前のカテゴリーがあります。" }
        writableDatabase.insertOrThrow("categories", null, values(
            "id" to category.name, "label" to category.label, "complete" to if (category.repeats) 1 else 0))
        Unit
    }
    private fun activeCategory(id: String) = storedCategories(includeArchived = false).firstOrNull { it.name == id }
        ?: throw IllegalArgumentException("編集できるカテゴリーが見つかりません。")

    fun updateCategory(id: String, label: String, complete: Boolean): Category {
        val previous = activeCategory(id)
        val name = Category.custom(label, complete).label
        require(categories().none { it.name != id && it.label.equals(name, ignoreCase = true) }) { "同じ名前のカテゴリーがあります。" }
        check(writableDatabase.update("categories", values("label" to name, "complete" to if (complete) 1 else 0),
            "id=? AND archived=0", arrayOf(id)) == 1)
        return previous
    }

    fun archiveCategory(id: String) = transaction {
        activeCategory(id)
        require(CategoryStorage.canArchive(
            items().any { it.category.name == id },
            pauses().any { it.pause.category.name == id }
        )) { "予定や通知の休止で使われています。先に変更してください。" }
        val changed = writableDatabase.compileStatement(CategoryStorage.ARCHIVE).use {
            it.bindString(1, id)
            it.executeUpdateDelete()
        }
        check(changed == 1)
    }

    // Keep archived labels resolvable for historical occurrence rows.
    private fun categoryIndex() = storedCategories(includeArchived = true).associateBy { it.name }
    private fun categoryFor(id: String, all: Map<String, Category>) =
        all[id] ?: Category(id, "不明なカテゴリー", false)
    fun items(): List<ReminderItem> {
        val all = categoryIndex()
        return query("SELECT config FROM items ORDER BY rowid") { decodeItem(it.getString(0), all) }
    }
    fun saveItem(item: ReminderItem) {
        activeCategory(item.category.name)
        check(writableDatabase.insertWithOnConflict("items", null,
            values("id" to item.id, "config" to encodeItem(item)), SQLiteDatabase.CONFLICT_REPLACE) != -1L)
    }
    fun deleteItem(itemId: String, now: Long) = transaction {
        writableDatabase.execSQL(ItemDeletionSql.CLOSE_ACTIVE, arrayOf<Any>(now, itemId))
        writableDatabase.execSQL(ItemDeletionSql.DELETE_PLAN, arrayOf(itemId))
        writableDatabase.execSQL(ItemDeletionSql.DELETE_ITEM, arrayOf(itemId))
    }
    fun overrides(): Map<LocalDate, DayKind> = query("SELECT day,kind FROM day_overrides ORDER BY day") {
        LocalDate.parse(it.getString(0)) to DayKind.valueOf(it.getString(1))
    }.toMap()
    fun setOverride(date: LocalDate, kind: DayKind?) {
        if (kind == null) writableDatabase.delete("day_overrides", "day=?", arrayOf(date.toString()))
        else check(writableDatabase.insertWithOnConflict("day_overrides", null,
            values("day" to date.toString(), "kind" to kind.name), SQLiteDatabase.CONFLICT_REPLACE) != -1L)
    }
    fun pauses(): List<SavedPause> {
        val all = categoryIndex()
        return query("SELECT id,category,start,end FROM pauses ORDER BY start") {
            SavedPause(it.getLong(0), Pause(categoryFor(it.getString(1), all), LocalDate.parse(it.getString(2)), LocalDate.parse(it.getString(3))))
        }
    }
    fun addPause(pause: Pause): Boolean {
        activeCategory(pause.category.name)
        return writableDatabase.compileStatement(PauseSql.INSERT_ONE).use {
            it.bindString(1, pause.category.name)
            it.bindString(2, pause.start.toString())
            it.bindString(3, pause.end.toString())
            it.executeUpdateDelete()
        } > 0
    }
    internal fun addPauseForAll(start: LocalDate, end: LocalDate): Int {
        require(!end.isBefore(start)) { "終了日は開始日以降にしてください。" }
        return writableDatabase.compileStatement(PauseSql.INSERT_FOR_ALL_ACTIVE).use {
            it.bindString(1, start.toString())
            it.bindString(2, end.toString())
            it.executeUpdateDelete()
        }
    }
    fun removePause(id: Long) { writableDatabase.delete("pauses", "id=?", arrayOf(id.toString())) }
    fun plans(): List<SavedPlan> = query("SELECT itemId,occurrenceKey,due FROM plans") {
        SavedPlan(it.getString(0), it.getString(1), it.getLong(2))
    }
    fun savePlan(itemId: String, plan: Planned) {
        writableDatabase.insertWithOnConflict("plans", null, values("itemId" to itemId, "occurrenceKey" to plan.key, "due" to plan.instant.toEpochMilli()), SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun deletePlan(itemId: String) { writableDatabase.delete("plans", "itemId=?", arrayOf(itemId)) }
    fun clearPlans() { writableDatabase.delete("plans", null, null) }
    fun occurrences(activeOnly: Boolean = false): List<Occurrence> =
        readOccurrences("SELECT * FROM occurrences " + if (activeOnly) "WHERE status='ACTIVE' ORDER BY due DESC" else "ORDER BY due DESC LIMIT 500")
    fun history(): List<Occurrence> = readOccurrences("SELECT * FROM occurrences WHERE status IN " + HistorySql.FINAL_STATES + " ORDER BY due DESC LIMIT 500")
    fun historyCount(): Int = query("SELECT COUNT(*) FROM occurrences WHERE status IN " + HistorySql.FINAL_STATES) { it.getInt(0) }.first()
    fun occurrencesOn(date: LocalDate, zone: ZoneId): List<Occurrence> {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return readOccurrences("SELECT * FROM occurrences WHERE due>=? AND due<?", arrayOf(start.toString(), end.toString()))
    }
    fun processedOn(date: LocalDate): Set<String> = query("SELECT occurrenceKey FROM occurrence_receipts WHERE occurrenceKey LIKE ?",
        arrayOf("%@" + date + "T%")) { it.getString(0) }.toSet()
    fun hasOccurred(key: String): Boolean = query(HistorySql.SEEN, arrayOf(key)) { true }.isNotEmpty()
    fun deleteHistoryEntry(key: String) = transaction { writableDatabase.execSQL(HistorySql.DELETE_ONE, arrayOf(key)) }
    fun deleteAllHistory() = transaction { writableDatabase.execSQL(HistorySql.DELETE_ALL) }
    fun getOccurrence(key: String): Occurrence? = readOccurrences("SELECT * FROM occurrences WHERE occurrenceKey=?", arrayOf(key)).firstOrNull()
    fun saveOccurrence(value: Occurrence) {
        writableDatabase.execSQL(HistorySql.RECORD_RECEIPT, arrayOf(value.key))
        writableDatabase.insertWithOnConflict("occurrences", null, values(
            "occurrenceKey" to value.key, "itemId" to value.itemId, "title" to value.title,
            "category" to value.category.name, "due" to value.due, "status" to value.status.name,
            "retryAt" to value.retryAt, "lastNotified" to value.lastNotified,
            "finishedAt" to value.finishedAt, "reason" to value.reason
        ), SQLiteDatabase.CONFLICT_REPLACE)
    }
    private fun readOccurrences(sql: String, args: Array<String> = emptyArray()): List<Occurrence> {
        val all = categoryIndex()
        return query(sql, args) { occurrence(it, all) }
    }
    private fun occurrence(c: Cursor, all: Map<String, Category>) = Occurrence(
        c.getString(c.getColumnIndexOrThrow("occurrenceKey")),
        c.getString(c.getColumnIndexOrThrow("itemId")),
        c.getString(c.getColumnIndexOrThrow("title")),
        categoryFor(c.getString(c.getColumnIndexOrThrow("category")), all),
        c.getLong(c.getColumnIndexOrThrow("due")),
        Status.valueOf(c.getString(c.getColumnIndexOrThrow("status"))),
        c.getLong(c.getColumnIndexOrThrow("retryAt")),
        c.getLong(c.getColumnIndexOrThrow("lastNotified")),
        c.getLong(c.getColumnIndexOrThrow("finishedAt")),
        c.getString(c.getColumnIndexOrThrow("reason"))
    )
    private fun encodeItem(item: ReminderItem): String = JSONObject().apply {
        put("id", item.id); put("title", item.title); put("category", item.category.name)
        val week = JSONObject()
        item.weekly.forEach { (day, times) -> week.put(day.value.toString(), JSONArray(times.map { it.toString() })) }
        put("weekly", week); put("holiday", JSONArray(item.holidayTimes.map { it.toString() }))
        item.commonTimes?.let { put("common", JSONArray(it.map(LocalTime::toString))) }
        put("repeat", item.repeatMinutes); put("enabled", item.enabled); put("sound", item.sound); put("vibrate", item.vibrate)
    }.toString()
    private fun decodeItem(text: String, all: Map<String, Category>): ReminderItem {
        val j = JSONObject(text)
        val week = j.getJSONObject("weekly")
        fun times(array: JSONArray) = (0 until array.length()).map { LocalTime.parse(array.getString(it)) }
        return ReminderItem(
            j.getString("id"), j.getString("title"), categoryFor(j.getString("category"), all),
            DayOfWeek.entries.associateWith { times(week.optJSONArray(it.value.toString()) ?: JSONArray()) },
            times(j.getJSONArray("holiday")), j.getInt("repeat"), j.getBoolean("enabled"), j.getBoolean("sound"), j.getBoolean("vibrate"),
            j.optJSONArray("common")?.let(::times)
        )
    }
}
