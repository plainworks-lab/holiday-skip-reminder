package com.example.myreminder.domain

enum class NotificationPermissionAction {
    REQUEST_RUNTIME_PERMISSION,
    OPEN_APP_SETTINGS
}

object NotificationPermissionPolicy {
    fun action(
        sdkInt: Int,
        runtimePermissionGranted: Boolean,
        requestedBefore: Boolean,
        shouldShowRationale: Boolean
    ): NotificationPermissionAction {
        if (sdkInt < 33) return NotificationPermissionAction.OPEN_APP_SETTINGS
        if (runtimePermissionGranted) return NotificationPermissionAction.OPEN_APP_SETTINGS
        if (requestedBefore && !shouldShowRationale) return NotificationPermissionAction.OPEN_APP_SETTINGS
        return NotificationPermissionAction.REQUEST_RUNTIME_PERMISSION
    }
}
