package com.shiguang.reminder

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.NumberPicker
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var store: ReminderStore
    private lateinit var adapter: ReminderAdapter
    private lateinit var tvSummary: TextView

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "请允许通知权限，否则无法弹出提醒", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = ReminderStore(this)
        NotificationHelper.ensureChannel(this)
        requestNotificationPermissionIfNeeded()

        tvSummary = findViewById(R.id.tvSummary)
        val recycler = findViewById<RecyclerView>(R.id.recyclerView)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = ReminderAdapter(
            onClick = { showEditDialog(it) },
            onToggle = { item, enabled ->
                val updated = item.copy(enabled = enabled)
                store.upsert(updated)
                AlarmScheduler.scheduleForReminder(this, updated)
                refreshList()
            }
        )
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnAdd).setOnClickListener { showEditDialog(null) }
        findViewById<Button>(R.id.btnTestPopup).setOnClickListener { sendTestPopup() }
        findViewById<Button>(R.id.btnXiaomiGuide).setOnClickListener { showXiaomiPermissionGuide() }

        refreshList()
        AlarmScheduler.rescheduleAll(this)
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun refreshList() {
        val list = store.loadAll()
        adapter.submitList(list)

        val today = todayDate()
        var todayCount = 0
        var soonCount = 0
        for (it in list) {
            if (!it.enabled) continue
            val days = today.daysUntil(getNextOccurrence(it, today))
            if (days == 0) {
                todayCount++
                soonCount++
            } else if (days in 1..7) {
                soonCount++
            }
        }
        tvSummary.text = "共 ${list.size} 条 · 7天内 $soonCount 条 · 今天 $todayCount 条"
    }

    private fun sendTestPopup() {
        val today = todayDate()
        val demo = Reminder(
            id = "test-popup",
            title = "张三的生日（测试）",
            category = "生日",
            date = String.format("%04d-%02d-%02d", today.year - 25, today.month, today.day),
            time = "09:00",
            repeat = "每年",
            note = "记得提前订蛋糕和发祝福！这是小米手机提示窗测试。"
        )
        NotificationHelper.showReminderNotification(
            this, demo, today.toString(), 0, "test:${System.currentTimeMillis()}", isTest = true
        )
        val popupIntent = Intent(this, ReminderPopupActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_REMINDER_ID, demo.id)
            putExtra(AlarmScheduler.EXTRA_OCC_DATE, today.toString())
            putExtra(AlarmScheduler.EXTRA_DAYS_LEFT, 0)
            putExtra("extra_is_test", true)
            putExtra("extra_title", demo.title)
            putExtra("extra_category", demo.category)
            putExtra("extra_note", demo.note)
            putExtra("extra_repeat", demo.repeat)
            putExtra("extra_time", demo.time)
            putExtra("extra_base_date", demo.date)
            putExtra("extra_is_lunar", demo.isLunar)
            putExtra("extra_is_leap_month", demo.isLeapMonth)
        }
        startActivity(popupIntent)
    }

    private fun showXiaomiPermissionGuide() {
        val msg = """
            为确保小米澎湃 OS / MIUI 在锁屏、杀后台时也能准时弹窗，请按下面 4 步开启权限：

            1. 【通知管理】：开启允许通知、悬浮通知、锁屏通知
            2. 【自启动】：在应用信息里打开「自启动」
            3. 【省电策略】：改为「无限制」
            4. 【其他权限】：打开「锁屏显示」和「后台弹出界面」

            点击“去设置”可直接打开本应用的系统设置页。
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("小米手机防杀后台设置")
            .setMessage(msg)
            .setNegativeButton("知道了", null)
            .setPositiveButton("去设置") { _, _ ->
                try {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(this, "请在系统设置 → 应用管理中找到「时光提醒」", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun showLunarPickerDialog(
        current: SimpleDate,
        onSelected: (SimpleDate) -> Unit
    ) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_lunar_picker, null)
        val npYear = view.findViewById<NumberPicker>(R.id.npLunarYear)
        val npMonth = view.findViewById<NumberPicker>(R.id.npLunarMonth)
        val npDay = view.findViewById<NumberPicker>(R.id.npLunarDay)

        val monthLabels = Array(12) { LunarCalendar.monthName(it + 1) }
        val dayLabels = Array(30) { LunarCalendar.dayName(it + 1) }

        npYear.minValue = 1900
        npYear.maxValue = 2100
        npYear.value = current.year.coerceIn(1900, 2100)
        npYear.wrapSelectorWheel = false

        npMonth.minValue = 1
        npMonth.maxValue = 12
        npMonth.displayedValues = monthLabels
        npMonth.value = current.month.coerceIn(1, 12)

        npDay.minValue = 1
        npDay.maxValue = 30
        npDay.displayedValues = dayLabels
        npDay.value = current.day.coerceIn(1, 30)

        AlertDialog.Builder(this)
            .setTitle("选择农历日期")
            .setView(view)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ ->
                onSelected(SimpleDate(npYear.value, npMonth.value, npDay.value))
            }
            .show()
    }

    private fun showEditDialog(existing: Reminder?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_reminder, null)
        val etTitle = view.findViewById<EditText>(R.id.etTitle)
        val spCategory = view.findViewById<Spinner>(R.id.spCategory)
        val rgCalendarType = view.findViewById<RadioGroup>(R.id.rgCalendarType)
        val rbSolar = view.findViewById<RadioButton>(R.id.rbSolar)
        val rbLunar = view.findViewById<RadioButton>(R.id.rbLunar)
        val cbLeapMonth = view.findViewById<CheckBox>(R.id.cbLeapMonth)
        val btnPickDate = view.findViewById<Button>(R.id.btnPickDate)
        val btnPickTime = view.findViewById<Button>(R.id.btnPickTime)
        val tvDatePreview = view.findViewById<TextView>(R.id.tvDatePreview)
        val spRepeat = view.findViewById<Spinner>(R.id.spRepeat)
        val cbAdv0 = view.findViewById<CheckBox>(R.id.cbAdv0)
        val cbAdv1 = view.findViewById<CheckBox>(R.id.cbAdv1)
        val cbAdv3 = view.findViewById<CheckBox>(R.id.cbAdv3)
        val cbAdv7 = view.findViewById<CheckBox>(R.id.cbAdv7)
        val cbAdv30 = view.findViewById<CheckBox>(R.id.cbAdv30)
        val etCustomAdv = view.findViewById<EditText>(R.id.etCustomAdv)
        val etNote = view.findViewById<EditText>(R.id.etNote)

        spCategory.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Reminder.CATEGORIES
        )
        spRepeat.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Reminder.REPEAT_OPTIONS
        )

        var selectedDate = if (existing != null) parseSimpleDate(existing.date) else todayDate()
        var isLunar = existing?.isLunar ?: false
        var isLeapMonth = existing?.isLeapMonth ?: false
        var (selHour, selMin) = if (existing != null) parseHourMinute(existing.time) else (9 to 0)

        fun updateDateUi() {
            cbLeapMonth.visibility = if (isLunar) View.VISIBLE else View.GONE
            cbLeapMonth.isChecked = isLeapMonth
            if (isLunar) {
                val lunar = LunarDate(selectedDate.year, selectedDate.month, selectedDate.day, isLeapMonth)
                btnPickDate.text = lunar.toDisplayString()
                val solar = LunarCalendar.lunarToSolar(lunar)
                tvDatePreview.text = "对应公历：$solar"
            } else {
                btnPickDate.text = selectedDate.toString()
                val lunar = LunarCalendar.solarToLunar(selectedDate)
                tvDatePreview.text = "对应${lunar.toDisplayString()}"
            }
        }

        fun updateTimeBtn() {
            btnPickTime.text = String.format("%02d:%02d", selHour, selMin)
        }

        if (existing != null) {
            etTitle.setText(existing.title)
            val catIdx = Reminder.CATEGORIES.indexOf(existing.category).coerceAtLeast(0)
            spCategory.setSelection(catIdx)
            val repIdx = Reminder.REPEAT_OPTIONS.indexOf(existing.repeat).coerceAtLeast(0)
            spRepeat.setSelection(repIdx)
            etNote.setText(existing.note)

            if (isLunar) rbLunar.isChecked = true else rbSolar.isChecked = true

            cbAdv0.isChecked = 0 in existing.advanceDays
            cbAdv1.isChecked = 1 in existing.advanceDays
            cbAdv3.isChecked = 3 in existing.advanceDays
            cbAdv7.isChecked = 7 in existing.advanceDays
            cbAdv30.isChecked = 30 in existing.advanceDays

            val custom = existing.advanceDays.filterNot { it in Reminder.ADVANCE_PRESETS }
            etCustomAdv.setText(custom.joinToString(","))
        }

        updateDateUi()
        updateTimeBtn()

        rgCalendarType.setOnCheckedChangeListener { _, checkedId ->
            val wantLunar = checkedId == R.id.rbLunar
            if (wantLunar != isLunar) {
                if (wantLunar) {
                    val converted = LunarCalendar.solarToLunar(selectedDate)
                    selectedDate = SimpleDate(converted.year, converted.month, converted.day)
                    isLeapMonth = converted.isLeap
                } else {
                    val converted = LunarCalendar.lunarToSolar(
                        LunarDate(selectedDate.year, selectedDate.month, selectedDate.day, isLeapMonth)
                    )
                    selectedDate = converted
                    isLeapMonth = false
                }
                isLunar = wantLunar
                updateDateUi()
            }
        }

        cbLeapMonth.setOnCheckedChangeListener { _, checked ->
            isLeapMonth = checked
            updateDateUi()
        }

        btnPickDate.setOnClickListener {
            if (isLunar) {
                showLunarPickerDialog(selectedDate) { chosen ->
                    selectedDate = chosen
                    updateDateUi()
                }
            } else {
                DatePickerDialog(
                    this,
                    { _, y, m, d ->
                        selectedDate = SimpleDate(y, m + 1, d)
                        updateDateUi()
                    },
                    selectedDate.year, selectedDate.month - 1, selectedDate.day
                ).show()
            }
        }

        btnPickTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, h, m ->
                    selHour = h
                    selMin = m
                    updateTimeBtn()
                },
                selHour, selMin, true
            ).show()
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "新增提醒" else "编辑提醒")
            .setView(view)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(this, "请输入事件或姓名标题", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val advList = mutableListOf<Int>()
                if (cbAdv0.isChecked) advList.add(0)
                if (cbAdv1.isChecked) advList.add(1)
                if (cbAdv3.isChecked) advList.add(3)
                if (cbAdv7.isChecked) advList.add(7)
                if (cbAdv30.isChecked) advList.add(30)

                val customRaw = etCustomAdv.text.toString().replace("，", ",").trim()
                if (customRaw.isNotEmpty()) {
                    customRaw.split(",").forEach { part ->
                        val n = part.trim().toIntOrNull()
                        if (n != null && n >= 0) advList.add(n)
                    }
                }
                if (advList.isEmpty()) advList.add(0)

                val saved = Reminder(
                    id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                    title = title,
                    category = spCategory.selectedItem.toString(),
                    date = selectedDate.toString(),
                    time = String.format("%02d:%02d", selHour, selMin),
                    repeat = spRepeat.selectedItem.toString(),
                    advanceDays = advList.distinct().sorted(),
                    note = etNote.text.toString().trim(),
                    enabled = existing?.enabled ?: true,
                    isLunar = isLunar,
                    isLeapMonth = isLunar && isLeapMonth,
                    notifiedKeys = emptyList(),
                    snoozeUntilMillis = null
                )
                store.upsert(saved)
                AlarmScheduler.scheduleForReminder(this, saved)
                refreshList()
                Toast.makeText(this, "已保存并设置闹钟提醒", Toast.LENGTH_SHORT).show()
            }

        if (existing != null) {
            builder.setNeutralButton("删除") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("确认删除")
                    .setMessage("确定要删除“${existing.title}”吗？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除") { _, _ ->
                        AlarmScheduler.cancelForReminder(this, existing.id)
                        store.delete(existing.id)
                        refreshList()
                    }
                    .show()
            }
        }

        builder.show()
    }
}
