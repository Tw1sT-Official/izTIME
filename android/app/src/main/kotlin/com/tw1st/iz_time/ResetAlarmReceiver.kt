package com.tw1st.iz_time

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat

class ResetAlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_TASK_ALARM = "com.tw1st.iz_time.ACTION_TASK_ALARM"
        const val ACTION_WIDGET_TICK = "com.tw1st.iz_time.ACTION_WIDGET_TICK"
        const val CHANNEL_REMINDERS = "iztime_reminders_channel"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_WIDGET_TICK -> {
                TaskStorage.checkAndResetExpiredTasks(context)
                IzTimeWidgetProvider.refreshAllWidgets(context)
                AlarmScheduler.scheduleWidgetTick(context)
            }
            ACTION_TASK_ALARM -> {
                val taskId = intent.getIntExtra("TASK_ID", -1)
                val appName = intent.getStringExtra("APP_NAME") ?: "App"
                val offsetMinutes = intent.getIntExtra("OFFSET_MINUTES", 0)
                if (taskId == -1) return

                val task = TaskStorage.getTasks(context).firstOrNull { it.id == taskId } ?: return

                if (offsetMinutes == AlarmScheduler.RESET_OFFSET_MINUTES) {
                    // Daily reset arrived: uncheck task, reschedule tomorrow, refresh widget immediately
                    val resetTask = task.copy(isCompleted = false, lastCompletedTimestamp = 0L)
                    TaskStorage.updateTask(context, resetTask)
                    AlarmScheduler.scheduleAlarmsForTask(context, resetTask)
                    IzTimeWidgetProvider.refreshAllWidgets(context)
                } else if (!task.isCompleted) {
                    val timeLeft = when {
                        offsetMinutes >= 60 -> "${offsetMinutes / 60}h"
                        else -> "${offsetMinutes}m"
                    }
                    showReminderNotification(context, taskId * 100 + offsetMinutes, appName, timeLeft)
                    IzTimeWidgetProvider.refreshAllWidgets(context)
                }
            }
        }
    }

    private fun showReminderNotification(context: Context, notifId: Int, appName: String, timeLeft: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_REMINDERS,
                "Daily Reset Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts before your tracked apps reset daily"
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

        val notif = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notif_iztime)
            .setLargeIcon(largeIcon)
            .setColor(0xFFFF1A2E.toInt())
            .setContentTitle("izTIME! • $appName")
            .setContentText("Resets in $timeLeft — don't miss your dailies!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(notifId, notif)
    }
}
