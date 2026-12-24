package com.shiguang.reminder

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String = "生日",
    val date: String, // YYYY-MM-DD（当 isLunar=true 时存农历年月日）
    val time: String = "09:00", // HH:mm
    val repeat: String = "每年", // 不重复 / 每年 / 每月
    val advanceDays: List<Int> = listOf(0, 3),
    val note: String = "",
    val enabled: Boolean = true,
    val isLunar: Boolean = false,
    val isLeapMonth: Boolean = false,
    val notifiedKeys: List<String> = emptyList(),
    val snoozeUntilMillis: Long? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("category", category)
        put("date", date)
        put("time", time)
        put("repeat", repeat)
        put("advance_days", JSONArray(advanceDays.distinct().sorted()))
        put("note", note)
        put("enabled", enabled)
        put("is_lunar", isLunar)
        put("is_leap_month", isLeapMonth)
        put("notified_keys", JSONArray(notifiedKeys.takeLast(30)))
        if (snoozeUntilMillis != null) {
            put("snooze_until_millis", snoozeUntilMillis)
        }
    }

    companion object {
        val CATEGORIES = listOf("生日", "纪念日", "重要事项", "其他")
        val REPEAT_OPTIONS = listOf("每年", "每月", "不重复")
        val ADVANCE_PRESETS = listOf(0, 1, 3, 7, 30)

        fun fromJson(obj: JSONObject): Reminder {
            val advArr = obj.optJSONArray("advance_days")
            val advList = mutableListOf<Int>()
            if (advArr != null) {
                for (i in 0 until advArr.length()) {
                    advList.add(advArr.optInt(i, 0))
                }
            }
            if (advList.isEmpty()) advList.add(0)

            val notifArr = obj.optJSONArray("notified_keys")
            val notifList = mutableListOf<String>()
            if (notifArr != null) {
                for (i in 0 until notifArr.length()) {
                    notifList.add(notifArr.optString(i))
                }
            }

            val snooze = if (obj.has("snooze_until_millis") && !obj.isNull("snooze_until_millis")) {
                obj.optLong("snooze_until_millis")
            } else null

            return Reminder(
                id = obj.optString("id", UUID.randomUUID().toString()),
                title = obj.optString("title", ""),
                category = obj.optString("category", "生日"),
                date = obj.optString("date", todayString()),
                time = obj.optString("time", "09:00"),
                repeat = obj.optString("repeat", "每年"),
                advanceDays = advList.distinct().sorted(),
                note = obj.optString("note", ""),
                enabled = obj.optBoolean("enabled", true),
                isLunar = obj.optBoolean("is_lunar", false),
                isLeapMonth = obj.optBoolean("is_leap_month", false),
                notifiedKeys = notifList,
                snoozeUntilMillis = snooze
            )
        }
    }
}

data class SimpleDate(val year: Int, val month: Int, val day: Int) {
    override fun toString(): String = String.format("%04d-%02d-%02d", year, month, day)

    fun toCalendar(hour: Int = 0, minute: Int = 0): Calendar = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    fun compareTo(other: SimpleDate): Int {
        if (year != other.year) return year - other.year
        if (month != other.month) return month - other.month
        return day - other.day
    }

    fun plusDays(days: Int): SimpleDate {
        val cal = toCalendar()
        cal.add(Calendar.DAY_OF_MONTH, days)
        return SimpleDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun daysUntil(other: SimpleDate): Int {
        val c1 = toCalendar(12, 0).timeInMillis
        val c2 = other.toCalendar(12, 0).timeInMillis
        return ((c2 - c1) / (24L * 60L * 60L * 1000L)).toInt()
    }
}

fun todayDate(): SimpleDate {
    val cal = Calendar.getInstance()
    return SimpleDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

fun todayString(): String = todayDate().toString()

fun parseSimpleDate(dateStr: String): SimpleDate {
    return try {
        val parts = dateStr.trim().split("-")
        SimpleDate(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
    } catch (_: Exception) {
        todayDate()
    }
}

fun parseHourMinute(timeStr: String): Pair<Int, Int> {
    return try {
        val parts = timeStr.trim().split(":")
        val h = parts[0].toInt().coerceIn(0, 23)
        val m = parts[1].toInt().coerceIn(0, 59)
        h to m
    } catch (_: Exception) {
        9 to 0
    }
}

fun safeSimpleDate(year: Int, month: Int, day: Int): SimpleDate {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return SimpleDate(year, month, day.coerceAtMost(maxDay))
}

/** 计算下一次发生日期（公历），兼容农历与公历。 */
fun getNextOccurrence(reminder: Reminder, today: SimpleDate = todayDate()): SimpleDate {
    val base = parseSimpleDate(reminder.date)
    if (reminder.isLunar) {
        return getNextLunarOccurrence(base, reminder.isLeapMonth, reminder.repeat, today)
    }
    return when (reminder.repeat) {
        "每年" -> {
            var cand = safeSimpleDate(today.year, base.month, base.day)
            if (cand.compareTo(today) < 0) {
                cand = safeSimpleDate(today.year + 1, base.month, base.day)
            }
            cand
        }
        "每月" -> {
            var cand = safeSimpleDate(today.year, today.month, base.day)
            if (cand.compareTo(today) < 0) {
                cand = if (today.month == 12) {
                    safeSimpleDate(today.year + 1, 1, base.day)
                } else {
                    safeSimpleDate(today.year, today.month + 1, base.day)
                }
            }
            cand
        }
        else -> base
    }
}

private fun getNextLunarOccurrence(
    base: SimpleDate,
    isLeap: Boolean,
    repeat: String,
    today: SimpleDate
): SimpleDate {
    return when (repeat) {
        "每年" -> {
            // 检查当前农历年前一年到后一年，确保跨年（如腊月/正月）不漏
            val startLunarYear = LunarCalendar.solarToLunar(today).year
            for (y in (startLunarYear - 1)..(startLunarYear + 2)) {
                val cand = LunarCalendar.lunarToSolar(LunarDate(y, base.month, base.day, isLeap))
                if (cand.compareTo(today) >= 0) {
                    return cand
                }
            }
            LunarCalendar.lunarToSolar(LunarDate(startLunarYear + 1, base.month, base.day, isLeap))
        }
        "每月" -> {
            val todayLunar = LunarCalendar.solarToLunar(today)
            var y = todayLunar.year
            var m = todayLunar.month
            for (i in 0 until 4) {
                val cand = LunarCalendar.lunarToSolar(LunarDate(y, m, base.day, false))
                if (cand.compareTo(today) >= 0) {
                    return cand
                }
                m++
                if (m > 12) {
                    m = 1
                    y++
                }
            }
            LunarCalendar.lunarToSolar(LunarDate(y, m, base.day, false))
        }
        else -> LunarCalendar.lunarToSolar(LunarDate(base.year, base.month, base.day, isLeap))
    }
}

/** 格式化显示原始日期（公历或农历）。 */
fun formatBaseDateLabel(reminder: Reminder): String {
    val base = parseSimpleDate(reminder.date)
    return if (reminder.isLunar) {
        LunarDate(base.year, base.month, base.day, reminder.isLeapMonth).toShortString()
    } else {
        base.toString()
    }
}

/** 不再追加“第几周年/几岁生日”后缀。 */
@Suppress("UNUSED_PARAMETER")
fun getAnniversaryLabel(reminder: Reminder, occDate: SimpleDate): String = ""

fun formatAdvanceDays(days: List<Int>): String {
    if (days.isEmpty()) return "当天"
    return days.distinct().sorted().joinToString("、") {
        if (it == 0) "当天" else "提前${it}天"
    }
}
