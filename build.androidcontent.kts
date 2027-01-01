package com.javis.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class PermissionActivity : AppCompatActivity() {

    private lateinit var statusNotifAccess: TextView
    private lateinit var statusMic: TextView
    private lateinit var statusPostNotif: TextView
    private lateinit var statusBattery: TextView
    private lateinit var statusExactAlarm: TextView

    private val multiPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshChecks() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permissions)

        statusNotifAccess = findViewById(R.id.statusNotifAccess)
        statusMic = findViewById(R.id.statusMic)
        statusPostNotif = findViewById(R.id.statusPostNotif)
        statusBattery = findViewById(R.id.statusBattery)
        statusExactAlarm = findViewById(R.id.statusExactAlarm)

        findViewById<Button>(R.id.btnNotifAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnMic).setOnClickListener {
            multiPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
        findViewById<Button>(R.id.btnPostNotif).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                multiPermLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
        findViewById<Button>(R.id.btnExactAlarm).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }
        findViewById<Button>(R.id.btnBackToJavis).setOnClickListener {
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshChecks()
    }

    private fun refreshChecks() {
        val notifListenerOk = isNotificationListenerEnabled()
        setStatus(statusNotifAccess, "Notification Access", notifListenerOk)

        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        setStatus(statusMic, "Microphone", micOk)

        val postNotifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        setStatus(statusPostNotif, "Notifications", postNotifOk)

        val pm = getSystemService(PowerManager::class.java)
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        setStatus(statusBattery, "Battery Optimization Ignored", batteryOk)

        val exactOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(android.app.AlarmManager::class.java)
            am.canScheduleExactAlarms()
        } else true
        setStatus(statusExactAlarm, "Exact Alarms", exactOk)
    }

    private fun setStatus(view: TextView, label: String, ok: Boolean) {
        view.text = if (ok) "✓ $label: Granted" else "✕ $label: Required"
        view.setTextColor(if (ok) Color.parseColor("#22C55E") else Color.parseColor("#F87171"))
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val cn = ComponentName(this, JavisNotificationListener::class.java)
        return flat.contains(cn.flattenToString()) || flat.contains(cn.packageName)
    }
}
