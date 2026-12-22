package com.tw1st.iz_time

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews

/**
 * Horizontal Circular-Icon Widget for izTIME!
 * Displays tracked apps as circular icons with color-coded status borders:
 *   - Crimson (#FF1A2E) / Amber (#F59E0B if <=2h): Not done
 *   - Green (#22C55E): Done
 * Auto-sorted by closest deadline first, with completed apps automatically moved to the end.
 * Tapping any circular app icon toggles it Done <-> Not Done immediately.
 */
class IzTimeCircleWidgetProvider : AppWidgetProvider() {
    companion object {
        const val ACTION_TOGGLE_CIRCLE_TASK = "com.tw1st.iz_time.ACTION_TOGGLE_CIRCLE_TASK"
        const val EXTRA_TASK_ID = "extra_circle_task_id"

        private val SLOT_IDS = intArrayOf(
            R.id.slot_0, R.id.slot_1, R.id.slot_2,
            R.id.slot_3, R.id.slot_4, R.id.slot_5
        )
        private val ICON_IDS = intArrayOf(
            R.id.slot_icon_0, R.id.slot_icon_1, R.id.slot_icon_2,
            R.id.slot_icon_3, R.id.slot_icon_4, R.id.slot_icon_5
        )
        private val LABEL_IDS = intArrayOf(
            R.id.slot_lbl_0, R.id.slot_lbl_1, R.id.slot_lbl_2,
            R.id.slot_lbl_3, R.id.slot_lbl_4, R.id.slot_lbl_5
        )

        fun refreshAllCircleWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val comp = ComponentName(context, IzTimeCircleWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(comp)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, mgr, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            // TaskStorage.getSortedTasks sorts by (isCompleted == false first, then closest deadline)
            val tasks = TaskStorage.getSortedTasks(context)
            val views = RemoteViews(context.packageName, R.layout.widget_iztime_circles)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPi = PendingIntent.getActivity(
                context,
                3100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.circle_empty_text, launchPi)

            if (tasks.isEmpty()) {
                views.setViewVisibility(R.id.circle_empty_text, View.VISIBLE)
                views.setViewVisibility(R.id.circle_row, View.GONE)
            } else {
                views.setViewVisibility(R.id.circle_empty_text, View.GONE)
                views.setViewVisibility(R.id.circle_row, View.VISIBLE)

                val visibleTasks = tasks.take(SLOT_IDS.size)
                for (i in SLOT_IDS.indices) {
                    if (i < visibleTasks.size) {
                        val task = visibleTasks[i]
                        val minsLeft = TaskStorage.getTimeUntilResetMinutes(task.resetHour, task.resetMinute)

                        val borderColor = when {
                            task.isCompleted -> Color.parseColor("#FF22C55E") // Green: Done
                            minsLeft <= 120 -> Color.parseColor("#FFF59E0B")  // Amber: Urgent
                            else -> Color.parseColor("#FFFF1A2E")             // Crimson: Pending
                        }

                        val shortLabel = when {
                            task.isCompleted -> "✓"
                            minsLeft >= 60 -> "${minsLeft / 60}h"
                            else -> "${minsLeft}m"
                        }

                        val bmp = AppIconHelper.getCircularRingBitmap(
                            context,
                            task.packageName,
                            task.appName,
                            borderColor,
                            task.isCompleted
                        )

                        views.setViewVisibility(SLOT_IDS[i], View.VISIBLE)
                        views.setImageViewBitmap(ICON_IDS[i], bmp)
                        views.setTextViewText(LABEL_IDS[i], shortLabel)
                        views.setTextColor(LABEL_IDS[i], borderColor)

                        val toggleIntent = Intent(context, IzTimeCircleWidgetProvider::class.java).apply {
                            action = ACTION_TOGGLE_CIRCLE_TASK
                            putExtra(EXTRA_TASK_ID, task.id)
                        }
                        val togglePi = PendingIntent.getBroadcast(
                            context,
                            4000 + task.id * 10 + i,
                            toggleIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(SLOT_IDS[i], togglePi)
                    } else {
                        views.setViewVisibility(SLOT_IDS[i], View.GONE)
                    }
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        AlarmScheduler.scheduleWidgetTick(context)
        refreshAllCircleWidgets(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        AlarmScheduler.scheduleWidgetTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_CIRCLE_TASK) {
            val taskId = intent.getIntExtra(EXTRA_TASK_ID, -1)
            if (taskId != -1) {
                val updated = TaskStorage.toggleTask(context, taskId)
                if (updated != null) {
                    AlarmScheduler.scheduleAlarmsForTask(context, updated)
                }
                IzTimeWidgetProvider.refreshAllWidgets(context)
            }
        }
    }
}
