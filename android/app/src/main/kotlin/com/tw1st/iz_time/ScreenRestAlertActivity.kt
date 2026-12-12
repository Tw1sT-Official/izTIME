package com.tw1st.iz_time

import android.app.Activity
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView

/**
 * Silent, darkened pre-lock alert popup for the Screen Rest Timer.
 * - Zero sound & zero vibration so a sleeping user is never woken.
 * - Darkens the screen behind the modal (dimAmount + lowered window brightness).
 * - Provides an "Extend" button (customizable duration in Settings).
 * - If not clicked before countdown ends: enables DND, pauses media, and locks the screen.
 */
class ScreenRestAlertActivity : Activity() {
    private var timer: CountDownTimer? = null
    private lateinit var countdownText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Darken screen behind modal & lower screen brightness gently so it won't wake a sleeper
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val lp = window.attributes
        lp.dimAmount = 0.88f
        lp.screenBrightness = 0.06f
        window.attributes = lp

        // Immersive full screen
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )

        setContentView(R.layout.activity_screen_rest_alert)

        val settings = TaskStorage.getSettings(this)
        countdownText = findViewById(R.id.alert_countdown_text)
        val btnExtend = findViewById<Button>(R.id.btn_extend)
        val btnSleepNow = findViewById<TextView>(R.id.btn_sleep_now)
        val btnCancel = findViewById<TextView>(R.id.btn_cancel_rest)

        // Button text strictly says "Extend" per user preference
        btnExtend.text = "Extend"

        btnExtend.setOnClickListener {
            timer?.cancel()
            val extendMs = settings.extendMinutes * 60L * 1000L
            ScreenRestService.extendTimer(this, extendMs)
            finish()
        }

        btnSleepNow.setOnClickListener {
            timer?.cancel()
            executeSleepActions(settings)
            finish()
        }

        btnCancel.setOnClickListener {
            timer?.cancel()
            TaskStorage.clearRestTimerState(this)
            finish()
        }

        val totalMs = settings.alertCountdownSeconds * 1000L
        countdownText.text = "${settings.alertCountdownSeconds}s"

        timer = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secs = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                countdownText.text = "${secs}s"
            }

            override fun onFinish() {
                countdownText.text = "0s"
                executeSleepActions(settings)
                finish()
            }
        }.start()
    }

    private fun executeSleepActions(settings: RestSettings) {
        // 1. Pause any playing media (YouTube, TikTok, Spotify, etc.)
        if (settings.pauseMediaOnSleep) {
            pauseActiveMedia()
        }

        // 2. Enable Do Not Disturb (silences calls/notifications)
        if (settings.enableDndOnSleep) {
            enableDoNotDisturb()
        }

        // 3. Lock / Turn off screen via Device Admin
        lockDeviceScreen()
    }

    private fun pauseActiveMedia() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .build()
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
            // Dispatch hardware media pause event as reinforcement
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        } catch (_: Exception) {
        }
    }

    private fun enableDoNotDisturb() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
            }
        } catch (_: Exception) {
        }
    }

    private fun lockDeviceScreen() {
        try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = IzTimeDeviceAdminReceiver.getComponentName(this)
            if (dpm.isAdminActive(admin)) {
                dpm.lockNow()
            }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }
}
