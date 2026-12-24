package com.shiguang.reminder

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class ReminderPopupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        setContentView(R.layout.activity_reminder_popup)

        val reminderId = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_ID) ?: ""
        val occDateStr = intent.getStringExtra(AlarmScheduler.EXTRA_OCC_DATE) ?: todayString()
        val daysLeft = intent.getIntExtra(AlarmScheduler.EXTRA_DAYS_LEFT, 0)
        val isTest = intent.getBooleanExtra("extra_is_test", false)

        val title = intent.getStringExtra("extra_title") ?: "未命名提醒"
        val category = intent.getStringExtra("extra_category") ?: "提醒"
        val note = intent.getStringExtra("extra_note") ?: ""
        val repeat = intent.getStringExtra("extra_repeat") ?: "不重复"
        val time = intent.getStringExtra("extra_time") ?: "09:00"
        val baseDate = intent.getStringExtra("extra_base_date") ?: occDateStr
        val isLunar = intent.getBooleanExtra("extra_is_lunar", false)
        val isLeapMonth = intent.getBooleanExtra("extra_is_leap_month", false)

        val fakeReminder = Reminder(
            id = reminderId,
            title = title,
            category = category,
            date = baseDate,
            time = time,
            repeat = repeat,
            note = note,
            isLunar = isLunar,
            isLeapMonth = isLeapMonth
        )
        val occDate = parseSimpleDate(occDateStr)

        val banner = findViewById<View>(R.id.popupBanner)
        val isToday = daysLeft == 0
        banner.setBackgroundColor(
            ContextCompat.getColor(this, if (isToday) R.color.danger else R.color.primary)
        )

        findViewById<TextView>(R.id.tvPopupBadge).text =
            "⏰ $category" + if (isTest) " · 测试提示窗" else ""

        val countdown = when {
            daysLeft == 0 -> "就是今天！"
            daysLeft > 0 -> "还有 $daysLeft 天"
            else -> "已过 ${-daysLeft} 天"
        }
        findViewById<TextView>(R.id.tvPopupCountdown).text = countdown
        findViewById<TextView>(R.id.tvPopupTitle).text = title
        val baseLabel = formatBaseDateLabel(fakeReminder)
        findViewById<TextView>(R.id.tvPopupMeta).text =
            "目标日期：${occDate.year}年${occDate.month}月${occDate.day}日 $time\n重复方式：$repeat  |  原始日期：$baseLabel"

        val tvNote = findViewById<TextView>(R.id.tvPopupNote)
        if (note.isNotBlank()) {
            tvNote.visibility = View.VISIBLE
            tvNote.text = note
        } else {
            tvNote.visibility = View.GONE
        }

        findViewById<Button>(R.id.btnPopupAck).setOnClickListener {
            finish()
        }

        val btnSnooze10 = findViewById<Button>(R.id.btnSnooze10)
        val btnSnooze60 = findViewById<Button>(R.id.btnSnooze60)
        if (isTest || reminderId.isBlank()) {
            btnSnooze10.visibility = View.GONE
            btnSnooze60.visibility = View.GONE
        } else {
            btnSnooze10.setOnClickListener { snooze(reminderId, 10) }
            btnSnooze60.setOnClickListener { snooze(reminderId, 60) }
        }

        findViewById<Button>(R.id.btnOpenMain).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    private fun snooze(reminderId: String, minutes: Int) {
        val store = ReminderStore(this)
        val reminder = store.findById(reminderId)
        if (reminder != null) {
            val target = System.currentTimeMillis() + minutes * 60_000L
            val updated = reminder.copy(snoozeUntilMillis = target)
            store.upsert(updated)
            AlarmScheduler.scheduleForReminder(this, updated)
            Toast.makeText(this, "将在 $minutes 分钟后再次提醒", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
