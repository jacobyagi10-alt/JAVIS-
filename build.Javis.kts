package com.javis.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

data class ScheduledReminder(
    val id: Int,
    val text: String,
    val triggerAtMillis: Long
)

object ReminderStore {
    private const val PREFS = "javis_reminders_prefs"
    private const val KEY_LIST = "reminders_json"

    fun scheduleExact(context: Context, text: String, triggerAtMillis: Long): Int {
        val id = ((triggerAtMillis % Int.MAX_VALUE).toInt()).let { if (it <= 0) 1001 else it }
        val list = getAll(context).filterNot { it.id == id }.toMutableList()
        list.add(ScheduledReminder(id, text, triggerAtMillis))
        saveAll(context, list)
        armAlarm(context, id, text, triggerAtMillis)
        return id
    }

    fun armAlarm(context: Context, id: Int, text: String, triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderAlarmReceiver.EXTRA_ID, id)
            putExtra(ReminderAlarmReceiver.EXTRA_TEXT, text)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            return
        }
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
    }

    fun rearmAll(context: Context) {
        val now = System.currentTimeMillis()
        val future = getAll(context).filter { it.triggerAtMillis > now }
        saveAll(context, future)
        future.forEach { armAlarm(context, it.id, it.text, it.triggerAtMillis) }
    }

    fun remove(context: Context, id: Int) {
        val list = getAll(context).filterNot { it.id == id }
        saveAll(context, list)
    }

    fun getAll(context: Context): List<ScheduledReminder> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIST, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(ScheduledReminder(o.getInt("id"), o.getString("text"), o.getLong("triggerAtMillis")))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAll(context: Context, list: List<ScheduledReminder>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("text", r.text)
                put("triggerAtMillis", r.triggerAtMillis)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
    }
}
