package com.shiguang.reminder

import android.content.Context
import org.json.JSONArray

class ReminderStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): MutableList<Reminder> {
        val raw = prefs.getString(KEY_ITEMS, null)
        if (raw.isNullOrBlank()) {
            // 首次启动提供一条示例提醒
            val today = todayDate()
            val demo = mutableListOf(
                Reminder(
                    id = "demo-birthday-001",
                    title = "示例：张三生日",
                    category = "生日",
                    date = "1998-01-01",
                    time = "09:00",
                    repeat = "每年",
                    advanceDays = listOf(0, 3, 7),
                    note = "点击可编辑或删除，支持提前几年几月几日提醒。"
                ),
                Reminder(
                    id = "demo-event-002",
                    title = "示例：重要纪念日",
                    category = "纪念日",
                    date = String.format("%04d-05-20", today.year),
                    time = "09:00",
                    repeat = "每年",
                    advanceDays = listOf(0, 1, 7),
                    note = "记得去小米系统设置里开启自启动与省电无限制。"
                )
            )
            saveAll(demo)
            return demo
        }

        val list = mutableListOf<Reminder>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                list.add(Reminder.fromJson(arr.getJSONObject(i)))
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveAll(items: List<Reminder>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    fun findById(id: String): Reminder? = loadAll().firstOrNull { it.id == id }

    fun upsert(reminder: Reminder) {
        val list = loadAll()
        val idx = list.indexOfFirst { it.id == reminder.id }
        if (idx >= 0) {
            list[idx] = reminder
        } else {
            list.add(reminder)
        }
        saveAll(list)
    }

    fun delete(id: String) {
        val list = loadAll().filterNot { it.id == id }
        saveAll(list)
    }

    companion object {
        private const val PREFS_NAME = "shiguang_reminder_prefs"
        private const val KEY_ITEMS = "reminders_json"
    }
}
