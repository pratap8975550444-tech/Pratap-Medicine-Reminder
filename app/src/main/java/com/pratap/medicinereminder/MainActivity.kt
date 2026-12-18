package com.pratap.medicinereminder

import android.Manifest
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val periods = listOf("Morning", "Afternoon", "Evening", "Night")
    private val defaultPeriodTimes = mapOf(
        "Morning" to "08:00",
        "Afternoon" to "13:00",
        "Evening" to "18:00",
        "Night" to "22:00"
    )
    private val list = ArrayList<String>()
    private val codes = ArrayList<Int>()
    private val periodButtons = LinkedHashMap<String, Button>()
    private lateinit var medicineList: LinearLayout
    private lateinit var reportContent: TextView
    private lateinit var periodSpinner: Spinner
    private lateinit var selectedTime: TextView
    private lateinit var medicineName: EditText
    private lateinit var medicineDose: EditText
    private lateinit var noteInput: EditText
    private var hour = -1
    private var minute = -1
    private var selectedDate: LocalDate = LocalDate.now()
    private var monthlyReport = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profile = getSharedPreferences("UserProfile", Context.MODE_PRIVATE)
        supportActionBar?.title = "${profile.getString("userName", "Pratap")} (${profile.getString("userAge", "")})"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(12))
        }
        scrollView.addView(content)
        root.addView(scrollView)

        val header = TextView(this).apply {
            text = "SAGAR MEDICINE REMINDER"
            textSize = 21f
            setPadding(0, dp(8), 0, dp(12))
        }
        content.addView(header)
        content.addView(label("Medicine schedule"))

        medicineName = EditText(this).apply {
            hint = "औषधाचे नाव (Medicine name)"
            isSingleLine = true
        }
        medicineDose = EditText(this).apply {
            hint = "डोस प्रमाण (Dose)"
            isSingleLine = true
        }
        content.addView(medicineName)
        content.addView(medicineDose)

        content.addView(label("Set time for each period"))
        val periodRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        periods.chunked(2).forEach { rowPeriods ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowPeriods.forEach { period ->
                val button = Button(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    isAllCaps = false
                    setOnClickListener { editPeriodTime(period) }
                }
                periodButtons[period] = button
                row.addView(button)
            }
            periodRows.addView(row)
        }
        content.addView(periodRows)
        refreshPeriodButtons()

        content.addView(label("Medicine period"))
        periodSpinner = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                periods
            )
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val periodTime = periodTime(periods[position])
                    hour = periodTime.substringBefore(':').toInt()
                    minute = periodTime.substringAfter(':').toInt()
                    refreshSelectedTime()
                }
            }
        }
        content.addView(periodSpinner)
        selectedTime = TextView(this).apply {
            textSize = 16f
            setPadding(0, dp(8), 0, dp(4))
        }
        content.addView(selectedTime)
        val timeButton = Button(this).apply {
            text = "Choose medicine time"
            isAllCaps = false
            setOnClickListener { chooseMedicineTime() }
        }
        content.addView(timeButton)

        content.addView(label("Scheduled medicines"))
        medicineList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(medicineList)

        content.addView(label("MEDICINE REPORT"))
        val reportActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        reportActions.addView(reportButton("Daily Report") {
            monthlyReport = false
            renderReport()
        }, weightedButtonParams())
        reportActions.addView(reportButton("Monthly Report") {
            monthlyReport = true
            renderReport()
        }, weightedButtonParams())
        content.addView(reportActions)
        val dateButton = Button(this).apply {
            text = "Select date"
            isAllCaps = false
            setOnClickListener { chooseReportDate() }
        }
        content.addView(dateButton)
        reportContent = TextView(this).apply {
            textSize = 15f
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        content.addView(reportContent)

        noteInput = EditText(this).apply {
            hint = "Note"
            minLines = 2
            setText(getSharedPreferences("MedicineNotes", Context.MODE_PRIVATE).getString("note", ""))
        }
        content.addView(label("Note"))
        content.addView(noteInput)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val saveMedicineButton = Button(this).apply {
            text = "SAVE"
            isAllCaps = true
            setOnClickListener { saveMedicine() }
        }
        val saveNoteButton = Button(this).apply {
            text = "SAVE NOTE"
            isAllCaps = true
            setOnClickListener { saveNote() }
        }
        actionRow.addView(saveMedicineButton, weightedButtonParams())
        actionRow.addView(saveNoteButton, weightedButtonParams())
        root.addView(actionRow)
        setContentView(root)

        loadData()
        MedicineReportStore.captureToday(this)
        renderMedicineList()
        renderReport()
        askPerm()
    }

    private fun saveMedicine() {
        val name = medicineName.text.toString().trim()
        val dose = medicineDose.text.toString().trim()
        if (name.isEmpty() || dose.isEmpty() || hour !in 0..23 || minute !in 0..59) {
            Toast.makeText(this, "नाव, डोस आणि वेळ तिन्ही भरा", Toast.LENGTH_SHORT).show()
            return
        }
        if (!addAlarm(name, dose, hour, minute, periods[periodSpinner.selectedItemPosition])) return
        medicineName.text.clear()
        medicineDose.text.clear()
        Toast.makeText(this, "Medicine saved", Toast.LENGTH_SHORT).show()
    }

    private fun saveNote() {
        getSharedPreferences("MedicineNotes", Context.MODE_PRIVATE).edit()
            .putString("note", noteInput.text.toString())
            .apply()
        Toast.makeText(this, "Note saved", Toast.LENGTH_SHORT).show()
    }

    private fun editPeriodTime(period: String) {
        val current = periodTime(period).split(":")
        showTimePicker(current[0].toInt(), current[1].toInt()) { h, m ->
            getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE).edit()
                .putString("TIME_$period", String.format(Locale.US, "%02d:%02d", h, m))
                .apply()
            refreshPeriodButtons()
            if (periodSpinner.selectedItem?.toString() == period) {
                hour = h
                minute = m
                refreshSelectedTime()
            }
        }
    }

    private fun chooseMedicineTime() {
        val initialHour = hour.takeIf { it in 0..23 } ?: 8
        val initialMinute = minute.takeIf { it in 0..59 } ?: 0
        showTimePicker(initialHour, initialMinute) { h, m ->
            hour = h
            minute = m
            refreshSelectedTime()
        }
    }

    private fun showTimePicker(initialHour: Int, initialMinute: Int, onTime: (Int, Int) -> Unit) {
        val picker = TimePickerDialog(
            this,
            { _, h, m -> onTime(h, m) },
            initialHour,
            initialMinute,
            false
        )
        picker.setOnShowListener {
            picker.window?.setLayout(dp(310), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        picker.show()
    }

    private fun addAlarm(name: String, dose: String, h: Int, m: Int, period: String): Boolean {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            Toast.makeText(this, "Allow exact alarms, then save the medicine again", Toast.LENGTH_LONG).show()
            return false
        }

        val code = System.currentTimeMillis().toInt()
        if (!scheduleAlarm(code, name, dose, h, m)) return false
        val time = String.format(Locale.US, "%02d:%02d", h, m)
        list.add("$name - $dose | वेळ: $time")
        codes.add(code)
        getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE).edit()
            .putString("PERIOD_$code", period)
            .apply()
        saveData()
        MedicineReportStore.captureToday(this, replace = true)
        renderMedicineList()
        renderReport()
        return true
    }

    private fun scheduleAlarm(code: Int, name: String, dose: String, h: Int, m: Int): Boolean {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Toast.makeText(this, "Exact alarm permission is required", Toast.LENGTH_LONG).show()
            return false
        }
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val alarmIntent = Intent(this, ReminderReceiver::class.java).apply {
            putExtra("MEDICINE_NAME", "$name ($dose)")
            putExtra("REPORT_ID", code.toString())
            putExtra("HOUR", h)
            putExtra("MINUTE", m)
            putExtra("REQUEST_CODE", code)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            code,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            true
        } catch (error: SecurityException) {
            Toast.makeText(this, "Could not schedule alarm: ${error.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun renderMedicineList() {
        medicineList.removeAllViews()
        list.forEachIndexed { index, item ->
            val id = codes.getOrElse(index) { 0 }.let { if (it == 0) "legacy-$index" else it.toString() }
            val period = getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE)
                .getString("PERIOD_$id", null)
                ?: periodForTime(TIME_PATTERN.find(item)?.value ?: "10:00")
            val entry = TextView(this).apply {
                text = "$item\n$period — tap to edit or delete"
                textSize = 15f
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener { showMedicineOptions(index) }
            }
            medicineList.addView(entry)
        }
    }

    private fun showMedicineOptions(position: Int) {
        AlertDialog.Builder(this)
            .setTitle("Medicine")
            .setItems(arrayOf("Edit", "Delete")) { _, choice ->
                if (choice == 0) editItem(position) else deleteItem(position)
            }
            .show()
    }

    private fun editItem(position: Int) {
        val old = list.getOrElse(position) { return }
        val details = old.substringBefore(" | वेळ: ")
        val oldName = details.substringBefore(" - ")
        val oldDose = details.substringAfter(" - ", "")
        val oldTime = TIME_PATTERN.find(old)?.value ?: "10:00"
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val nameField = EditText(this).apply { setText(oldName); hint = "Medicine name" }
        val doseField = EditText(this).apply { setText(oldDose); hint = "Dose" }
        val timeField = EditText(this).apply {
            setText(oldTime)
            hint = "HH:mm"
            inputType = android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_TIME
        }
        val periodField = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                periods
            )
            val id = codes.getOrElse(position) { 0 }.let { if (it == 0) "legacy-$position" else it.toString() }
            val currentPeriod = getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE)
                .getString("PERIOD_$id", null) ?: periodForTime(oldTime)
            setSelection(periods.indexOf(currentPeriod).coerceAtLeast(0))
        }
        fields.addView(nameField)
        fields.addView(doseField)
        fields.addView(timeField)
        fields.addView(periodField)
        AlertDialog.Builder(this)
            .setTitle("Edit medicine")
            .setView(fields)
            .setPositiveButton("Save") { _, _ ->
                val name = nameField.text.toString().trim()
                val dose = doseField.text.toString().trim()
                val time = timeField.text.toString().trim()
                val match = TIME_PATTERN.matchEntire(time)
                val newHour = match?.value?.substringBefore(':')?.toIntOrNull()
                val newMinute = match?.value?.substringAfter(':')?.toIntOrNull()
                if (
                    name.isEmpty() || dose.isEmpty() ||
                    newHour == null || newHour !in 0..23 ||
                    newMinute == null || newMinute !in 0..59
                ) {
                    Toast.makeText(this, "Enter a valid medicine, dose and HH:mm time", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val code = codes.getOrElse(position) { 0 }
                if (code != 0) {
                    cancelAlarm(code)
                    if (!scheduleAlarm(code, name, dose, newHour!!, newMinute!!)) return@setPositiveButton
                }
                list[position] = "$name - $dose | वेळ: ${String.format(Locale.US, "%02d:%02d", newHour, newMinute)}"
                getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE).edit()
                    .putString("PERIOD_${if (code == 0) "legacy-$position" else code}", periods[periodField.selectedItemPosition])
                    .apply()
                saveData()
                MedicineReportStore.captureToday(this, replace = true)
                renderMedicineList()
                renderReport()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteItem(position: Int) {
        val code = codes.getOrElse(position) { 0 }
        if (code != 0) cancelAlarm(code)
        list.removeAt(position)
        codes.removeAt(position)
        saveData()
        MedicineReportStore.captureToday(this, replace = true)
        renderMedicineList()
        renderReport()
    }

    private fun cancelAlarm(code: Int) {
        val intent = Intent(this, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            code,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            (getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun saveData() {
        val editor = getSharedPreferences("MedicinePrefs", Context.MODE_PRIVATE).edit()
        editor.putInt("COUNT", list.size)
        list.indices.forEach { index ->
            editor.putString("ITEM_$index", list[index])
            editor.putInt("CODE_$index", codes.getOrElse(index) { 0 })
        }
        editor.apply()
    }

    private fun loadData() {
        val prefs = getSharedPreferences("MedicinePrefs", Context.MODE_PRIVATE)
        list.clear()
        codes.clear()
        val count = prefs.getInt("COUNT", 0)
        if (count == 0 && !prefs.getBoolean("INIT_DONE", false)) {
            val defaultMedicines = arrayOf(
                "PANGRAF - 4 mg | वेळ: 10:00",
                "MYCEPT - 360/720 mg | वेळ: 10:00",
                "OMNACORTIL - 10 mg | वेळ: 10:00",
                "VALGAN - 450 mg | वेळ: 10:00",
                "PAN - 40 mg | वेळ: 10:00",
                "PACIMOL - 500 mg | वेळ: 10:00",
                "STAMLO - 2.5 mg | वेळ: 10:00",
                "BACTRIM DS - 1 Tab | वेळ: 10:00",
                "SUPRACAL - 1 Tab | वेळ: 10:00",
                "ECOSPRIN - 1 Tab | वेळ: 22:00",
                "BECOSULE - 1 Cap | वेळ: 10:00",
                "CETOLAC - 1 Tab | वेळ: 10:00",
                "CANDID MOUTH WASH - Use | वेळ: 10:00"
            )
            defaultMedicines.forEach {
                list.add(it)
                codes.add(0)
            }
            prefs.edit().putBoolean("INIT_DONE", true).apply()
            saveData()
        } else {
            for (index in 0 until count) {
                prefs.getString("ITEM_$index", null)?.let {
                    list.add(it)
                    codes.add(prefs.getInt("CODE_$index", 0))
                }
            }
        }
    }

    private fun renderReport() {
        val dateString = selectedDate.toString()
        if (monthlyReport) {
            val month = YearMonth.from(selectedDate)
            var total = 0
            var takenCount = 0
            var pendingCount = 0
            var missedCount = 0
            val dailyLines = ArrayList<String>()
            for (day in 1..month.lengthOfMonth()) {
                val date = month.atDay(day)
                val schedule = MedicineReportStore.scheduleForDate(this, date.toString())
                val intakes = MedicineReportStore.intakeForDate(this, date.toString())
                var dayTaken = 0
                var dayPending = 0
                var dayMissed = 0
                schedule.forEach { item ->
                    total++
                    when (statusFor(date, item, intakes[item.id])) {
                        "Taken" -> { takenCount++; dayTaken++ }
                        "Missed" -> { missedCount++; dayMissed++ }
                        else -> { pendingCount++; dayPending++ }
                    }
                }
                dailyLines.add(
                    "${date.format(DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault()))}: " +
                        "$dayTaken taken, $dayPending pending, $dayMissed missed"
                )
            }
            reportContent.text =
                "Monthly Report — ${month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))}\n" +
                    "Scheduled: $total   Taken: $takenCount   Pending: $pendingCount   Missed: $missedCount\n\n" +
                    dailyLines.joinToString("\n")
        } else {
            val schedule = MedicineReportStore.scheduleForDate(this, dateString)
            val intakes = MedicineReportStore.intakeForDate(this, dateString)
            var takenCount = 0
            var pendingCount = 0
            var missedCount = 0
            val lines = schedule.map { item ->
                val intake = intakes[item.id]
                val status = statusFor(selectedDate, item, intake)
                when (status) {
                    "Taken" -> takenCount++
                    "Missed" -> missedCount++
                    else -> pendingCount++
                }
                val actualTime = intake?.takenAt?.let { formatActualTime(it) } ?: "—"
                "${item.name} (${item.dose})\nPrescribed: ${item.time}  •  Actual taken: $actualTime  •  $status"
            }
            reportContent.text =
                "Daily Report — ${selectedDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))}\n" +
                    "Scheduled: ${schedule.size}   Taken: $takenCount   Pending: $pendingCount   Missed: $missedCount\n\n" +
                    if (lines.isEmpty()) "No medicines scheduled." else lines.joinToString("\n\n")
        }
    }

    private fun statusFor(date: LocalDate, medicine: ScheduledMedicine, intake: MedicineIntake?): String {
        if (intake != null) return "Taken"
        val today = LocalDate.now()
        if (date.isBefore(today)) return "Missed"
        if (date.isAfter(today)) return "Pending"
        val parts = medicine.time.split(":")
        val scheduledMinute = parts.getOrNull(0)?.toIntOrNull()?.times(60)
            ?.plus(parts.getOrNull(1)?.toIntOrNull() ?: 0) ?: 0
        val now = Calendar.getInstance()
        return if (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE) > scheduledMinute) "Missed" else "Pending"
    }

    private fun chooseReportDate() {
        val initial = selectedDate
        DatePickerDialog(
            this,
            { _, year, month, day ->
                selectedDate = LocalDate.of(year, month + 1, day)
                renderReport()
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).show()
    }

    private fun periodTime(period: String): String {
        val saved = getSharedPreferences("MedicinePeriods", Context.MODE_PRIVATE).getString("TIME_$period", null)
        return saved ?: defaultPeriodTimes.getValue(period)
    }

    private fun refreshPeriodButtons() {
        periodButtons.forEach { (period, button) ->
            button.text = "$period\n${periodTime(period)}"
        }
    }

    private fun refreshSelectedTime() {
        selectedTime.text = String.format(Locale.getDefault(), "Selected time: %02d:%02d", hour, minute)
    }

    private fun periodForTime(time: String): String {
        val timeHour = time.substringBefore(':').toIntOrNull() ?: 8
        return when (timeHour) {
            in 5..11 -> "Morning"
            in 12..15 -> "Afternoon"
            in 16..19 -> "Evening"
            else -> "Night"
        }
    }

    private fun reportButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 17f
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun weightedButtonParams() =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun formatActualTime(timestamp: Long): String =
        java.text.SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(java.util.Date(timestamp))

    private fun askPerm() {
        if (Build.VERSION.SDK_INT >= 33) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(permission), 101)
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val TIME_PATTERN = Regex("""\d{1,2}:\d{2}""")
    }
}
