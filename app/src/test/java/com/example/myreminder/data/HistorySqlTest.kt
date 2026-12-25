package com.example.myreminder.data

import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** Executes the production migration/deletion SQL against real SQLite, not mocked return values. */
class HistorySqlTest {
    private lateinit var db: Connection
    @Before fun createVersionOneFixture() {
        Class.forName("org.sqlite.JDBC")
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        sql("CREATE TABLE items (id TEXT PRIMARY KEY, config TEXT NOT NULL)")
        sql("CREATE TABLE engine_state (name TEXT PRIMARY KEY, value TEXT NOT NULL)")
        sql("CREATE TABLE plans (itemId TEXT PRIMARY KEY, occurrenceKey TEXT NOT NULL, due INTEGER NOT NULL)")
        sql("CREATE TABLE occurrences (occurrenceKey TEXT PRIMARY KEY, itemId TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, due INTEGER NOT NULL, status TEXT NOT NULL, retryAt INTEGER NOT NULL, lastNotified INTEGER NOT NULL, finishedAt INTEGER NOT NULL, reason TEXT NOT NULL)")
        sql("CREATE INDEX occurrence_status ON occurrences(status, due)")
        sql("CREATE TABLE day_overrides (day TEXT PRIMARY KEY, kind TEXT NOT NULL)")
        sql("CREATE TABLE pauses (id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT NOT NULL, start TEXT NOT NULL, end TEXT NOT NULL)")
        sql("INSERT INTO items VALUES ('item','unchanged-config')")
        sql("INSERT INTO engine_state VALUES ('zone','Asia/Tokyo')")
        sql("INSERT INTO plans VALUES ('item','item@tomorrow',999999999)")
        sql("INSERT INTO day_overrides VALUES ('2026-11-24','PAID_LEAVE')")
        sql("INSERT INTO pauses(category,start,end) VALUES ('PRESSURE','2026-11-25','2026-11-26')")
        listOf("ACTIVE", "COMPLETED", "SKIPPED", "UNCONFIRMED", "NOTIFIED").forEachIndexed { index, status ->
            sql("INSERT INTO occurrences VALUES ('key" + index + "','item','private-title','MEDICINE',1000,'" + status + "',9000,1000,2000,'reason')")
        }
        sql("PRAGMA user_version=1")
    }
    @After fun close() { db.close() }
    private fun sql(query: String) = db.createStatement().use { it.execute(query) }
    private fun scalar(query: String): String = db.createStatement().use { s -> s.executeQuery(query).use { r -> check(r.next()); r.getString(1) } }
    private fun migrate() {
        db.autoCommit = false
        sql(HistorySql.CREATE_RECEIPTS)
        sql(HistorySql.SEED_RECEIPTS)
        sql("PRAGMA user_version=2")
        db.commit()
        db.autoCommit = true
    }
    private fun count(table: String) = scalar("SELECT COUNT(*) FROM " + table).toInt()
    private fun protectedSnapshot(): List<String> = listOf(
        scalar("SELECT config FROM items"), scalar("SELECT occurrenceKey FROM plans"),
        scalar("SELECT due FROM plans"), scalar("SELECT kind FROM day_overrides"),
        scalar("SELECT category||start||end FROM pauses"), scalar("SELECT value FROM engine_state"),
        scalar("SELECT status||retryAt FROM occurrences WHERE occurrenceKey='key0'")
    )
    private fun deleteOne(key: String): Int = db.prepareStatement(HistorySql.DELETE_ONE).use {
        it.setString(1, key); it.executeUpdate()
    }
    private fun seen(key: String): Boolean = db.prepareStatement(HistorySql.SEEN).use {
        it.setString(1, key); it.executeQuery().use { r -> r.next() }
    }
    @Test fun migrationPreservesVersionOneData() {
        val before = protectedSnapshot()
        migrate()
        assertEquals(before, protectedSnapshot())
        assertEquals(5, count("occurrences")); assertEquals(5, count("occurrence_receipts"))
        assertEquals("2", scalar("PRAGMA user_version"))
    }
    @Test fun singleDeletionKeepsActiveAndEveryFutureSetting() {
        migrate()
        val before = protectedSnapshot()
        assertEquals(1, deleteOne("key1"))
        assertEquals(4, count("occurrences"))
        assertEquals(before, protectedSnapshot())
        assertTrue(seen("key1"))
    }
    @Test fun bulkDeletionKeepsPendingRetryAndFuturePlans() {
        migrate()
        val before = protectedSnapshot()
        sql(HistorySql.DELETE_ALL)
        assertEquals(1, count("occurrences"))
        assertEquals(before, protectedSnapshot())
        assertEquals(5, count("occurrence_receipts"))
    }
    @Test fun activeOccurrenceCannotBeDeletedIndividually() {
        migrate()
        assertEquals(0, deleteOne("key0"))
        assertEquals("ACTIVE", scalar("SELECT status FROM occurrences WHERE occurrenceKey='key0'"))
    }
    @Test fun deletedHistoryCannotRegenerateSameNotification() {
        migrate()
        deleteOne("key1")
        assertTrue(seen("key1")) // The scheduler uses this receipt even when history no longer exists.
        assertEquals("0", scalar("SELECT COUNT(*) FROM occurrences WHERE occurrenceKey='key1'"))
    }
    @Test fun deletionActuallyRemovesHistoryPayload() {
        migrate()
        deleteOne("key1")
        assertEquals("0", scalar("SELECT COUNT(*) FROM occurrences WHERE occurrenceKey='key1'"))
        db.createStatement().use { s ->
            s.executeQuery("SELECT * FROM occurrence_receipts WHERE occurrenceKey='key1'").use { r ->
                assertEquals(1, r.metaData.columnCount); assertTrue(r.next()); assertEquals("key1", r.getString(1))
            }
        }
    }
    @Test fun unknownKeyIsHarmless() {
        migrate()
        assertEquals(0, deleteOne("not-a-key"))
        assertEquals(5, count("occurrences"))
    }
    @Test fun repeatedBulkDeletionIsIdempotent() {
        migrate()
        sql(HistorySql.DELETE_ALL)
        val before = protectedSnapshot()
        sql(HistorySql.DELETE_ALL)
        assertEquals(before, protectedSnapshot()); assertEquals(1, count("occurrences"))
    }
    @Test fun futureUnknownStateFailsClosed() {
        migrate()
        sql("UPDATE occurrences SET status='FUTURE_STATE' WHERE occurrenceKey='key1'")
        sql(HistorySql.DELETE_ALL)
        assertEquals(2, count("occurrences"))
        assertEquals(0, deleteOne("key1"))
    }
    @Test fun receiptsIgnoreDuplicateInsertions() {
        migrate()
        db.prepareStatement(HistorySql.RECORD_RECEIPT).use { it.setString(1, "key1"); it.executeUpdate() }
        sql(HistorySql.CREATE_RECEIPTS); sql(HistorySql.SEED_RECEIPTS)
        assertEquals(5, count("occurrence_receipts"))
    }
}
