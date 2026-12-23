package com.tw1st.iz_time

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {
    companion object {
        private const val CHANNEL = "com.tw1st.iz_time/native"
        private const val REQ_POST_NOTIF = 101
        private const val REQ_PICK_RINGTONE = 202
    }

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var introPlayer: MediaPlayer? = null
    private var pendingRingtoneResult: MethodChannel.Result? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyFullScreenImmersive()
        AlarmScheduler.scheduleAllTasks(this)
        WakeAlarmStorage.rescheduleAll(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullScreenImmersive()
        }
    }

    private fun applyFullScreenImmersive() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "getTasks" -> {
                    ioExecutor.execute {
                        val sorted = TaskStorage.getSortedTasks(this)
                        val mapped = sorted.map { task ->
                            val m = task.toMap().toMutableMap()
                            m["iconBase64"] = AppIconHelper.getNormalizedIconBase64(this, task.packageName, task.appName)
                            m
                        }
                        mainHandler.post { result.success(mapped) }
                    }
                }

                "addTask" -> {
                    val appName = call.argument<String>("appName") ?: ""
                    val packageName = call.argument<String>("packageName") ?: ""
                    val resetHour = call.argument<Int>("resetHour") ?: 0
                    val resetMinute = call.argument<Int>("resetMinute") ?: 0
                    if (appName.isBlank()) {
                        result.error("INVALID_ARG", "App name cannot be empty", null)
                        return@setMethodCallHandler
                    }
                    val task = TaskStorage.addTask(this, appName.trim(), packageName.trim(), resetHour, resetMinute)
                    AlarmScheduler.scheduleAlarmsForTask(this, task)
                    IzTimeWidgetProvider.refreshAllWidgets(this)
                    result.success(task.toMap())
                }

                "updateTask" -> {
                    val id = call.argument<Int>("id") ?: -1
                    val appName = call.argument<String>("appName") ?: ""
                    val packageName = call.argument<String>("packageName") ?: ""
                    val resetHour = call.argument<Int>("resetHour") ?: 0
                    val resetMinute = call.argument<Int>("resetMinute") ?: 0
                    val existing = TaskStorage.getTasks(this).firstOrNull { it.id == id }
                    if (existing == null) {
                        result.error("NOT_FOUND", "Task not found", null)
                        return@setMethodCallHandler
                    }
                    val updated = existing.copy(
                        appName = appName.trim(),
                        packageName = packageName.trim(),
                        resetHour = resetHour,
                        resetMinute = resetMinute
                    )
                    TaskStorage.updateTask(this, updated)
                    AlarmScheduler.scheduleAlarmsForTask(this, updated)
                    IzTimeWidgetProvider.refreshAllWidgets(this)
                    result.success(updated.toMap())
                }

                "toggleTask" -> {
                    val id = call.argument<Int>("id") ?: -1
                    val updated = TaskStorage.toggleTask(this, id)
                    if (updated != null) {
                        AlarmScheduler.scheduleAlarmsForTask(this, updated)
                        IzTimeWidgetProvider.refreshAllWidgets(this)
                        result.success(updated.toMap())
                    } else {
                        result.error("NOT_FOUND", "Task not found", null)
                    }
                }

                "deleteTask" -> {
                    val id = call.argument<Int>("id") ?: -1
                    TaskStorage.deleteTask(this, id)
                    AlarmScheduler.cancelAlarmsForTask(this, id)
                    IzTimeWidgetProvider.refreshAllWidgets(this)
                    result.success(true)
                }

                "refreshWidget" -> {
                    TaskStorage.checkAndResetExpiredTasks(this)
                    IzTimeWidgetProvider.refreshAllWidgets(this)
                    result.success(true)
                }

                "getInstalledApps" -> {
                    ioExecutor.execute {
                        val apps = queryInstalledApps()
                        mainHandler.post { result.success(apps) }
                    }
                }

                // --- Screen Rest Timer ---
                "startRestTimer" -> {
                    val durationMs = (call.argument<Number>("durationMs")?.toLong() ?: (60 * 60 * 1000L))
                    ScreenRestService.startTimer(this, durationMs)
                    result.success(true)
                }

                "pauseRestTimer" -> {
                    ScreenRestService.pauseTimer(this)
                    result.success(true)
                }

                "resumeRestTimer" -> {
                    ScreenRestService.resumeTimer(this)
                    result.success(true)
                }

                "cancelRestTimer" -> {
                    ScreenRestService.cancelTimer(this)
                    result.success(true)
                }

                "getRestTimerState" -> {
                    result.success(TaskStorage.getRestTimerState(this))
                }

                "previewSleepAlert" -> {
                    val i = Intent(this, ScreenRestAlertActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(i)
                    result.success(true)
                }

                // --- Settings ---
                "getSettings" -> {
                    result.success(TaskStorage.getSettings(this).toMap())
                }

                "saveSettings" -> {
                    val countdown = call.argument<Int>("alertCountdownSeconds") ?: 30
                    val extendMins = call.argument<Int>("extendMinutes") ?: 10
                    val enableDnd = call.argument<Boolean>("enableDndOnSleep") ?: true
                    val pauseMedia = call.argument<Boolean>("pauseMediaOnSleep") ?: true
                    val settings = RestSettings(countdown, extendMins, enableDnd, pauseMedia)
                    TaskStorage.saveSettings(this, settings)
                    result.success(settings.toMap())
                }

                // --- Permissions ---
                "getPermissionsStatus" -> {
                    result.success(buildPermissionsStatus())
                }

                "requestNotificationPermission" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            REQ_POST_NOTIF
                        )
                    }
                    result.success(true)
                }

                "requestExactAlarmPermission" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(intent)
                    }
                    result.success(true)
                }

                "requestOverlayPermission" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    }
                    result.success(true)
                }

                "requestDeviceAdmin" -> {
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, IzTimeDeviceAdminReceiver.getComponentName(this@MainActivity))
                        putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Allows izTIME! Screen Rest Timer to lock and turn off your screen when you fall asleep."
                        )
                    }
                    startActivity(intent)
                    result.success(true)
                }

                "requestDndAccess" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        startActivity(intent)
                    }
                    result.success(true)
                }

                "openAppSettings" -> {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    startActivity(intent)
                    result.success(true)
                }

                // --- Official Tw1sT Intro Master Audio ---
                "playIntroAudio" -> {
                    try {
                        introPlayer?.release()
                        introPlayer = MediaPlayer.create(this, R.raw.twist_intro)?.apply {
                            setOnCompletionListener { it.release() }
                            start()
                        }
                        result.success(true)
                    } catch (_: Throwable) {
                        result.success(false)
                    }
                }

                "stopIntroAudio" -> {
                    try {
                        introPlayer?.stop()
                        introPlayer?.release()
                        introPlayer = null
                    } catch (_: Throwable) {}
                    result.success(true)
                }

                // --- Share izTIME! APK ---
                "shareAppApk" -> {
                    ioExecutor.execute {
                        try {
                            val src = File(applicationInfo.sourceDir)
                            val out = File(cacheDir, "izTIME_v0.3.1.apk")
                            src.copyTo(out, overwrite = true)
                            mainHandler.post {
                                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", out)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(intent, "Share izTIME! APK"))
                                result.success(true)
                            }
                        } catch (_: Throwable) {
                            mainHandler.post { result.success(false) }
                        }
                    }
                }

                // --- Wake-Up Alarm Clock ---
                "getAlarms" -> {
                    result.success(WakeAlarmStorage.getAll(this).map { it.toMap() })
                }

                "saveAlarm" -> {
                    val id = call.argument<Int>("id") ?: 0
                    val hour = call.argument<Int>("hour") ?: 7
                    val minute = call.argument<Int>("minute") ?: 0
                    val label = call.argument<String>("label") ?: "Alarm"
                    val enabled = call.argument<Boolean>("enabled") ?: true
                    val days = (call.argument<List<Int>>("repeatDays") ?: emptyList())
                    val ringtoneUri = call.argument<String>("ringtoneUri") ?: ""
                    val ringtoneTitle = call.argument<String>("ringtoneTitle") ?: "Default Alarm"
                    val vibrate = call.argument<Boolean>("vibrate") ?: true
                    val snoozeMinutes = call.argument<Int>("snoozeMinutes") ?: 5

                    val saved = WakeAlarmStorage.upsert(
                        this,
                        WakeAlarm(
                            id = id,
                            hour = hour,
                            minute = minute,
                            label = label,
                            enabled = enabled,
                            repeatDays = days,
                            ringtoneUri = ringtoneUri,
                            ringtoneTitle = ringtoneTitle,
                            vibrate = vibrate,
                            snoozeMinutes = snoozeMinutes
                        )
                    )
                    result.success(saved.toMap())
                }

                "toggleAlarm" -> {
                    val id = call.argument<Int>("id") ?: -1
                    val enabled = call.argument<Boolean>("enabled") ?: false
                    val updated = WakeAlarmStorage.toggle(this, id, enabled)
                    result.success(updated?.toMap())
                }

                "deleteAlarm" -> {
                    val id = call.argument<Int>("id") ?: -1
                    WakeAlarmStorage.delete(this, id)
                    result.success(true)
                }

                "pickRingtone" -> {
                    val currentUri = call.argument<String>("currentUri") ?: ""
                    pendingRingtoneResult = result
                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alarm Ringtone")
                        if (currentUri.isNotBlank()) {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri))
                        }
                    }
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_PICK_RINGTONE)
                }

                else -> result.notImplemented()
            }
        }
    }

    private fun buildPermissionsStatus(): Map<String, Boolean> {
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else true

        val overlayGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else true

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val deviceAdminGranted = dpm.isAdminActive(IzTimeDeviceAdminReceiver.getComponentName(this))

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            nm.isNotificationPolicyAccessGranted
        } else true

        return mapOf(
            "notifications" to notifGranted,
            "exactAlarms" to exactAlarmGranted,
            "overlay" to overlayGranted,
            "deviceAdmin" to deviceAdminGranted,
            "dndAccess" to dndGranted
        )
    }

    private fun queryInstalledApps(): List<Map<String, String>> {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(launcherIntent, 0)
        val seen = HashSet<String>()
        val list = mutableListOf<Map<String, String>>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            val name = info.loadLabel(pm).toString()
            val iconB64 = AppIconHelper.getNormalizedIconBase64(this, pkg, name)
            list.add(
                mapOf(
                    "name" to name,
                    "packageName" to pkg,
                    "iconBase64" to iconB64
                )
            )
        }
        list.sortBy { it["name"]?.lowercase() ?: "" }
        return list
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_PICK_RINGTONE) {
            val res = pendingRingtoneResult
            pendingRingtoneResult = null
            if (resultCode == Activity.RESULT_OK && data != null) {
                @Suppress("DEPRECATION")
                val uri = data.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (uri != null) {
                    val ringtone = RingtoneManager.getRingtone(this, uri)
                    val title = try { ringtone?.getTitle(this) ?: "Custom Ringtone" } catch (_: Throwable) { "Custom Ringtone" }
                    res?.success(mapOf("uri" to uri.toString(), "title" to title))
                } else {
                    res?.success(null)
                }
            } else {
                res?.success(null)
            }
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onDestroy() {
        try { introPlayer?.release() } catch (_: Throwable) {}
        ioExecutor.shutdownNow()
        super.onDestroy()
    }
}
