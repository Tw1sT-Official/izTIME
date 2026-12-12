package com.tw1st.iz_time

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class ResetTask(
    val id: Int,
    val appName: String,
    val packageName: String,
    val resetHour: Int,
    val resetMinute: Int,
    val isCompleted: Boolean = false,
    val lastCompletedTimestamp: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("appName", appName)
        put("packageName", packageName)
        put("resetHour", resetHour)
        put("resetMinute", resetMinute)
        put("isCompleted", isCompleted)
        put("lastCompletedTimestamp", lastCompletedTimestamp)
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "appName" to appName,
        "packageName" to packageName,
        "resetHour" to resetHour,
        "resetMinute" to resetMinute,
        "isCompleted" to isCompleted,
        "lastCompletedTimestamp" to lastCompletedTimestamp
    )

    companion object {
        fun fromJson(obj: JSONObject): ResetTask = ResetTask(
            id = obj.optInt("id", 0),
            appName = obj.optString("appName", ""),
            packageName = obj.optString("packageName", ""),
            resetHour = obj.optInt("resetHour", 0),
            resetMinute = obj.optInt("resetMinute", 0),
            isCompleted = obj.optBoolean("isCompleted", false),
            lastCompletedTimestamp = obj.optLong("lastCompletedTimestamp", 0L)
        )
    }
}

data class RestSettings(
    val alertCountdownSeconds: Int = 30,
    val extendMinutes: Int = 10,
    val enableDndOnSleep: Boolean = true,
    val pauseMediaOnSleep: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "alertCountdownSeconds" to alertCountdownSeconds,
        "extendMinutes" to extendMinutes,
        "enableDndOnSleep" to enableDndOnSleep,
        "pauseMediaOnSleep" to pauseMediaOnSleep
    )
}

object TaskStorage {
    private const val PREFS_NAME = "iztime_storage_prefs"
    private const val KEY_TASKS = "tasks_json"
    private const val KEY_NEXT_ID = "next_task_id"

    private const val KEY_ALERT_COUNTDOWN = "rest_alert_countdown_sec"
    private const val KEY_EXTEND_MINUTES = "rest_extend_minutes"
    private const val KEY_ENABLE_DND = "rest_enable_dnd"
    private const val KEY_PAUSE_MEDIA = "rest_pause_media"

    private const val KEY_REST_RUNNING = "rest_timer_running"
    private const val KEY_REST_PAUSED = "rest_timer_paused"
    private const val KEY_REST_TARGET_MS = "rest_timer_target_ms"
    private const val KEY_REST_TOTAL_MS = "rest_timer_total_ms"
    private const val KEY_REST_PAUSED_REMAINING_MS = "rest_timer_paused_remaining_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getTasks(context: Context): List<ResetTask> {
        val raw = prefs(context).getString(KEY_TASKS, "[]") ?: "[]"
        val list = mutableListOf<ResetTask>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                list.add(ResetTask.fromJson(arr.getJSONObject(i)))
            }
        } catch (_: Exception) {
        }
        return list
    }

    @Synchronized
    fun saveTasks(context: Context, tasks: List<ResetTask>) {
        val arr = JSONArray()
        tasks.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_TASKS, arr.toString()).commit()
    }

    @Synchronized
    fun addTask(context: Context, appName: String, packageName: String, resetHour: Int, resetMinute: Int): ResetTask {
        val p = prefs(context)
        val nextId = p.getInt(KEY_NEXT_ID, 1)
        p.edit().putInt(KEY_NEXT_ID, nextId + 1).commit()

        val task = ResetTask(
            id = nextId,
            appName = appName,
            packageName = packageName,
            resetHour = resetHour,
            resetMinute = resetMinute,
            isCompleted = false,
            lastCompletedTimestamp = 0L
        )
        val updated = getTasks(context).toMutableList()
        updated.add(task)
        saveTasks(context, updated)
        return task
    }

    @Synchronized
    fun updateTask(context: Context, updatedTask: ResetTask) {
        val list = getTasks(context).map { if (it.id == updatedTask.id) updatedTask else it }
        saveTasks(context, list)
    }

    @Synchronized
    fun toggleTask(context: Context, taskId: Int): ResetTask? {
        val list = getTasks(context).toMutableList()
        val idx = list.indexOfFirst { it.id == taskId }
        if (idx == -1) return null
        val old = list[idx]
        val nowCompleted = !old.isCompleted
        val updated = old.copy(
            isCompleted = nowCompleted,
            lastCompletedTimestamp = if (nowCompleted) System.currentTimeMillis() else 0L
        )
        list[idx] = updated
        saveTasks(context, list)
        return updated
    }

    @Synchronized
    fun deleteTask(context: Context, taskId: Int): ResetTask? {
        val list = getTasks(context).toMutableList()
        val idx = list.indexOfFirst { it.id == taskId }
        if (idx == -1) return null
        val removed = list.removeAt(idx)
        saveTasks(context, list)
        return removed
    }

    @Synchronized
    fun checkAndResetExpiredTasks(context: Context): Boolean {
        val tasks = getTasks(context)
        if (tasks.isEmpty()) return false

        var didResetAny = false
        val nowMillis = System.currentTimeMillis()
        val updatedList = tasks.map { task ->
            if (task.isCompleted) {
                val resetCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, task.resetHour)
                    set(Calendar.MINUTE, task.resetMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (resetCal.timeInMillis > nowMillis) {
                    resetCal.add(Calendar.DAY_OF_YEAR, -1)
                }
                if (task.lastCompletedTimestamp < resetCal.timeInMillis) {
                    didResetAny = true
                    task.copy(isCompleted = false, lastCompletedTimestamp = 0L)
                } else {
                    task
                }
            } else {
                task
            }
        }

        if (didResetAny) {
            saveTasks(context, updatedList)
            updatedList.forEach { AlarmScheduler.scheduleAlarmsForTask(context, it) }
        }
        return didResetAny
    }

    fun getTimeUntilResetMinutes(resetHour: Int, resetMinute: Int): Int {
        val now = Calendar.getInstance()
        val currentTotal = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val resetTotal = resetHour * 60 + resetMinute
        return if (resetTotal > currentTotal) {
            resetTotal - currentTotal
        } else {
            (24 * 60 - currentTotal) + resetTotal
        }
    }

    fun getSortedTasks(context: Context): List<ResetTask> {
        checkAndResetExpiredTasks(context)
        return getTasks(context).sortedWith(
            compareBy(
                { it.isCompleted },
                { getTimeUntilResetMinutes(it.resetHour, it.resetMinute) }
            )
        )
    }

    // --- Screen Rest Settings ---
    fun getSettings(context: Context): RestSettings {
        val p = prefs(context)
        return RestSettings(
            alertCountdownSeconds = p.getInt(KEY_ALERT_COUNTDOWN, 30).coerceIn(5, 300),
            extendMinutes = p.getInt(KEY_EXTEND_MINUTES, 10).coerceIn(1, 180),
            enableDndOnSleep = p.getBoolean(KEY_ENABLE_DND, true),
            pauseMediaOnSleep = p.getBoolean(KEY_PAUSE_MEDIA, true)
        )
    }

    fun saveSettings(context: Context, settings: RestSettings) {
        prefs(context).edit()
            .putInt(KEY_ALERT_COUNTDOWN, settings.alertCountdownSeconds.coerceIn(5, 300))
            .putInt(KEY_EXTEND_MINUTES, settings.extendMinutes.coerceIn(1, 180))
            .putBoolean(KEY_ENABLE_DND, settings.enableDndOnSleep)
            .putBoolean(KEY_PAUSE_MEDIA, settings.pauseMediaOnSleep)
            .commit()
    }

    // --- Screen Rest Active State ---
    fun saveRestTimerState(
        context: Context,
        isRunning: Boolean,
        isPaused: Boolean,
        targetEpochMs: Long,
        totalDurationMs: Long,
        pausedRemainingMs: Long
    ) {
        prefs(context).edit()
            .putBoolean(KEY_REST_RUNNING, isRunning)
            .putBoolean(KEY_REST_PAUSED, isPaused)
            .putLong(KEY_REST_TARGET_MS, targetEpochMs)
            .putLong(KEY_REST_TOTAL_MS, totalDurationMs)
            .putLong(KEY_REST_PAUSED_REMAINING_MS, pausedRemainingMs)
            .commit()
    }

    fun getRestTimerState(context: Context): Map<String, Any> {
        val p = prefs(context)
        val isRunning = p.getBoolean(KEY_REST_RUNNING, false)
        val isPaused = p.getBoolean(KEY_REST_PAUSED, false)
        val targetMs = p.getLong(KEY_REST_TARGET_MS, 0L)
        val totalMs = p.getLong(KEY_REST_TOTAL_MS, 0L)
        val pausedRem = p.getLong(KEY_REST_PAUSED_REMAINING_MS, 0L)

        val remainingMs = when {
            !isRunning -> 0L
            isPaused -> pausedRem.coerceAtLeast(0L)
            else -> (targetMs - System.currentTimeMillis()).coerceAtLeast(0L)
        }

        return mapOf(
            "isRunning" to isRunning,
            "isPaused" to isPaused,
            "targetEpochMs" to targetMs,
            "totalDurationMs" to totalMs,
            "remainingMs" to remainingMs
        )
    }

    fun clearRestTimerState(context: Context) {
        saveRestTimerState(context, false, false, 0L, 0L, 0L)
    }
}
