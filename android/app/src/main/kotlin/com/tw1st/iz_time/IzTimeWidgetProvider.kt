package com.tw1st.iz_time

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews

class IzTimeWidgetProvider : AppWidgetProvider() {
    companion object {
        const val ACTION_TOGGLE_TASK = "com.tw1st.iz_time.ACTION_TOGGLE_TASK"
        const val ACTION_REFRESH_WIDGET = "com.tw1st.iz_time.ACTION_REFRESH_WIDGET"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun refreshAllWidgets(context: Context) {
            IzTimeCircleWidgetProvider.refreshAllCircleWidgets(context)
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, IzTimeWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            for (appWidgetId in ids) {
                updateSingleWidget(context, appWidgetManager, appWidgetId)
            }
            appWidgetManager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val tasks = TaskStorage.getSortedTasks(context)
            val pendingCount = tasks.count { !it.isCompleted }

            val views = RemoteViews(context.packageName, R.layout.widget_iztime)

            val statusText = when {
                tasks.isEmpty() -> "• No tasks"
                pendingCount == 0 -> "• All done!"
                else -> "• $pendingCount pending"
            }
            val statusColor = if (pendingCount == 0 && tasks.isNotEmpty()) {
                Color.parseColor("#FF34C759")
            } else {
                Color.parseColor("#FF8E8E93")
            }
            views.setTextViewText(R.id.widget_status, statusText)
            views.setTextColor(R.id.widget_status, statusColor)

            // Tap header title to open izTIME! app
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPi = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, launchPi)
            views.setOnClickPendingIntent(R.id.widget_empty_view, launchPi)

            // Manual refresh button
            val refreshIntent = Intent(context, IzTimeWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1001,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            // Bind RemoteViewsService for the ListView
            val serviceIntent = Intent(context, IzTimeWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_list_view, serviceIntent)
            views.setEmptyView(R.id.widget_list_view, R.id.widget_empty_view)

            // Click template for individual rows (must be MUTABLE on API 31+ so fillInIntent carries EXTRA_TASK_ID)
            val toggleIntent = Intent(context, IzTimeWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_TASK
            }
            val mutabilityFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val togglePi = PendingIntent.getBroadcast(
                context,
                2002,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutabilityFlag
            )
            views.setPendingIntentTemplate(R.id.widget_list_view, togglePi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        AlarmScheduler.scheduleWidgetTick(context)
        refreshAllWidgets(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        AlarmScheduler.scheduleWidgetTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_TASK -> {
                val taskId = intent.getIntExtra(EXTRA_TASK_ID, -1)
                if (taskId != -1) {
                    val updated = TaskStorage.toggleTask(context, taskId)
                    if (updated != null) {
                        AlarmScheduler.scheduleAlarmsForTask(context, updated)
                    }
                    refreshAllWidgets(context)
                }
            }
            ACTION_REFRESH_WIDGET -> {
                TaskStorage.checkAndResetExpiredTasks(context)
                refreshAllWidgets(context)
            }
        }
    }
}
