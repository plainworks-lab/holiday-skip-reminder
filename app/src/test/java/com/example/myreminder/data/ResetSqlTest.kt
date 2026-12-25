package com.example.myreminder.data

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

class ResetSqlTest {
    private lateinit var db: Connection

    @Before fun seed() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        execute(CategoryStorage.CREATE)
        execute(ResetSql.CREATE_RESTORABLE)
        execute(HistorySql.CREATE_RECEIPTS)
        execute("CREATE TABLE plans(itemId TEXT)")
        execute("CREATE TABLE pauses(category TEXT)")
        execute("CREATE TABLE items(id TEXT, enabled INTEGER)")
        execute("CREATE TABLE day_overrides(day TEXT)")
        execute("CREATE TABLE occurrences(occurrenceKey TEXT, itemId TEXT, status TEXT, retryAt INTEGER, finishedAt INTEGER, reason TEXT)")
        execute("INSERT INTO categories VALUES ('preset','初期',1,0), ('custom','任意',0,0), ('old','過去',1,1)")
        execute("INSERT INTO items VALUES ('one',1), ('two',0)")
        execute("INSERT INTO plans VALUES ('one')")
        execute("INSERT INTO pauses VALUES ('custom')")
        execute("INSERT INTO day_overrides VALUES ('2027-01-01')")
        execute("INSERT INTO occurrences VALUES ('a','one','ACTIVE',15,0,'current'), ('b','one','COMPLETED',0,42,'history')")
        execute(HistorySql.SEED_RECEIPTS)
    }

    @After fun close() = db.close()
    private fun execute(sql: String) { db.createStatement().use { it.executeUpdate(sql) } }
    private fun rows(sql: String): List<List<String>> = db.createStatement().use { statement ->
        statement.executeQuery(sql).use { cursor ->
            buildList { while (cursor.next()) add((1..cursor.metaData.columnCount).map(cursor::getString)) }
        }
    }
    private fun applyReset() {
        db.autoCommit = false
        try {
            db.prepareStatement(ResetSql.CLOSE_ACTIVE).use { it.setLong(1, 100); it.executeUpdate() }
            execute(ResetSql.MARK_RESTORABLE)
            execute(ResetSql.ARCHIVE_ALL)
            ResetSql.DELETES.forEach(::execute)
            db.commit()
        } catch (e: SQLException) {
            db.rollback()
            throw e
        } finally { db.autoCommit = true }
    }

    @Test fun removesAllSchedulesAndOnlyMarksCurrentlyActiveCategoriesRestorable() {
        applyReset()
        assertEquals(listOf(listOf("custom"), listOf("preset")),
            rows("SELECT id FROM reset_restorable_categories ORDER BY id"))
        for (table in listOf("plans", "pauses", "items", "day_overrides")) assertEquals(emptyList<Any>(), rows("SELECT * FROM $table"))
        assertTrue(rows("SELECT id FROM categories WHERE archived=0").isEmpty())
        assertEquals(listOf(listOf("初期"), listOf("任意"), listOf("過去")),
            rows("SELECT label FROM categories ORDER BY rowid"))
        assertEquals(listOf(listOf("UNCONFIRMED", "0", "100"), listOf("COMPLETED", "0", "42")),
            rows("SELECT status,retryAt,finishedAt FROM occurrences ORDER BY occurrenceKey"))
        assertEquals(listOf(listOf("history")), rows("SELECT reason FROM occurrences WHERE occurrenceKey='b'"))
        assertEquals(listOf(listOf("a"), listOf("b")), rows("SELECT * FROM occurrence_receipts ORDER BY 1"))
        applyReset()
        assertEquals(2, rows("SELECT id FROM reset_restorable_categories").size)
    }

    @Test fun databaseFailureRollsBackArchivingAndNotificationsState() {
        val tables = listOf("plans", "pauses", "items", "day_overrides", "occurrences", "categories", "reset_restorable_categories")
        val before = tables.map { rows("SELECT * FROM $it ORDER BY 1") }
        execute("CREATE TRIGGER fail_reset BEFORE DELETE ON items BEGIN SELECT RAISE(ABORT, 'fabricated test failure'); END")
        assertThrows(SQLException::class.java) { applyReset() }
        assertEquals(before, tables.map { rows("SELECT * FROM $it ORDER BY 1") })
    }
}
