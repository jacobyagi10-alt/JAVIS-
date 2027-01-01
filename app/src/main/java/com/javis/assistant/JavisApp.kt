package com.javis.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class JavisApp : Application() {
    companion object {
        const val CHANNEL_WAKE = "javis_wake_channel"
        const val CHANNEL_REMINDERS = "javis_reminders_channel"
        const val CHANNEL_MESSAGES = "javis_messages_channel"
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WAKE, "JAVIS Wake Word", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Persistent foreground listener for Hey JAVIS"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "JAVIS Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Exact scheduled reminders"
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "JAVIS Message Alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Incoming chat and SMS announcements"
            }
        )
    }
}
