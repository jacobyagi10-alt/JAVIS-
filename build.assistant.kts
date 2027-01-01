package com.javis.assistant

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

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
    private val items = CopyOnWriteArrayList<PendingMessage>()
    private val seenKeys = LinkedHashSet<String>()
    private var lastReplyable: PendingMessage? = null
    private var webCallback: ((String, String, String) -> Unit)? = null

    fun attachWebCallback(cb: ((String, String, String) -> Unit)?) {
        webCallback = cb
    }

    @Synchronized
    fun addMessage(msg: PendingMessage): Boolean {
        val dedupKey = "${msg.packageName}|${msg.sender}|${msg.text}"
        if (seenKeys.contains(dedupKey)) return false
        seenKeys.add(dedupKey)
        if (seenKeys.size > 200) {
            val first = seenKeys.iterator().next()
            seenKeys.remove(first)
        }
        items.add(0, msg)
        if (items.size > 50) {
            while (items.size > 50) items.removeAt(items.lastIndex)
        }
        if (msg.replyAction != null && msg.resultKey != null) {
            lastReplyable = msg
        }
        webCallback?.invoke(msg.appName, msg.sender, msg.text)
        return true
    }

    fun toJsonArrayString(): String {
        val arr = JSONArray()
        items.take(20).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("app", m.appName)
                    put("packageName", m.packageName)
                    put("sender", m.sender)
                    put("text", m.text)
                    put("time", m.timestamp)
                    put("canReply", m.replyAction != null && m.resultKey != null)
                }
            )
        }
        return arr.toString()
    }

    fun replyToLast(context: Context, replyText: String): Boolean {
        val target = lastReplyable ?: items.firstOrNull { it.replyAction != null && it.resultKey != null } ?: return false
        val pending = target.replyAction ?: return false
        val key = target.resultKey ?: return false
        return try {
            val intent = Intent()
            val bundle = Bundle().apply { putCharSequence(key, replyText) }
            val inputs = target.remoteInputs.toTypedArray()
            if (inputs.isNotEmpty()) {
                RemoteInput.addResultsToIntent(inputs, intent, bundle)
            }
            pending.send(context, 0, intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
