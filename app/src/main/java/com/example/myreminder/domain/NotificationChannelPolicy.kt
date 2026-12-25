package com.example.myreminder.domain

object NotificationChannelPolicy {
    fun description(categoryLabel: String): String =
        categoryLabel + "（音・バイブはAndroid設定で変更できます）"

    fun needsUpdate(
        existingName: CharSequence?,
        existingDescription: String?,
        itemTitle: String,
        categoryLabel: String
    ): Boolean = existingName?.toString() != itemTitle || existingDescription != description(categoryLabel)
}
