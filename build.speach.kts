package com.javis.assistant

import android.app.Activity
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import java.util.Locale

class JavisBridge(
    private val activity: Activity,
    private val onSpeakStateChanged: (Boolean) -> Unit
) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(activity.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        WakeWordForegroundService.isSpeakingNow = true
                        onSpeakStateChanged(true)
                    }
                    override fun onDone(utteranceId: String?) {
                        WakeWordForegroundService.isSpeakingNow = false
                        onSpeakStateChanged(false)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        WakeWordForegroundService.isSpeakingNow = false
                        onSpeakStateChanged(false)
                    }
                })
                ttsReady = true
            }
        }
    }

    @JavascriptInterface
    fun setReminder(text: String, timestampMillis: Double): Int {
        val ts = timestampMillis.toLong()
        return ReminderStore.scheduleExact(activity.applicationContext, text, ts)
    }

    @JavascriptInterface
    fun canReplyToLast(): Boolean {
        return NotificationStore.canReplyToLast()
    }

    @JavascriptInterface
    fun lastMessagePackageName(): String {
        return NotificationStore.lastMessagePackageName()
    }

    @JavascriptInterface
    fun replyToLast(text: String): Boolean {
        return NotificationStore.replyToLast(activity.applicationContext, text)
    }

    @JavascriptInterface
    fun openApp(packageName: String): Boolean {
        if (packageName == "android.settings") {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }
        val candidates = if (packageName == "com.whatsapp") {
            listOf("com.whatsapp", "com.whatsapp.w4b")
        } else {
            listOf(packageName)
        }
        for (pkg in candidates) {
            val launch = activity.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activity.startActivity(launch)
                return true
            }
        }
        return false
    }

    @JavascriptInterface
    fun getPendingNotifications(): String {
        return NotificationStore.toJsonArrayString()
    }

    @JavascriptInterface
    fun getNotificationsForApp(packageName: String): String {
        return NotificationStore.getNotificationsForApp(packageName)
    }

    @JavascriptInterface
    fun requestNotificationAccess() {
        activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    @JavascriptInterface
    fun vibrate(millis: Long = 180) {
        val vib = activity.getSystemService(Vibrator::class.java)
        vib?.vibrate(VibrationEffect.createOneShot(millis.coerceIn(20, 2000), VibrationEffect.DEFAULT_AMPLITUDE))
    }

    @JavascriptInterface
    fun speakNative(text: String) {
        if (!ttsReady) return
        WakeWordForegroundService.isSpeakingNow = true
        onSpeakStateChanged(true)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "javis_native_${System.currentTimeMillis()}")
    }

    @JavascriptInterface
    fun setForegroundListening(enabled: Boolean) {
        val intent = Intent(activity, WakeWordForegroundService::class.java).apply {
            action = if (enabled) WakeWordForegroundService.ACTION_START else WakeWordForegroundService.ACTION_STOP
        }
        if (enabled) activity.startForegroundService(intent) else activity.startService(intent)
    }

    @JavascriptInterface
    fun openPermissionsScreen() {
        activity.startActivity(Intent(activity, PermissionActivity::class.java))
    }

    fun destroy() {
        WakeWordForegroundService.isSpeakingNow = false
        tts?.stop()
        tts?.shutdown()
    }
}
