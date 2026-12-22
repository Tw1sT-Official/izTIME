package com.tw1st.iz_time

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WakeAlarmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        val label = intent.getStringExtra("LABEL")?.ifBlank { "Alarm" } ?: "Alarm"
        val snoozeMin = intent.getIntExtra("SNOOZE_MIN", 5).coerceIn(1, 30)
        val dp = resources.displayMetrics.density

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FF0A0A10"))
            val p = (28 * dp).toInt()
            setPadding(p, p, p, p)
        }

        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
        }
        root.addView(icon, LinearLayout.LayoutParams((76 * dp).toInt(), (76 * dp).toInt()))

        val brand = TextView(this).apply {
            text = "izTIME! ALARM"
            setTextColor(Color.parseColor("#FFFF1A2E"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.2f
            setPadding(0, (14 * dp).toInt(), 0, (6 * dp).toInt())
        }
        root.addView(brand)

        val timeTv = TextView(this).apply {
            text = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            setTextColor(Color.WHITE)
            textSize = 46f
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(timeTv)

        val labelTv = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#CCFFFFFF"))
            textSize = 18f
            setPadding(0, (6 * dp).toInt(), 0, (44 * dp).toInt())
        }
        root.addView(labelTv)

        val dismissBtn = Button(this).apply {
            text = "DISMISS ALARM"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFFF1A2E"))
                cornerRadius = 16 * dp
            }
            setOnClickListener {
                startService(Intent(this@WakeAlarmActivity, WakeAlarmService::class.java).apply {
                    action = WakeAlarmService.ACTION_DISMISS
                })
                finish()
            }
        }
        root.addView(
            dismissBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * dp).toInt())
        )

        val snoozeBtn = Button(this).apply {
            text = "SNOOZE ($snoozeMin MIN)"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF1A1A26"))
                cornerRadius = 16 * dp
                setStroke((1.5f * dp).toInt(), Color.parseColor("#66FF1A2E"))
            }
            setOnClickListener {
                startService(Intent(this@WakeAlarmActivity, WakeAlarmService::class.java).apply {
                    action = WakeAlarmService.ACTION_SNOOZE
                    putExtra("ALARM_ID", alarmId)
                    putExtra("SNOOZE_MIN", snoozeMin)
                })
                finish()
            }
        }
        val snoozeLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (52 * dp).toInt()
        ).apply {
            topMargin = (14 * dp).toInt()
        }
        root.addView(snoozeBtn, snoozeLp)

        setContentView(root)
    }
}
