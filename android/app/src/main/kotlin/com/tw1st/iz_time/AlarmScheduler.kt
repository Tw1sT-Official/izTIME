package com.tw1st.iz_time

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object AlarmScheduler {
    // Reminders at 3h, 2h, 1h, 30m, 10m before daily reset
    val reminderOffsetsMinutes = listOf(180, 120, 60, 30, 10)
    const val RESET_OFFSET_MINUTES = 0
    private const val WIDGET_TICK_REQUEST_CODE = 999888

    fun scheduleAlarmsForTask(context: Context, task: ResetTask) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAlarmsForTask(context, task.id)

        val now = Calendar.getInstance()
        val resetTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, task.resetHour)
            set(Calendar.MINUTE, task.resetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!resetTime.after(now)) {
            resetTime.add(Calendar.DAY_OF_YEAR, 1)
        }

        // 1. Always schedule exact daily reset trigger (offset = 0)
        scheduleSingleAlarm(context, alarmManager, task, resetTime, RESET_OFFSET_MINUTES)

        // 2. If not completed, schedule pre-reset reminders
        if (!task.isCompleted) {
            reminderOffsetsMinutes.forEach { offset ->
                scheduleSingleAlarm(context, alarmManager, task, resetTime, offset)
            }
        }
    }

    private fun scheduleSingleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        task: ResetTask,
        resetTime: Calendar,
        offsetMinutes: Int
    ) {
        val now = Calendar.getInstance()
        val alarmTime = (resetTime.clone() as Calendar).apply {
            add(Calendar.MINUTE, -offsetMinutes)
        }
        if (!alarmTime.after(now)) return

        val intent = Intent(context, ResetAlarmReceiver::class.java).apply {
            action = ResetAlarmReceiver.ACTION_TASK_ALARM
            putExtra("TASK_ID", task.id)
            putExtra("APP_NAME", task.appName)
            putExtra("OFFSET_MINUTES", offsetMinutes)
        }

        val requestCode = task.id * 1000 + offsetMinutes
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        setBestAlarm(alarmManager, alarmTime.timeInMillis, pendingIntent)
    }

    fun cancelAlarmsForTask(context: Context, taskId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        (reminderOffsetsMinutes + RESET_OFFSET_MINUTES).forEach { offset ->
            val intent = Intent(context, ResetAlarmReceiver::class.java).apply {
                action = ResetAlarmReceiver.ACTION_TASK_ALARM
            }
            val requestCode = taskId * 1000 + offset
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
    }

    fun scheduleAllTasks(context: Context) {
        TaskStorage.checkAndResetExpiredTasks(context)
        TaskStorage.getTasks(context).forEach { scheduleAlarmsForTask(context, it) }
        scheduleWidgetTick(context)
    }

    /**
     * Schedules a lightweight 15-minute widget refresh alarm so time-left pills
     * ("2h left", "30m left") stay accurate even when the app is never opened.
     */
    fun scheduleWidgetTick(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ResetAlarmReceiver::class.java).apply {
            action = ResetAlarmReceiver.ACTION_WIDGET_TICK
        }
        val pi = PendingIntent.getBroadcast(
            context,
            WIDGET_TICK_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 15 * 60 * 1000L
        setBestAlarm(alarmManager, triggerAt, pi)
    }

    private fun setBestAlarm(alarmManager: AlarmManager, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}
