package com.example.myreminder.data

import com.example.myreminder.domain.*
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class PauseSqlTest {
    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }
    private fun Connection.setup() {
        exec(CategoryStorage.CREATE)
        exec(PauseSql.CREATE)
        exec("INSERT INTO categories VALUES ('first','First',1,0),('second','Second',0,0),('old','Old',0,1)")
        exec("INSERT INTO pauses(category,start,end) VALUES ('first','2026-12-17','2026-12-19')")
    }

    private fun Connection.addOne(category: String, start: String, end: String) =
        prepareStatement(PauseSql.INSERT_ONE).use {
            it.setString(1, category)
            it.setString(2, start)
            it.setString(3, end)
            it.executeUpdate()
        }

    private fun Connection.addForAll(start: String = "2026-12-16", end: String = "2026-12-18") =
        prepareStatement(PauseSql.INSERT_FOR_ALL_ACTIVE).use {
            it.setString(1, start)
            it.setString(2, end)
            it.executeUpdate()
        }

    private fun Connection.pauseRows(): List<Triple<String, String, String>> = createStatement().use { statement ->
        statement.executeQuery("SELECT category,start,end FROM pauses ORDER BY id").use { rows ->
            buildList {
                while (rows.next()) add(Triple(rows.getString(1), rows.getString(2), rows.getString(3)))
            }
        }
    }

    private fun Connection.pauses(): List<Pause> = createStatement().use { statement ->
        statement.executeQuery("SELECT category,start,end FROM pauses ORDER BY id").use { rows ->
            buildList {
                while (rows.next()) add(Pause(Category(rows.getString(1), "", false),
                    LocalDate.parse(rows.getString(2)), LocalDate.parse(rows.getString(3))))
            }
        }
    }

    @Test fun bulkAppliesOnlyToActiveCategoriesAtSaveAndPreservesOverlap() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            assertEquals(2, db.addForAll())
            db.exec("INSERT INTO categories VALUES ('later','Later',0,0)")
            val pauses = db.pauses()
            assertEquals(listOf("first", "first", "second"), pauses.map { it.category.name })
            assertEquals(listOf("2026-12-19", "2026-12-18", "2026-12-18"), pauses.map { it.end.toString() })
            val first = ReminderItem("a", "A", Category("first", "First", true), emptyMap(), emptyList(),
                commonTimes = listOf(LocalTime.of(9, 0)))
            val second = first.copy(id = "b", category = Category("second", "Second", false))
            val cal = DayCalendar(object : HolidaySource { override fun isHoliday(date: LocalDate) = false })
            val zone = ZoneOffset.UTC
            val now = Instant.parse("2026-12-16T00:00:00Z")
            assertEquals("2026-12-20T09:00:00Z", Planner.next(first, now, zone, cal, pauses)?.instant.toString())
            assertEquals("2026-12-19T09:00:00Z", Planner.next(second, now, zone, cal, pauses)?.instant.toString())
            db.exec("DELETE FROM pauses WHERE category='first' AND start='2026-12-16'")
            val remaining = db.pauses()
            assertTrue(Planner.times(first, LocalDate.parse("2026-12-18"), cal, remaining).isEmpty())
            assertTrue(Planner.times(second, LocalDate.parse("2026-12-18"), cal, remaining).isEmpty())
            assertEquals(LocalTime.of(9, 0), Planner.times(first, LocalDate.parse("2026-12-16"), cal, remaining).single())
        }
    }

    @Test fun rejectedBulkWriteDoesNotLeavePartiallyAddedPauses() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            db.exec("CREATE TRIGGER reject_second BEFORE INSERT ON pauses WHEN NEW.category='second' BEGIN SELECT RAISE(ABORT, 'test'); END")
            assertThrows(SQLException::class.java) { db.addForAll() }
            assertEquals(listOf("first"), db.pauses().map { it.category.name })
            assertEquals("2026-12-19", db.pauses().single().end.toString())
        }
    }

    @Test fun repeatedBulkInsertAddsZeroDuplicates() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            assertEquals(2, db.addForAll())
            assertEquals(0, db.addForAll())
            assertEquals(
                listOf(
                    Triple("first", "2026-12-17", "2026-12-19"),
                    Triple("first", "2026-12-16", "2026-12-18"),
                    Triple("second", "2026-12-16", "2026-12-18"),
                ),
                db.pauseRows(),
            )
        }
    }

    @Test fun existingExactPauseForOneCategoryDoesNotBlockOthers() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            db.exec("INSERT INTO pauses(category,start,end) VALUES ('first','2026-12-16','2026-12-18')")
            assertEquals(1, db.addForAll())
            val expected = listOf(
                Triple("first", "2026-12-17", "2026-12-19"),
                Triple("first", "2026-12-16", "2026-12-18"),
                Triple("second", "2026-12-16", "2026-12-18"),
            )
            assertEquals(expected, db.pauseRows())
            assertEquals(0, db.addForAll())
            assertEquals(expected, db.pauseRows())
        }
    }

    @Test fun overlappingNonIdenticalRangesStillInsertAndPreserveExisting() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            assertEquals(2, db.addForAll("2026-12-17", "2026-12-18"))
            assertEquals(2, db.addForAll("2026-12-16", "2026-12-19"))
            assertEquals(1, db.addForAll("2026-12-17", "2026-12-19"))
            assertEquals(
                listOf(
                    Triple("first", "2026-12-17", "2026-12-19"),
                    Triple("first", "2026-12-17", "2026-12-18"),
                    Triple("second", "2026-12-17", "2026-12-18"),
                    Triple("first", "2026-12-16", "2026-12-19"),
                    Triple("second", "2026-12-16", "2026-12-19"),
                    Triple("second", "2026-12-17", "2026-12-19"),
                ),
                db.pauseRows(),
            )
        }
    }

    @Test fun singlePauseInsertPreventsExactDuplicatesAndArchivedCategories() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.setup()
            assertEquals(0, db.addOne("first", "2026-12-17", "2026-12-19"))
            assertEquals(1, db.addOne("first", "2026-12-20", "2026-12-21"))
            assertEquals(1, db.addOne("second", "2026-12-17", "2026-12-19"))
            assertEquals(0, db.addOne("old", "2026-12-20", "2026-12-21"))
            assertEquals(
                listOf(
                    Triple("first", "2026-12-17", "2026-12-19"),
                    Triple("first", "2026-12-20", "2026-12-21"),
                    Triple("second", "2026-12-17", "2026-12-19"),
                ),
                db.pauseRows()
            )
        }
    }
}
