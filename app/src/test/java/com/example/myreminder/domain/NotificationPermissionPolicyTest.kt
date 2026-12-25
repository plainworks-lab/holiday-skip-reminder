package com.example.myreminder.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationPermissionPolicyTest {
    @Test fun belowApi33OpensAppSettings() {
        assertEquals(
            NotificationPermissionAction.OPEN_APP_SETTINGS,
            NotificationPermissionPolicy.action(
                sdkInt = 32,
                runtimePermissionGranted = false,
                requestedBefore = false,
                shouldShowRationale = false
            )
        )
    }

    @Test fun grantedRuntimePermissionWithOsNotificationsOffOpensAppSettings() {
        assertEquals(
            NotificationPermissionAction.OPEN_APP_SETTINGS,
            NotificationPermissionPolicy.action(
                sdkInt = 34,
                runtimePermissionGranted = true,
                requestedBefore = true,
                shouldShowRationale = false
            )
        )
    }

    @Test fun firstRequestOrRationaleRequiredRequestsRuntimePermission() {
        assertEquals(
            NotificationPermissionAction.REQUEST_RUNTIME_PERMISSION,
            NotificationPermissionPolicy.action(
                sdkInt = 33,
                runtimePermissionGranted = false,
                requestedBefore = false,
                shouldShowRationale = false
            )
        )
        assertEquals(
            NotificationPermissionAction.REQUEST_RUNTIME_PERMISSION,
            NotificationPermissionPolicy.action(
                sdkInt = 33,
                runtimePermissionGranted = false,
                requestedBefore = true,
                shouldShowRationale = true
            )
        )
    }

    @Test fun permanentlyDeniedOpensAppSettingsDirectly() {
        assertEquals(
            NotificationPermissionAction.OPEN_APP_SETTINGS,
            NotificationPermissionPolicy.action(
                sdkInt = 33,
                runtimePermissionGranted = false,
                requestedBefore = true,
                shouldShowRationale = false
            )
        )
    }
}
