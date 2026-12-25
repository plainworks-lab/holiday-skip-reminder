package com.example.myreminder.data

import com.example.myreminder.domain.Category
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import org.junit.Assert.*
import org.junit.Test

class PresetCategoryMigrationTest {
    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }
    private fun Connection.scalar(sql: String): String = createStatement().use { statement ->
        statement.executeQuery(sql).use { result -> check(result.next()); result.getString(1) }
    }

    private fun Connection.seed() {
        prepareStatement(CategoryStorage.INSERT_PRESET).use { insert ->
            Category.entries.forEach {
                insert.setString(1, it.name)
                insert.setString(2, it.label)
                insert.setInt(3, if (it.repeats) 1 else 0)
                insert.executeUpdate()
            }
        }
    }

    @Test fun allSupportedVersionsKeepStablePresetIdsAndRecords() {
        for (oldVersion in 1..4) {
            DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
                db.exec("CREATE TABLE items(id TEXT PRIMARY KEY, category TEXT, at TEXT)")
                db.exec("CREATE TABLE pauses(category TEXT)")
                db.exec("CREATE TABLE occurrences(category TEXT, status TEXT)")
                db.exec("INSERT INTO items VALUES ('morning','MEDICINE','07:00')")
                db.exec("INSERT INTO pauses VALUES ('COMMUTE')")
                db.exec("INSERT INTO occurrences VALUES ('PRESSURE','COMPLETED')")
                if (oldVersion >= 3) {
                    db.exec(if (oldVersion == 4) CategoryStorage.CREATE else
                        "CREATE TABLE categories (id TEXT PRIMARY KEY, label TEXT NOT NULL, complete INTEGER NOT NULL)")
                    db.exec("INSERT INTO categories(id,label,complete) VALUES ('exercise','運動',0)")
                    if (oldVersion == 4) db.exec("UPDATE categories SET archived=1 WHERE id='exercise'")
                }
                CategoryStorage.schemaChangesBeforePresets(oldVersion).forEach { db.exec(it) }
                db.seed()
                assertEquals("1", db.scalar("SELECT complete FROM categories WHERE id='MEDICINE'"))
                assertEquals("0", db.scalar("SELECT complete FROM categories WHERE id='COMMUTE'"))
                assertEquals("1", db.scalar("SELECT complete FROM categories WHERE id='PRESSURE'"))
                db.exec("UPDATE categories SET label='Morning', complete=0 WHERE id='MEDICINE'")
                assertEquals("Morning@07:00", db.scalar("SELECT label || '@' || at FROM items JOIN categories ON items.category=categories.id"))
                assertEquals("1", db.scalar("SELECT count(*) FROM pauses JOIN categories ON pauses.category=categories.id"))
                assertEquals("COMPLETED", db.scalar("SELECT status FROM occurrences JOIN categories ON occurrences.category=categories.id"))
                if (oldVersion >= 3) assertEquals(if (oldVersion == 4) "1" else "0", db.scalar("SELECT archived FROM categories WHERE id='exercise'"))
            }
        }
    }

    @Test fun newPresetLabelDoesNotReplaceExistingNames() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.exec(CategoryStorage.CREATE)
            db.seed()
            assertEquals("通常日のルーティン", db.scalar("SELECT label FROM categories WHERE id='COMMUTE'"))
            db.exec("UPDATE categories SET label='通勤日のルーティン' WHERE id='COMMUTE'")
            db.seed()
            assertEquals("通勤日のルーティン", db.scalar("SELECT label FROM categories WHERE id='COMMUTE'"))
            db.exec("UPDATE categories SET label='自分の予定' WHERE id='COMMUTE'")
            db.seed()
            assertEquals("自分の予定", db.scalar("SELECT label FROM categories WHERE id='COMMUTE'"))
        }
    }

    @Test fun archivedPresetsStayArchivedAfterReopenAndKeepHistoryLabels() {
        val temp = Files.createTempFile("preset-category-test", ".sqlite")
        val url = "jdbc:sqlite:" + temp.toAbsolutePath()
        try {
            DriverManager.getConnection(url).use { db ->
                db.exec(CategoryStorage.CREATE)
                db.seed()
                db.exec("CREATE TABLE occurrences(category TEXT)")
                db.exec("INSERT INTO occurrences VALUES ('PRESSURE')")
                db.exec("UPDATE categories SET label='Pressure' WHERE id='PRESSURE'")
                for (category in Category.entries) {
                    db.prepareStatement(CategoryStorage.ARCHIVE).use {
                        it.setString(1, category.name)
                        assertEquals(1, it.executeUpdate())
                    }
                }
            }
            DriverManager.getConnection(url).use { reopened ->
                assertEquals("0", reopened.scalar("SELECT count(*) FROM categories WHERE archived=0"))
                assertEquals("Pressure", reopened.scalar("SELECT label FROM occurrences JOIN categories ON occurrences.category=categories.id"))
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
