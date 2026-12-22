package com.tw1st.iz_time

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class WakeAlarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String = "Alarm",
    val enabled: Boolean = true,
    val repeatDays: List<Int> = emptyList(), // 1=Mon..7=Sun (empty = once)
    val ringtoneUri: String = "",
    val ringtoneTitle: String = "Default Alarm",
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 5
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hour", hour)
        put("minute", minute)
        put("label", label)
        put("enabled", enabled)
        put("repeatDays", JSONArray(repeatDays))
        put("ringtoneUri", ringtoneUri)
        put("ringtoneTitle", ringtoneTitle)
        put("vibrate", vibrate)
        put("snoozeMinutes", snoozeMinutes)
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "hour" to hour,
        "minute" to minute,
        "label" to label,
        "enabled" to enabled,
        "repeatDays" to repeatDays,
        "ringtoneUri" to ringtoneUri,
        "ringtoneTitle" to ringtoneTitle,
        "vibrate" to vibrate,
        "snoozeMinutes" to snoozeMinutes
    )

    companion object {
        fun fromJson(obj: JSONObject): WakeAlarm {
            val days = mutableListOf<Int>()
            val arr = obj.optJSONArray("repeatDays")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    days.add(arr.optInt(i))
                }
            }
            return WakeAlarm(
                id = obj.optInt("id", 0),
                hour = obj.optInt("hour", 7),
                minute = obj.optInt("minute", 0),
                label = obj.optString("label", "Alarm"),
                enabled = obj.optBoolean("enabled", true),
                repeatDays = days,
                ringtoneUri = obj.optString("ringtoneUri", ""),
                ringtoneTitle = obj.optString("ringtoneTitle", "Default Alarm"),
                vibrate = obj.optBoolean("vibrate", true),
                snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(1, 30)
            )
        }
    }
}

object WakeAlarmStorage {
    private const val PREFS = "iztime_wake_alarms_prefs"
    private const val KEY_LIST = "wake_alarms_json"
    private const val KEY_NEXT_ID = "wake_alarm_next_id"

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(ctx: Context): List<WakeAlarm> {
        val raw = prefs(ctx).getString(KEY_LIST, "[]") ?: "[]"
        val out = mutableListOf<WakeAlarm>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                out.add(WakeAlarm.fromJson(arr.getJSONObject(i)))
            }
        } catch (_: Exception) {}
        return out.sortedWith(compareBy({ it.hour }, { it.minute }))
    }

    @Synchronized
    fun saveAll(ctx: Context, list: List<WakeAlarm>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).commit()
    }

    @Synchronized
    fun upsert(ctx: Context, alarm: WakeAlarm): WakeAlarm {
        val list = getAll(ctx).toMutableList()
        val finalAlarm = if (alarm.id <= 0) {
            val nextId = prefs(ctx).getInt(KEY_NEXT_ID, 1)
            prefs(ctx).edit().putInt(KEY_NEXT_ID, nextId + 1).commit()
            alarm.copy(id = nextId)
        } else {
            alarm
        }
        val idx = list.indexOfFirst { it.id == finalAlarm.id }
        if (idx >= 0) list[idx] = finalAlarm else list.add(finalAlarm)
        saveAll(ctx, list)
        if (finalAlarm.enabled) schedule(ctx, finalAlarm) else cancel(ctx, finalAlarm.id)
        return finalAlarm
    }

    @Synchronized
    fun toggle(ctx: Context, id: Int, enabled: Boolean): WakeAlarm? {
        val list = getAll(ctx).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = list[idx].copy(enabled = enabled)
        list[idx] = updated
        saveAll(ctx, list)
        if (enabled) schedule(ctx, updated) else cancel(ctx, id)
        return updated
    }

    @Synchronized
    fun delete(ctx: Context, id: Int) {
        val list = getAll(ctx).filterNot { it.id == id }
        saveAll(ctx, list)
        cancel(ctx, id)
    }

    fun rescheduleAll(ctx: Context) {
        getAll(ctx).filter { it.enabled }.forEach { schedule(ctx, it) }
    }

    fun schedule(ctx: Context, alarm: WakeAlarm, triggerAtOverrideMs: Long? = null) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMs = triggerAtOverrideMs ?: computeNextTriggerMs(alarm)
        val pi = buildPendingIntent(ctx, alarm)
        val showIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            ctx,
            70000 + alarm.id,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showPi), pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun cancel(ctx: Context, alarmId: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, WakeAlarmReceiver::class.java).apply {
            action = WakeAlarmReceiver.ACTION_WAKE_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            ctx,
            60000 + alarmId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildPendingIntent(ctx: Context, alarm: WakeAlarm): PendingIntent {
        val intent = Intent(ctx, WakeAlarmReceiver::class.java).apply {
            action = WakeAlarmReceiver.ACTION_WAKE_ALARM
            putExtra("ALARM_ID", alarm.id)
        }
        return PendingIntent.getBroadcast(
            ctx,
            60000 + alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun computeNextTriggerMs(alarm: WakeAlarm): Long {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.repeatDays.isEmpty()) {
            if (cal.timeInMillis <= now.timeInMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        // Find nearest matching day (1=Mon..7=Sun)
        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dow = when (candidate.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                Calendar.SUNDAY -> 7
                else -> 1
            }
            if (alarm.repeatDays.contains(dow) && candidate.timeInMillis > now.timeInMillis) {
                return candidate.timeInMillis
            }
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }
}
