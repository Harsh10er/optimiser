package com.yourname.gameoptimizer.services

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Settings

class GamingModeService : Service() {

    private var originalBrightness: Int = 0
    private var originalDndMode: Int = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "ENABLE_GAMING_MODE") {
            enableGamingMode()
        } else if (intent?.action == "DISABLE_GAMING_MODE") {
            disableGamingMode()
        }
        return START_NOT_STICKY
    }

    private fun enableGamingMode() {
        // Save original settings
        try {
            originalBrightness = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Settings.SettingNotFoundException) {
            e.printStackTrace()
        }
        val n = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        originalDndMode = n.currentInterruptionFilter

        // Apply gaming mode settings
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 255)
        n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    private fun disableGamingMode() {
        // Restore original settings
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, originalBrightness)
        val n = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        n.setInterruptionFilter(originalDndMode)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}