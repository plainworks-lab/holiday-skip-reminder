package com.example.myreminder.data

import java.sql.DriverManager
import org.junit.Assert.*
import org.junit.Test

class CategoryStorageTest {
    @Test fun upgradeKeepsExistingCategoryAndHistory() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { sql ->
                sql.execute("CREATE TABLE categories (id TEXT PRIMARY KEY, label TEXT NOT NULL, complete INTEGER NOT NULL)")
                sql.execute("CREATE TABLE occurrences (id TEXT PRIMARY KEY, category TEXT NOT NULL)")
                sql.execute("INSERT INTO categories VALUES ('exercise', '運動', 0)")
                sql.execute("INSERT INTO occurrences VALUES ('one', 'exercise')")
                sql.execute(CategoryStorage.ARCHIVE_MIGRATION)
                sql.executeQuery("SELECT label,complete,archived FROM categories WHERE id='exercise'").use {
                    assertTrue(it.next()); assertEquals("運動", it.getString(1))
                    assertEquals(0, it.getInt(2)); assertEquals(0, it.getInt(3))
                }
                db.prepareStatement(CategoryStorage.ARCHIVE).use {
                    it.setString(1, "exercise"); assertEquals(1, it.executeUpdate())
                }
                sql.executeQuery("SELECT label FROM occurrences JOIN categories ON occurrences.category=categories.id").use {
                    assertTrue(it.next()); assertEquals("運動", it.getString(1))
                }
                sql.executeQuery("SELECT count(*) FROM categories WHERE archived=0").use {
                    assertTrue(it.next()); assertEquals(0, it.getInt(1))
                }
            }
        }
    }

    @Test fun schedulesAndPausesBothPreventRemoval() {
        assertTrue(CategoryStorage.canArchive(false, false))
        assertFalse(CategoryStorage.canArchive(true, false))
        assertFalse(CategoryStorage.canArchive(false, true))
        assertFalse(CategoryStorage.canArchive(true, true))
    }
}
