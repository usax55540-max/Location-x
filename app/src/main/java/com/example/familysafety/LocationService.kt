package com.example.familysafety

import android.app.*
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.*
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class LocationService : Service() {
    private lateinit var client: FusedLocationProviderClient
    private lateinit var deviceId: String
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        deviceId = p.getString("device_id", null) ?: run {
            val id = Build.MODEL + "-" + System.currentTimeMillis()
            p.edit().putString("device_id", id).apply()
            id
        }
        client = LocationServices.getFusedLocationProviderClient(this)
        startForeground()
        startLoop()
    }

    private fun startForeground() {
        val channel = NotificationChannel("fs", "Family Safety", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        val notif = NotificationCompat.Builder(this, "fs")
            .setContentTitle("Family Safety is active")
            .setContentText("Sharing location with parent")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
        startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    private fun startLoop() {
        val runnable = object : Runnable {
            override fun run() {
                sendUpdate()
                handler.postDelayed(this, 2 * 60 * 1000)
            }
        }
        handler.post(runnable)
    }

    private fun sendUpdate() {
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging

        client.lastLocation.addOnSuccessListener { loc: Location? ->
            Thread {
                try {
                    val json = JSONObject()
                        .put("device_id", deviceId)
                        .put("name", Build.MODEL)
                        .put("lat", loc?.latitude)
                        .put("lng", loc?.longitude)
                        .put("accuracy", loc?.accuracy)
                        .put("battery", battery)
                        .put("charging", charging)
                        .toString()
                    val c = URL(Config.SERVER_URL + "/device/update").openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("X-API-Key", Config.API_KEY)
                    c.outputStream.use { it.write(json.toByteArray()) }
                    c.responseCode
                    c.disconnect()
                } catch (e: Exception) {}
            }.start()
        }
    }

    override fun onBind(intent: android.content.Intent?) = null
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
