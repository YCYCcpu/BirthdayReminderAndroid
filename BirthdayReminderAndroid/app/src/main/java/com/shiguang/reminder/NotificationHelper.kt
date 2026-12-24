package com.shiguang.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    const val CHANNEL_ID = "shiguang_reminder_high_v1"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttr = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "生日与日程弹窗提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "提前提醒及当天准点高优先级弹窗通知"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
                setSound(soundUri, audioAttr)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun showReminderNotification(
        context: Context,
        reminder: Reminder,
        occDateStr: String,
        daysLeft: Int,
        notifyKey: String,
        isTest: Boolean = false
    ) {
        ensureChannel(context)

        val occDate = parseSimpleDate(occDateStr)
        val anniv = getAnniversaryLabel(reminder, occDate)
        val countdown = when {
            daysLeft == 0 -> "就是今天！"
            daysLeft > 0 -> "还有 $daysLeft 天"
            else -> "已过 ${-daysLeft} 天"
        }

        val popupIntent = Intent(context, ReminderPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_REMINDER_ID, reminder.id)
            putExtra(AlarmScheduler.EXTRA_OCC_DATE, occDateStr)
            putExtra(AlarmScheduler.EXTRA_DAYS_LEFT, daysLeft)
            putExtra(AlarmScheduler.EXTRA_NOTIFY_KEY, notifyKey)
            putExtra("extra_is_test", isTest)
            putExtra("extra_title", reminder.title)
            putExtra("extra_category", reminder.category)
            putExtra("extra_note", reminder.note)
            putExtra("extra_repeat", reminder.repeat)
            putExtra("extra_time", reminder.time)
            putExtra("extra_base_date", reminder.date)
            putExtra("extra_is_lunar", reminder.isLunar)
            putExtra("extra_is_leap_month", reminder.isLeapMonth)
        }

        val reqCode = AlarmScheduler.requestCodeFor("${reminder.id}:$notifyKey")
        val fullScreenPending = PendingIntent.getActivity(
            context,
            reqCode,
            popupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentTitle = "⏰ ${reminder.title}$anniv"
        val contentText = buildString {
            append("${reminder.category} · $countdown ($occDateStr)")
            if (reminder.note.isNotBlank()) {
                append("\n${reminder.note}")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(contentTitle)
            .setContentText("$countdown · $occDateStr")
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(reqCode, notification)
    }
}
