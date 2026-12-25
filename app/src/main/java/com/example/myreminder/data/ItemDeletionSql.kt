package com.example.myreminder.data

/** Run together in a transaction. History and duplicate-prevention receipts are retained. */
object ItemDeletionSql {
    const val CLOSE_ACTIVE = "UPDATE occurrences SET status='UNCONFIRMED', retryAt=0, finishedAt=?, reason='通知項目を削除' WHERE itemId=? AND status='ACTIVE'"
    const val DELETE_PLAN = "DELETE FROM plans WHERE itemId=?"
    const val DELETE_ITEM = "DELETE FROM items WHERE id=?"
}
