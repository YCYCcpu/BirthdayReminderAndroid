package com.shiguang.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_OCC_DATE = "extra_occ_date"
    const val EXTRA_DAYS_LEFT = "extra_days_left"
    const val EXTRA_NOTIFY_KEY = "extra_notify_key"

    fun rescheduleAll(context: Context) {
        val store = ReminderStore(context)
        val items = store.loadAll()
        items.forEach { scheduleForReminder(context, it) }
    }

    fun cancelForReminder(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
    }

    fun scheduleForReminder(context: Context, reminder: Reminder) {
        cancelForReminder(context, reminder.id)
        if (!reminder.enabled) return

        val nowMillis = System.currentTimeMillis()
        val snooze = reminder.snoozeUntilMillis
        if (snooze != null && snooze > nowMillis - 60_000L) {
            val trigger = maxOf(snooze, nowMillis + 2_000L)
            val occ = getNextOccurrence(reminder)
            val daysLeft = todayDate().daysUntil(occ)
            setExactAlarm(
                context,
                reminder,
                trigger,
                occ.toString(),
                daysLeft,
                "snooze:$snooze"
            )
            return
        }

        val next = findNextTrigger(reminder, nowMillis) ?: return
        setExactAlarm(
            context,
            reminder,
            next.triggerMillis,
            next.occDate.toString(),
            next.daysLeft,
            next.notifyKey
        )
    }

    private data class NextTrigger(
        val triggerMillis: Long,
        val occDate: SimpleDate,
        val daysLeft: Int,
        val notifyKey: String
    )

    private fun findNextTrigger(reminder: Reminder, nowMillis: Long): NextTrigger? {
        val today = todayDate()
        val (hour, minute) = parseHourMinute(reminder.time)
        val advList = reminder.advanceDays.distinct().sorted()
        val notified = reminder.notifiedKeys.toSet()

        // 向前检查至多 2 个周期（每年/每月），确保能覆盖未来所有提前提醒时间点
        val baseOcc = getNextOccurrence(reminder, today)
        val candidates = mutableListOf<SimpleDate>()
        candidates.add(baseOcc)
        if (reminder.repeat == "每年") {
            val base = parseSimpleDate(reminder.date)
            candidates.add(safeSimpleDate(baseOcc.year + 1, base.month, base.day))
        } else if (reminder.repeat == "每月") {
            val base = parseSimpleDate(reminder.date)
            val nextMonth = if (baseOcc.month == 12) {
                safeSimpleDate(baseOcc.year + 1, 1, base.day)
            } else {
                safeSimpleDate(baseOcc.year, baseOcc.month + 1, base.day)
            }
            candidates.add(nextMonth)
        }

        var best: NextTrigger? = null
        for (occ in candidates) {
            for (adv in advList) {
                val notifyKey = "${occ}:$adv"
                if (notifyKey in notified) continue
                val triggerDate = occ.plusDays(-adv)
                val triggerMillis = triggerDate.toCalendar(hour, minute).timeInMillis
                if (triggerMillis > nowMillis) {
                    if (best == null || triggerMillis < best.triggerMillis) {
                        best = NextTrigger(triggerMillis, occ, adv, notifyKey)
                    }
                }
            }
        }
        return best
    }

    private fun setExactAlarm(
        context: Context,
        reminder: Reminder,
        triggerMillis: Long,
        occDateStr: String,
        daysLeft: Int,
        notifyKey: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_OCC_DATE, occDateStr)
            putExtra(EXTRA_DAYS_LEFT, daysLeft)
            putExtra(EXTRA_NOTIFY_KEY, notifyKey)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminder.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
        }
    }

    fun requestCodeFor(id: String): Int = id.hashCode() and 0x7FFFFFFF
}
