
package com.javis.assistant

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

data class PendingMessage(
    val id: Long,
    val appName: String,
    val packageName: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val replyAction: PendingIntent?,
    val remoteInputs: List<RemoteInput>,
    val resultKey: String?
)

object NotificationStore {

    private const val MAX_MESSAGES = 100

    private val messages = mutableListOf<PendingMessage>()

    private var webCallback:
        ((String, String, String, String, Boolean) -> Unit)? = null

    @Synchronized
    fun attachWebCallback(
        callback: ((String, String, String, String, Boolean) -> Unit)?
    ) {
        webCallback = callback
    }

    @Synchronized
    fun addMessage(message: PendingMessage): Boolean {
        messages.removeAll {
            it.id == message.id &&
            it.packageName == message.packageName
        }

        messages.add(0, message)

        while (messages.size > MAX_MESSAGES) {
            messages.removeAt(messages.lastIndex)
        }

        webCallback?.invoke(
            message.appName,
            message.sender,
            message.text,
            message.packageName,
            message.replyAction != null &&
                message.remoteInputs.isNotEmpty()
        )

        return true
    }

    @Synchronized
    fun toJsonArrayString(): String {
        val array = JSONArray()

        messages.forEach { message ->
            array.put(JSONObject().apply {
                put("id", message.id)
                put("appName", message.appName)
                put("packageName", message.packageName)
                put("sender", message.sender)
                put("text", message.text)
                put("timestamp", message.timestamp)
                put(
                    "canReply",
                    message.replyAction != null &&
                        message.remoteInputs.isNotEmpty()
                )
            })
        }

        return array.toString()
    }

    @Synchronized
    fun replyToLast(context: Context, text: String): Boolean {
        if (text.isBlank()) return false

        val message = messages.firstOrNull() ?: return false
        val pendingIntent = message.replyAction ?: return false
        val inputs = message.remoteInputs

        if (inputs.isEmpty()) return false

        val resultKey = message.resultKey
            ?: inputs.firstOrNull()?.resultKey
            ?: return false

        return try {
            val intent = Intent()
            val results = android.os.Bundle().apply {
                putCharSequence(resultKey, text)
            }

            RemoteInput.addResultsToIntent(
                inputs.toTypedArray(),
                intent,
                results
            )

            pendingIntent.send(context, 0, intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
