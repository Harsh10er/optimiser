package com.yourname.gameoptimizer.services

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.RequiresApi

class ThermalMonitorService : Service() {

    private lateinit var powerManager: PowerManager
    private var thermalStatusListener: PowerManager.OnThermalStatusChangedListener? = null

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onCreate() {
        super.onCreate()
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager

        thermalStatusListener = PowerManager.OnThermalStatusChangedListener {
            val intent = Intent("com.yourname.gameoptimizer.THERMAL_STATUS_UPDATE")
            intent.putExtra("status", it)
            sendBroadcast(intent)
        }

        powerManager.addThermalStatusListener(thermalStatusListener!!)

        // Also, let's get battery temperature
        val batteryStatusReceiver = object: BroadcastReceiver() {
            override fun onReceive(p0: Context?, p1: Intent?) {
                val temperature = p1?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
                if (temperature != null && temperature != -1) {
                    val intent = Intent("com.yourname.gameoptimizer.THERMAL_STATUS_UPDATE")
                    intent.putExtra("temperature", temperature.toFloat() / 10)
                    sendBroadcast(intent)
                }
            }
        }

        registerReceiver(batteryStatusReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onDestroy() {
        super.onDestroy()
        if (thermalStatusListener != null) {
            powerManager.removeThermalStatusListener(thermalStatusListener!!)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
