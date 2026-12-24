package com.shiguang.reminder

import java.util.Calendar

/**
 * 公历 <-> 农历转换工具（支持 1900-01-31 至 2100-12-31，零第三方依赖）。
 */
data class LunarDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..30
    val isLeap: Boolean = false
) {
    fun toDisplayString(): String {
        val leapStr = if (isLeap) "闰" else ""
        return "农历 ${year}年$leapStr${LunarCalendar.monthName(month)}${LunarCalendar.dayName(day)}"
    }

    fun toShortString(): String {
        val leapStr = if (isLeap) "闰" else ""
        return "农历 $leapStr${LunarCalendar.monthName(month)}${LunarCalendar.dayName(day)}"
    }
}

object LunarCalendar {

    // 1900 - 2100 农历编码表（共 201 项）
    private val LUNAR_INFO = intArrayOf(
        0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2,
        0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977,
        0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970,
        0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950,
        0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557,
        0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5b0, 0x14573, 0x052b0, 0x0a9a8, 0x0e950, 0x06aa0,
        0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0,
        0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b6a0, 0x195a6,
        0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570,
        0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x05ac0, 0x0ab60, 0x096d5, 0x092e0,
        0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5,
        0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930,
        0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530,
        0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45,
        0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0,
        0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0,
        0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4,
        0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0,
        0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160,
        0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252,
        0x0d520
    )

    private val MONTH_NAMES = arrayOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月"
    )

    private val DAY_NAMES = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )

    fun monthName(month: Int): String = MONTH_NAMES[(month - 1).coerceIn(0, 11)]
    fun dayName(day: Int): String = DAY_NAMES[(day - 1).coerceIn(0, 29)]

    /** 农历某年总天数 */
    fun lunarYearDays(y: Int): Int {
        val info = LUNAR_INFO[(y - 1900).coerceIn(0, LUNAR_INFO.lastIndex)]
        var sum = 348
        var i = 0x8000
        while (i > 0x8) {
            if ((info and i) != 0) sum += 1
            i = i shr 1
        }
        return sum + leapDays(y)
    }

    /** 农历某年闰月月份（0 表示无闰月） */
    fun leapMonth(y: Int): Int {
        val info = LUNAR_INFO[(y - 1900).coerceIn(0, LUNAR_INFO.lastIndex)]
        return info and 0xF
    }

    /** 农历某年闰月天数（0 表示无闰月） */
    fun leapDays(y: Int): Int {
        if (leapMonth(y) == 0) return 0
        val info = LUNAR_INFO[(y - 1900).coerceIn(0, LUNAR_INFO.lastIndex)]
        return if ((info and 0x10000) != 0) 30 else 29
    }

    /** 农历某年某月天数（非闰月） */
    fun monthDays(y: Int, m: Int): Int {
        val info = LUNAR_INFO[(y - 1900).coerceIn(0, LUNAR_INFO.lastIndex)]
        return if ((info and (0x10000 shr m)) != 0) 30 else 29
    }

    /** 公历转农历 */
    fun solarToLunar(solar: SimpleDate): LunarDate {
        val baseCal = Calendar.getInstance().apply {
            set(1900, Calendar.JANUARY, 31, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = solar.toCalendar(12, 0)
        var offset = ((targetCal.timeInMillis - baseCal.timeInMillis) / (24L * 60L * 60L * 1000L)).toInt()
        if (offset < 0) return LunarDate(1900, 1, 1, false)

        var lunarYear = 1900
        var temp = 0
        while (lunarYear < 2101 && offset > 0) {
            temp = lunarYearDays(lunarYear)
            if (offset < temp) break
            offset -= temp
            lunarYear++
        }

        val leap = leapMonth(lunarYear)
        var isLeap = false
        var lunarMonth = 1
        while (lunarMonth <= 12) {
            temp = if (leap > 0 && lunarMonth == leap + 1 && !isLeap) {
                lunarMonth--
                isLeap = true
                leapDays(lunarYear)
            } else {
                monthDays(lunarYear, lunarMonth)
            }
            if (offset < temp) break
            offset -= temp
            if (isLeap && lunarMonth == leap) isLeap = false
            lunarMonth++
        }

        val lunarDay = offset + 1
        return LunarDate(lunarYear, lunarMonth, lunarDay, isLeap)
    }

    /** 农历转公历（如果当月天数小于 day，自动回退到月底；如果该年无指定闰月，则转为平月） */
    fun lunarToSolar(lunar: LunarDate): SimpleDate {
        val y = lunar.year.coerceIn(1900, 2100)
        val m = lunar.month.coerceIn(1, 12)
        val leap = leapMonth(y)
        val useLeap = lunar.isLeap && leap == m

        var offset = 0
        for (yr in 1900 until y) {
            offset += lunarYearDays(yr)
        }

        for (mo in 1 until m) {
            offset += monthDays(y, mo)
            if (leap == mo) offset += leapDays(y)
        }

        if (useLeap) {
            offset += monthDays(y, m)
        }

        val maxDay = if (useLeap) leapDays(y) else monthDays(y, m)
        val safeDay = lunar.day.coerceIn(1, maxDay)
        offset += (safeDay - 1)

        val cal = Calendar.getInstance().apply {
            set(1900, Calendar.JANUARY, 31, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, offset)
        }
        return SimpleDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
