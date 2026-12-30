package com.almostblue.notifications

import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityTest {

    @Test
    fun `notifications autorisées avant Android 13 sans permission runtime`() {
        assertTrue(areNotificationsAllowed(sdkInt = 32, appNotificationsEnabled = true, postPermissionGranted = false))
    }

    @Test
    fun `notifications coupées par l'utilisateur, quelle que soit la version`() {
        assertFalse(areNotificationsAllowed(sdkInt = 32, appNotificationsEnabled = false, postPermissionGranted = true))
        assertFalse(areNotificationsAllowed(sdkInt = 34, appNotificationsEnabled = false, postPermissionGranted = true))
    }

    @Test
    fun `Android 13+ exige la permission POST_NOTIFICATIONS`() {
        assertFalse(areNotificationsAllowed(sdkInt = 33, appNotificationsEnabled = true, postPermissionGranted = false))
        assertTrue(areNotificationsAllowed(sdkInt = 33, appNotificationsEnabled = true, postPermissionGranted = true))
    }

    @Test
    fun `isReliabilityOk ne juge que l'heure de tir`() {
        val ok = ReliabilityStatus(
            batteryOptimized = false,
            exactAlarmAllowed = true,
            needsPowerManager = false,
            notificationsAllowed = false,
        )
        assertTrue(isReliabilityOk(ok))
    }

    @Test
    fun `écran des notifications de l'app depuis Android 8, fiche de l'app avant`() {
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, appNotificationSettingsAction(26))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appNotificationSettingsAction(25))
    }
}
