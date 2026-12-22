package com.tw1st.iz_time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager

class WakeAlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WAKE_ALARM = "com.tw1st.iz_time.ACTION_WAKE_ALARM"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_WAKE_ALARM) return
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        if (alarmId == -1) return

        val alarm = WakeAlarmStorage.getAll(context).firstOrNull { it.id == alarmId } ?: return

        // Acquire brief wake lock so CPU stays awake while starting foreground alarm service
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "iztime:wake_alarm"
            )
            wl.acquire(10_000L)
        } catch (_: Throwable) {}

        // Reschedule if repeating, or mark disabled if one-shot
        if (alarm.repeatDays.isNotEmpty()) {
            WakeAlarmStorage.schedule(context, alarm)
        } else {
            WakeAlarmStorage.toggle(context, alarm.id, false)
        }

        val svc = Intent(context, WakeAlarmService::class.java).apply {
            action = WakeAlarmService.ACTION_START_ALARM
            putExtra("ALARM_ID", alarm.id)
            putExtra("LABEL", alarm.label)
            putExtra("RINGTONE_URI", alarm.ringtoneUri)
            putExtra("VIBRATE", alarm.vibrate)
            putExtra("SNOOZE_MIN", alarm.snoozeMinutes)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(svc)
        } else {
            context.startService(svc)
        }
    }
}
