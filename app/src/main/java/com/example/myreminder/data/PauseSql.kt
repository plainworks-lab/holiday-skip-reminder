package com.example.myreminder.data

internal object PauseSql {
    const val CREATE = "CREATE TABLE pauses (id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT NOT NULL, start TEXT NOT NULL, end TEXT NOT NULL)"
    const val INSERT_ONE =
        "INSERT INTO pauses(category,start,end) " +
            "SELECT c.id,p.start_date,p.end_date " +
            "FROM categories c CROSS JOIN (SELECT ? AS category_id,? AS start_date,? AS end_date) p " +
            "WHERE c.id=p.category_id AND c.archived=0 AND NOT EXISTS (" +
            "SELECT 1 FROM pauses existing " +
            "WHERE existing.category=c.id AND existing.start=p.start_date AND existing.end=p.end_date" +
            ")"
    const val INSERT_FOR_ALL_ACTIVE =
        "INSERT INTO pauses(category,start,end) " +
            "SELECT c.id,p.start_date,p.end_date " +
            "FROM categories c CROSS JOIN (SELECT ? AS start_date,? AS end_date) p " +
            "WHERE c.archived=0 AND NOT EXISTS (" +
            "SELECT 1 FROM pauses existing " +
            "WHERE existing.category=c.id AND existing.start=p.start_date AND existing.end=p.end_date" +
            ")"
}
