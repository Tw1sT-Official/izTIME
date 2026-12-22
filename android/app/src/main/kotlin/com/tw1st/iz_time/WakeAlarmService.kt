package com.tw1st.iz_time

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

/**
 * Loud Wake-Up Alarm Foreground Service:
 * - Overrides Do Not Disturb (if policy access granted) and uses bypass-DND notification channel
 * - Forces STREAM_ALARM to 100% MAX volume even after Screen Rest sleep mode
 * - Loops custom ringtone (or default alarm sound) with USAGE_ALARM + strong continuous vibration
 */
class WakeAlarmService : Service() {
    companion object {
        const val CHANNEL_ID = "iztime_wake_alarm_channel"
        const val NOTIF_ID = 7701
        const val ACTION_START_ALARM = "com.tw1st.iz_time.ACTION_START_WAKE_ALARM"
        const val ACTION_DISMISS = "com.tw1st.iz_time.ACTION_DISMISS_WAKE_ALARM"
        const val ACTION_SNOOZE = "com.tw1st.iz_time.ACTION_SNOOZE_WAKE_ALARM"
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var currentAlarmId: Int = -1
    private var currentLabel: String = "Alarm"
    private var currentSnoozeMin: Int = 5

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val id = intent.getIntExtra("ALARM_ID", currentAlarmId)
                val snoozeMin = intent.getIntExtra("SNOOZE_MIN", currentSnoozeMin).coerceIn(1, 30)
                val alarm = WakeAlarmStorage.getAll(this).firstOrNull { it.id == id }
                if (alarm != null) {
                    val snoozeAt = System.currentTimeMillis() + snoozeMin * 60_000L
                    WakeAlarmStorage.schedule(this, alarm, triggerAtOverrideMs = snoozeAt)
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_ALARM -> {
                currentAlarmId = intent.getIntExtra("ALARM_ID", -1)
                currentLabel = intent.getStringExtra("LABEL")?.ifBlank { "Alarm" } ?: "Alarm"
                val ringtoneUri = intent.getStringExtra("RINGTONE_URI") ?: ""
                val vibrate = intent.getBooleanExtra("VIBRATE", true)
                currentSnoozeMin = intent.getIntExtra("SNOOZE_MIN", 5).coerceIn(1, 30)

                bypassDndAndMaxVolume()
                startForegroundWithFullScreen(currentAlarmId, currentLabel, currentSnoozeMin)
                startLoudRingtone(ringtoneUri)
                if (vibrate) startStrongVibration()

                // Launch full-screen WakeAlarmActivity immediately
                val activityIntent = Intent(this, WakeAlarmActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra("ALARM_ID", currentAlarmId)
                    putExtra("LABEL", currentLabel)
                    putExtra("SNOOZE_MIN", currentSnoozeMin)
                }
                try {
                    startActivity(activityIntent)
                } catch (_: Throwable) {}
            }
        }
        return START_STICKY
    }

    private fun bypassDndAndMaxVolume() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm.isNotificationPolicyAccessGranted) {
                if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                }
            }
        } catch (_: Throwable) {}

        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
        } catch (_: Throwable) {}
    }

    private fun startForegroundWithFullScreen(alarmId: Int, label: String, snoozeMin: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "izTIME! Wake-Up Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Loud wake-up alarms that bypass Do Not Disturb"
                setBypassDnd(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                setSound(null, null) // Sound handled directly by MediaPlayer at max volume
            }
            nm.createNotificationChannel(ch)
        }

        val fullScreenIntent = Intent(this, WakeAlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("ALARM_ID", alarmId)
            putExtra("LABEL", label)
            putExtra("SNOOZE_MIN", snoozeMin)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            7710,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getService(
            this,
            7711,
            Intent(this, WakeAlarmService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = PendingIntent.getService(
            this,
            7712,
            Intent(this, WakeAlarmService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra("ALARM_ID", alarmId)
                putExtra("SNOOZE_MIN", snoozeMin)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_iztime)
            .setLargeIcon(largeIcon)
            .setColor(0xFFFF1A2E.toInt())
            .setContentTitle("izTIME! Alarm • $label")
            .setContentText("Tap to dismiss or snooze")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(0, "Snooze ${snoozeMin}m", snoozePi)
            .addAction(0, "Dismiss", dismissPi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun startLoudRingtone(uriStr: String) {
        stopPlayer()
        val uri: Uri = if (uriStr.isNotBlank()) {
            Uri.parse(uriStr)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, uri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
        } catch (_: Throwable) {
            // Fallback to default system alarm ringtone
            try {
                val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(applicationContext, fallback)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    prepare()
                    start()
                }
            } catch (_: Throwable) {}
        }
    }

    private fun startStrongVibration() {
        val pattern = longArrayOf(0, 750, 300, 750, 300)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, 0)
                @Suppress("DEPRECATION")
                vibrator?.vibrate(
                    effect,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Throwable) {}
    }

    private fun stopPlayer() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Throwable) {}
        player = null
    }

    private fun stopAlarmAndSelf() {
        stopPlayer()
        try { vibrator?.cancel() } catch (_: Throwable) {}
        vibrator = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlayer()
        try { vibrator?.cancel() } catch (_: Throwable) {}
        super.onDestroy()
    }
}
