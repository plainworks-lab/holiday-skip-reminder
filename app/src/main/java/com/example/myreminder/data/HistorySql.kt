package com.example.myreminder.data

/** Additive v1 -> v2 migration; no existing table is rebuilt or cleared. */
object HistorySql {
    const val CREATE_RECEIPTS = "CREATE TABLE IF NOT EXISTS occurrence_receipts (occurrenceKey TEXT PRIMARY KEY NOT NULL)"
    const val SEED_RECEIPTS = "INSERT OR IGNORE INTO occurrence_receipts(occurrenceKey) SELECT occurrenceKey FROM occurrences"
    const val RECORD_RECEIPT = "INSERT OR IGNORE INTO occurrence_receipts(occurrenceKey) VALUES (?)"
    const val FINAL_STATES = "('COMPLETED','SKIPPED','UNCONFIRMED','NOTIFIED')"
    const val DELETE_ONE = "DELETE FROM occurrences WHERE occurrenceKey=? AND status IN " + FINAL_STATES
    const val DELETE_ALL = "DELETE FROM occurrences WHERE status IN " + FINAL_STATES
    const val SEEN = "SELECT occurrenceKey FROM occurrence_receipts WHERE occurrenceKey=?"
}
