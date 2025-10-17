package com.yourname.gameoptimizer.services

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

class RamCleanerService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        cleanRam()
        stopSelf()
        return START_NOT_STICKY
    }

    private fun cleanRam() {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val runningProcesses = activityManager.runningAppProcesses
        if (runningProcesses != null) {
            for (processInfo in runningProcesses) {
                if (processInfo.importance >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED) {
                    for (pkg in processInfo.pkgList) {
                        activityManager.killBackgroundProcesses(pkg)
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}