package com.tw1st.iz_time

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat

class ScreenRestService : Service() {
    companion object {
        const val ACTION_START = "com.tw1st.iz_time.REST_START"
        const val ACTION_PAUSE = "com.tw1st.iz_time.REST_PAUSE"
        const val ACTION_RESUME = "com.tw1st.iz_time.REST_RESUME"
        const val ACTION_CANCEL = "com.tw1st.iz_time.REST_CANCEL"
        const val ACTION_EXTEND = "com.tw1st.iz_time.REST_EXTEND"
        const val EXTRA_DURATION_MS = "extra_duration_ms"

        private const val CHANNEL_REST_SERVICE = "iztime_rest_timer_silent"
        private const val NOTIF_ID = 77421

        fun startTimer(context: Context, durationMs: Long) {
            val i = Intent(context, ScreenRestService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_MS, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun pauseTimer(context: Context) {
            val i = Intent(context, ScreenRestService::class.java).apply { action = ACTION_PAUSE }
            context.startService(i)
        }

        fun resumeTimer(context: Context) {
            val i = Intent(context, ScreenRestService::class.java).apply { action = ACTION_RESUME }
            context.startService(i)
        }

        fun cancelTimer(context: Context) {
            val i = Intent(context, ScreenRestService::class.java).apply { action = ACTION_CANCEL }
            context.startService(i)
        }

        fun extendTimer(context: Context, extraMs: Long) {
            val i = Intent(context, ScreenRestService::class.java).apply {
                action = ACTION_EXTEND
                putExtra(EXTRA_DURATION_MS, extraMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var targetEpochMs: Long = 0L
    private var totalDurationMs: Long = 0L
    private var pausedRemainingMs: Long = 0L
    private var isPaused: Boolean = false
    private var isRunning: Boolean = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isRunning || isPaused) return
            val remaining = targetEpochMs - System.currentTimeMillis()
            if (remaining <= 0L) {
                // Timer expired -> launch SILENT dimmed pre-lock alert popup!
                isRunning = false
                TaskStorage.clearRestTimerState(this@ScreenRestService)
                launchSilentAlertPopup()
                stopSelfClean()
            } else {
                updateNotification(remaining)
                // Tick every second when under 2 minutes, otherwise every 15s for low battery usage
                val nextDelay = if (remaining <= 120_000L) 1000L else 15_000L
                handler.postDelayed(this, nextDelay)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureSilentChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, ACTION_EXTEND -> {
                val dur = intent.getLongExtra(EXTRA_DURATION_MS, 60 * 60 * 1000L).coerceAtLeast(1000L)
                totalDurationMs = dur
                targetEpochMs = System.currentTimeMillis() + dur
                pausedRemainingMs = 0L
                isPaused = false
                isRunning = true

                TaskStorage.saveRestTimerState(this, true, false, targetEpochMs, totalDurationMs, 0L)
                startAsForeground(dur)
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
            }
            ACTION_PAUSE -> {
                if (isRunning && !isPaused) {
                    isPaused = true
                    pausedRemainingMs = (targetEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    handler.removeCallbacks(tickRunnable)
                    TaskStorage.saveRestTimerState(this, true, true, 0L, totalDurationMs, pausedRemainingMs)
                    updateNotification(pausedRemainingMs)
                }
            }
            ACTION_RESUME -> {
                if (isRunning && isPaused && pausedRemainingMs > 0L) {
                    isPaused = false
                    targetEpochMs = System.currentTimeMillis() + pausedRemainingMs
                    pausedRemainingMs = 0L
                    TaskStorage.saveRestTimerState(this, true, false, targetEpochMs, totalDurationMs, 0L)
                    handler.removeCallbacks(tickRunnable)
                    handler.post(tickRunnable)
                }
            }
            ACTION_CANCEL -> {
                stopSelfClean()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(remainingMs: Long) {
        val notif = buildNotification(remainingMs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun ensureSilentChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_REST_SERVICE,
                "Screen Rest Timer (Silent)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent ongoing countdown for Screen Rest Timer"
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(remainingMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 301, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, ScreenRestService::class.java).apply { action = ACTION_CANCEL }
        val cancelPi = PendingIntent.getService(
            this, 302, cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeStr = formatRemaining(remainingMs)
        val statusText = if (isPaused) "Paused • $timeStr remaining" else "$timeStr until Screen Rest"

        val largeIcon = android.graphics.BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)

        return NotificationCompat.Builder(this, CHANNEL_REST_SERVICE)
            .setSmallIcon(R.drawable.ic_notif_iztime)
            .setLargeIcon(largeIcon)
            .setColor(0xFFFF1A2E.toInt())
            .setContentTitle("izTIME! Screen Rest")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(0, "Cancel", cancelPi)
            .build()
    }

    private fun updateNotification(remainingMs: Long) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(remainingMs))
    }

    private fun formatRemaining(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hrs = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hrs > 0 -> "${hrs}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    private fun launchSilentAlertPopup() {
        val alertIntent = Intent(this, ScreenRestAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
        }
        startActivity(alertIntent)
    }

    private fun stopSelfClean() {
        isRunning = false
        isPaused = false
        handler.removeCallbacks(tickRunnable)
        TaskStorage.clearRestTimerState(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }
}
