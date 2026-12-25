package com.example.myreminder.data

internal object CategoryStorage {
    const val CREATE = "CREATE TABLE categories (id TEXT PRIMARY KEY, label TEXT NOT NULL, complete INTEGER NOT NULL, archived INTEGER NOT NULL DEFAULT 0)"
    const val ARCHIVE_MIGRATION = "ALTER TABLE categories ADD COLUMN archived INTEGER NOT NULL DEFAULT 0"
    const val ARCHIVE = "UPDATE categories SET archived=1 WHERE id=? AND archived=0"

    const val INSERT_PRESET = "INSERT OR IGNORE INTO categories(id,label,complete) VALUES (?,?,?)"

    fun schemaChangesBeforePresets(oldVersion: Int) = when (oldVersion) {
        1, 2 -> listOf(CREATE)
        3 -> listOf(ARCHIVE_MIGRATION)
        4 -> emptyList()
        else -> error("Unsupported category schema: $oldVersion")
    }

    fun canArchive(usedByItem: Boolean, usedByPause: Boolean) = !usedByItem && !usedByPause
}
