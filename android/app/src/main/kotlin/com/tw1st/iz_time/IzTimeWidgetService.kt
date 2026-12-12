package com.tw1st.iz_time

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class IzTimeWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return IzTimeWidgetViewsFactory(applicationContext)
    }
}

class IzTimeWidgetViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var tasks: List<ResetTask> = emptyList()

    override fun onCreate() {
        tasks = TaskStorage.getSortedTasks(context)
    }

    override fun onDataSetChanged() {
        tasks = TaskStorage.getSortedTasks(context)
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        if (position < 0 || position >= tasks.size) {
            return RemoteViews(context.packageName, R.layout.widget_iztime_item)
        }
        val task = tasks[position]
        val views = RemoteViews(context.packageName, R.layout.widget_iztime_item)

        // Normalized 96x96 icon bitmap inside strictly fixed 28dp x 28dp ImageView
        val iconBmp = AppIconHelper.getNormalizedIconBitmap(context, task.packageName, task.appName)
        views.setImageViewBitmap(R.id.widget_item_icon, iconBmp)

        // Title + strikethrough when completed
        views.setTextViewText(R.id.widget_item_title, task.appName)
        if (task.isCompleted) {
            views.setTextColor(R.id.widget_item_title, Color.parseColor("#FF636366"))
            views.setInt(
                R.id.widget_item_title,
                "setPaintFlags",
                Paint.ANTI_ALIAS_FLAG or Paint.STRIKE_THRU_TEXT_FLAG
            )
        } else {
            views.setTextColor(R.id.widget_item_title, Color.parseColor("#FFFFFFFF"))
            views.setInt(R.id.widget_item_title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG)
        }

        // Urgency badge
        val minutesUntil = TaskStorage.getTimeUntilResetMinutes(task.resetHour, task.resetMinute)
        val hoursLeft = minutesUntil / 60
        val minsLeft = minutesUntil % 60

        val timeText = when {
            task.isCompleted -> "Done ✓"
            hoursLeft > 0 -> "${hoursLeft}h left"
            else -> {
                val rounded = ((minsLeft + 5) / 10) * 10
                when {
                    rounded == 60 -> "1h left"
                    rounded == 0 -> "<10m left"
                    else -> "${rounded}m left"
                }
            }
        }

        val badgeDrawable = when {
            task.isCompleted -> R.drawable.widget_badge_normal
            minutesUntil <= 60 -> R.drawable.widget_badge_red
            minutesUntil <= 180 -> R.drawable.widget_badge_amber
            else -> R.drawable.widget_badge_normal
        }
        val badgeTextColor = when {
            task.isCompleted -> Color.parseColor("#FF71717A")
            minutesUntil <= 60 -> Color.parseColor("#FFFF453A")
            minutesUntil <= 180 -> Color.parseColor("#FFFF9F0A")
            else -> Color.parseColor("#FFE4E4E7")
        }

        views.setTextViewText(R.id.widget_item_badge, timeText)
        views.setTextColor(R.id.widget_item_badge, badgeTextColor)
        views.setInt(R.id.widget_item_badge, "setBackgroundResource", badgeDrawable)

        // Row click fill-in intent
        val fillInIntent = Intent().apply {
            putExtra(IzTimeWidgetProvider.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.widget_item_root, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = tasks.getOrNull(position)?.id?.toLong() ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
