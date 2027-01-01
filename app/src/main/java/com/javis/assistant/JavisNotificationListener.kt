package com.javis.assistant

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import java.util.Locale

class JavisNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val watchedPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.facebook.orca",
        "org.telegram.messenger",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging"
    )

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            ttsReady = true
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        val defaultSmsPkg = Telephony.Sms.getDefaultSmsPackage(this)
        if (pkg !in watchedPackages && pkg != defaultSmsPkg) return

        val extras = sbn.notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        val appLabel = when (pkg) {
            "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
            "com.facebook.orca" -> "Messenger"
            "org.telegram.messenger" -> "Telegram"
            else -> "SMS"
        }

        val replyAction = findReplyAction(sbn.notification)
        val msg = PendingMessage(
            id = sbn.id.toLong(),
            appName = appLabel,
            packageName = pkg,
            sender = if (sender.isEmpty()) appLabel else sender,
            text = text,
            timestamp = sbn.postTime,
            replyAction = replyAction?.actionIntent,
            remoteInputs = replyAction?.remoteInputs?.toList().orEmpty(),
            resultKey = replyAction?.remoteInputs?.firstOrNull()?.resultKey
        )

        val added = NotificationStore.addMessage(msg)
        if (added && ttsReady && !WakeWordForegroundService.isSpeakingNow) {
            tts?.speak("New $appLabel message from ${msg.sender}: ${msg.text}", TextToSpeech.QUEUE_ADD, null, "javis_msg_${System.currentTimeMillis()}")
        }
    }

    private fun findReplyAction(notification: Notification): Notification.Action? {
        val actions = notification.actions ?: return null
        return actions.firstOrNull { action ->
            val inputs = action.remoteInputs ?: return@firstOrNull false
            inputs.any { it.allowFreeFormInput }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
