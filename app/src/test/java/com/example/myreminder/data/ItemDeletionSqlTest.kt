package com.example.myreminder.data

import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** Exercises the production deletion statements against SQLite with two independent items. */
class ItemDeletionSqlTest {
    private lateinit var db: Connection
    @Before fun setup() {
        Class.forName("org.sqlite.JDBC")
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        sql("CREATE TABLE items (id TEXT PRIMARY KEY, config TEXT NOT NULL)")
        sql("CREATE TABLE plans (itemId TEXT PRIMARY KEY, occurrenceKey TEXT NOT NULL, due INTEGER NOT NULL)")
        sql("CREATE TABLE occurrences (occurrenceKey TEXT PRIMARY KEY, itemId TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, due INTEGER NOT NULL, status TEXT NOT NULL, retryAt INTEGER NOT NULL, lastNotified INTEGER NOT NULL, finishedAt INTEGER NOT NULL, reason TEXT NOT NULL)")
        sql(HistorySql.CREATE_RECEIPTS)
        sql("CREATE TABLE day_overrides (day TEXT PRIMARY KEY, kind TEXT NOT NULL)")
        sql("CREATE TABLE pauses (id INTEGER PRIMARY KEY, category TEXT, start TEXT, end TEXT)")
        sql("INSERT INTO day_overrides VALUES ('2026-11-24','PAID_LEAVE')")
        sql("INSERT INTO pauses VALUES (1,'MEDICINE','2026-11-25','2026-11-26')")
        for (id in listOf("target", "other")) {
            sql("INSERT INTO items VALUES ('$id','same-title-different-id')")
            sql("INSERT INTO plans VALUES ('$id','$id@tomorrow',999999)")
            for (status in listOf("ACTIVE", "COMPLETED", "SKIPPED", "UNCONFIRMED", "NOTIFIED")) {
                sql("INSERT INTO occurrences VALUES ('$id@$status','$id','same-title','MEDICINE',1000,'$status',9000,1000,0,'original')")
            }
        }
        sql(HistorySql.SEED_RECEIPTS)
    }
    @After fun close() = db.close()
    private fun sql(query: String) = db.createStatement().use { it.execute(query) }
    private fun rows(query: String): List<List<String>> = db.createStatement().use { statement ->
        statement.executeQuery(query).use { result ->
            buildList { while (result.next()) add((1..result.metaData.columnCount).map { result.getString(it) }) }
        }
    }
    private fun executeDeletion(id: String) {
        db.prepareStatement(ItemDeletionSql.CLOSE_ACTIVE).use {
            it.setLong(1, 12345); it.setString(2, id); it.executeUpdate()
        }
        for (query in listOf(ItemDeletionSql.DELETE_PLAN, ItemDeletionSql.DELETE_ITEM)) {
            db.prepareStatement(query).use { it.setString(1, id); it.executeUpdate() }
        }
    }
    private fun delete(id: String = "target") {
        db.autoCommit = false
        try { executeDeletion(id); db.commit() } finally { db.autoCommit = true }
    }
    private fun snapshot() = listOf("items", "plans", "occurrences", "occurrence_receipts", "day_overrides", "pauses")
        .map { rows("SELECT * FROM $it ORDER BY 1") }

    @Test fun deletionStopsTargetAndPreservesOtherItemWithSameTitle() {
        val other = rows("SELECT * FROM occurrences WHERE itemId='other' ORDER BY 1")
        delete()
        assertEquals(listOf(listOf("other")), rows("SELECT id FROM items"))
        assertEquals(listOf(listOf("other", "other@tomorrow", "999999")), rows("SELECT * FROM plans"))
        assertEquals(other, rows("SELECT * FROM occurrences WHERE itemId='other' ORDER BY 1"))
        assertEquals(listOf(listOf("UNCONFIRMED", "0", "12345", "通知項目を削除")),
            rows("SELECT status,retryAt,finishedAt,reason FROM occurrences WHERE occurrenceKey='target@ACTIVE'"))
    }
    @Test fun existingHistoryReceiptsCalendarAndPausesRemainUnchanged() {
        val history = rows("SELECT * FROM occurrences WHERE status!='ACTIVE' ORDER BY 1")
        val receipts = rows("SELECT * FROM occurrence_receipts ORDER BY 1")
        val calendar = rows("SELECT * FROM day_overrides")
        val pauses = rows("SELECT * FROM pauses")
        delete()
        assertEquals(history, rows("SELECT * FROM occurrences WHERE occurrenceKey NOT LIKE '%@ACTIVE' ORDER BY 1"))
        assertEquals(receipts, rows("SELECT * FROM occurrence_receipts ORDER BY 1"))
        assertEquals(calendar, rows("SELECT * FROM day_overrides"))
        assertEquals(pauses, rows("SELECT * FROM pauses"))
    }
    @Test fun deletingDisabledItemWithoutActiveOccurrencesAlsoRemovesFuturePlan() {
        sql("DELETE FROM occurrences WHERE itemId='target' AND status='ACTIVE'")
        delete()
        assertTrue(rows("SELECT * FROM items WHERE id='target'").isEmpty())
        assertTrue(rows("SELECT * FROM plans WHERE itemId='target'").isEmpty())
        assertEquals(4, rows("SELECT * FROM occurrences WHERE itemId='target'").size)
    }
    @Test fun repeatedAndUnknownDeletionDoNotChangeRetainedData() {
        delete()
        val before = snapshot()
        delete(); delete("unknown' OR 1=1 --")
        assertEquals(before, snapshot())
    }
    @Test fun failureRollsBackActiveStatusAndFuturePlan() {
        val before = snapshot()
        sql("CREATE TRIGGER prevent_item_delete BEFORE DELETE ON items BEGIN SELECT RAISE(ABORT, 'test failure'); END")
        db.autoCommit = false
        try {
            executeDeletion("target")
            fail("Expected deletion failure")
        } catch (_: java.sql.SQLException) {
            db.rollback()
        } finally { db.autoCommit = true }
        assertEquals(before, snapshot())
    }
    @Test fun lastItemDeletionLeavesNoScheduledOrActiveWork() {
        delete("target"); delete("other")
        assertTrue(rows("SELECT * FROM items").isEmpty())
        assertTrue(rows("SELECT * FROM plans").isEmpty())
        assertTrue(rows("SELECT * FROM occurrences WHERE status='ACTIVE'").isEmpty())
        assertEquals(10, rows("SELECT * FROM occurrences").size)
    }
}
