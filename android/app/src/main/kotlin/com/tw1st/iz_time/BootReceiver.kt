package com.tw1st.iz_time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AlarmScheduler.scheduleAllTasks(context)
            WakeAlarmStorage.rescheduleAll(context)
            IzTimeWidgetProvider.refreshAllWidgets(context)
        }
    }
}
