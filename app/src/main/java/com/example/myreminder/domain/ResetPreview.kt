package com.example.myreminder.domain

data class ResetPreview(
    val dates: Int,
    val categories: Int,
    val reminders: Int,
    val pauses: Int,
    val hasCustomRule: Boolean
) {
    val hasData: Boolean get() = dates > 0 || categories > 0 || reminders > 0 || pauses > 0 || hasCustomRule
}
