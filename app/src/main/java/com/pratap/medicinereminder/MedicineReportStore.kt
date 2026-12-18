package com.pratap.medicinereminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScheduledMedicine(
    val id: String,
    val name: String,
    val dose: String,
    val time: String,
    val period: String
)

data class MedicineIntake(val id: String, val takenAt: Long)

object MedicineReportStore {
    private const val MEDICINE_PREFS = "MedicinePrefs"
    private const val HISTORY_PREFS = "MedicineReportHistoryV1"
    private const val PERIOD_PREFS = "MedicinePeriods"
    private const val TAKEN_KEY = "taken_events"

    fun medicines(context: Context): List<ScheduledMedicine> {
        val medicines = context.getSharedPreferences(MEDICINE_PREFS, Context.MODE_PRIVATE)
        val periods = context.getSharedPreferences(PERIOD_PREFS, Context.MODE_PRIVATE)
        val result = ArrayList<ScheduledMedicine>()
        val count = medicines.getInt("COUNT", 0)
        for (index in 0 until count) {
            val saved = medicines.getString("ITEM_$index", null) ?: continue
            val id = medicines.getInt("CODE_$index", 0).let { if (it == 0) "legacy-$index" else it.toString() }
            val details = saved.substringBefore(" | वेळ: ")
            val name = details.substringBefore(" - ").trim()
            val dose = details.substringAfter(" - ", "").trim()
            val time = TIME_PATTERN.find(saved)?.value ?: "10:00"
            val period = periods.getString("PERIOD_$id", periodForTime(time)) ?: periodForTime(time)
            result.add(ScheduledMedicine(id, name, dose, time, period))
        }
        return result
    }

    fun captureToday(context: Context, replace: Boolean = false) {
        val history = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val key = scheduleKey(today())
        if (!replace && history.contains(key)) return

        val schedule = JSONArray()
        medicines(context).forEach { medicine ->
            schedule.put(JSONObject().apply {
                put("id", medicine.id)
                put("name", medicine.name)
                put("dose", medicine.dose)
                put("time", medicine.time)
                put("period", medicine.period)
            })
        }
        history.edit().putString(key, schedule.toString()).apply()
    }

    fun scheduleForDate(context: Context, date: String): List<ScheduledMedicine> {
        val history = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val saved = history.getString(scheduleKey(date), null) ?: return medicines(context)
        val schedule = JSONArray(saved)
        return (0 until schedule.length()).map { index ->
            val item = schedule.getJSONObject(index)
            ScheduledMedicine(
                item.getString("id"),
                item.getString("name"),
                item.optString("dose", ""),
                item.optString("time", "10:00"),
                item.optString("period", "")
            )
        }
    }

    fun recordTaken(context: Context, id: String, takenAt: Long = System.currentTimeMillis()) {
        val history = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val taken = JSONArray(history.getString(TAKEN_KEY, "[]"))
        val date = dateFor(takenAt)
        val recordKey = "$date|$id"
        val updated = JSONArray()
        var replaced = false
        for (index in 0 until taken.length()) {
            val item = taken.getJSONObject(index)
            if (item.optString("key") == recordKey) {
                updated.put(JSONObject().put("key", recordKey).put("id", id).put("takenAt", takenAt))
                replaced = true
            } else {
                updated.put(item)
            }
        }
        if (!replaced) updated.put(JSONObject().put("key", recordKey).put("id", id).put("takenAt", takenAt))
        history.edit().putString(TAKEN_KEY, updated.toString()).apply()
        captureToday(context)
    }

    fun intakeForDate(context: Context, date: String): Map<String, MedicineIntake> {
        val history = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val taken = JSONArray(history.getString(TAKEN_KEY, "[]"))
        val result = HashMap<String, MedicineIntake>()
        for (index in 0 until taken.length()) {
            val item = taken.getJSONObject(index)
            val takenAt = item.optLong("takenAt")
            if (dateFor(takenAt) == date) {
                val id = item.optString("id")
                result[id] = MedicineIntake(id, takenAt)
            }
        }
        return result
    }

    fun today(): String = dateFor(System.currentTimeMillis())

    fun dateFor(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))

    fun scheduleKey(date: String) = "schedule_$date"

    private fun periodForTime(time: String): String {
        val hour = time.substringBefore(':').toIntOrNull() ?: return "Morning"
        return when (hour) {
            in 5..11 -> "Morning"
            in 12..15 -> "Afternoon"
            in 16..19 -> "Evening"
            else -> "Night"
        }
    }

    private val TIME_PATTERN = Regex("""\b\d{1,2}:\d{2}\b""")
}
