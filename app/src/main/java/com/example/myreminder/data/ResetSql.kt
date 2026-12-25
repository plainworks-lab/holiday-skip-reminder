package com.example.myreminder.data

internal object ResetSql {
    const val CREATE_RESTORABLE =
        "CREATE TABLE IF NOT EXISTS reset_restorable_categories(id TEXT PRIMARY KEY NOT NULL)"

    const val MARK_RESTORABLE =
        "INSERT OR IGNORE INTO reset_restorable_categories(id) SELECT id FROM categories WHERE archived = 0"

    const val ARCHIVE_ALL =
        "UPDATE categories SET archived = 1 WHERE archived = 0"

    const val CLOSE_ACTIVE =
        "UPDATE occurrences SET status = 'UNCONFIRMED', retryAt = 0, finishedAt = ?, reason = '一括消去' WHERE status = 'ACTIVE'"

    val DELETES: List<String> = listOf(
        "DELETE FROM plans",
        "DELETE FROM pauses",
        "DELETE FROM items",
        "DELETE FROM day_overrides"
    )
}
