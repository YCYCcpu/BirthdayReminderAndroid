package com.shiguang.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_ID) ?: return
        val occDateStr = intent.getStringExtra(AlarmScheduler.EXTRA_OCC_DATE) ?: todayString()
        val daysLeft = intent.getIntExtra(AlarmScheduler.EXTRA_DAYS_LEFT, 0)
        val notifyKey = intent.getStringExtra(AlarmScheduler.EXTRA_NOTIFY_KEY) ?: "$occDateStr:$daysLeft"

        val store = ReminderStore(context)
        val reminder = store.findById(reminderId) ?: return
        if (!reminder.enabled) return

        // 1. 弹出高优先级系统通知（锁屏/熄屏时配合 fullScreenIntent 唤醒）
        NotificationHelper.showReminderNotification(
            context,
            reminder,
            occDateStr,
            daysLeft,
            notifyKey,
            isTest = false
        )

        // 2. 记录本次触发 key 并立即调度下一次提醒（避免因未打开 App 而漏掉后续提醒）
        val updatedKeys = reminder.notifiedKeys.toMutableList()
        if (!notifyKey.startsWith("snooze:") && notifyKey !in updatedKeys) {
            updatedKeys.add(notifyKey)
        }
        val updated = reminder.copy(
            notifiedKeys = updatedKeys.takeLast(30),
            snoozeUntilMillis = null
        )
        store.upsert(updated)
        AlarmScheduler.scheduleForReminder(context, updated)
    }
}
