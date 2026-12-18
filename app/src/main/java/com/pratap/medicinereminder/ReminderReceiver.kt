package com.pratap.medicinereminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TAKEN -> {
                val requestCode = intent.getIntExtra("REQUEST_CODE", 0)
                MedicineReportStore.recordTaken(
                    context,
                    intent.getStringExtra("REPORT_ID") ?: requestCode.toString()
                )
                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(requestCode)
                cancelSnooze(context, requestCode)
                return
            }
            ACTION_SNOOZE -> {
                val requestCode = intent.getIntExtra("REQUEST_CODE", 0)
                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(requestCode)
                scheduleSnooze(context, intent, requestCode)
                return
            }
        }

        val medicineName = intent.getStringExtra("MEDICINE_NAME") ?: "औषध"
        val hour = intent.getIntExtra("HOUR", -1)
        val minute = intent.getIntExtra("MINUTE", -1)
        val requestCode = intent.getIntExtra("REQUEST_CODE", 0)
        val isSnooze = intent.getBooleanExtra("IS_SNOOZE", false)

        MedicineReportStore.captureToday(context)

        val channelId = "medicine_alarm_channel_v2"
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()

            val channel = NotificationChannel(
                channelId,
                "Medicine Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "औषधे घेण्याच्या वेळेचा अलार्म"
                setSound(alarmSound, audioAttributes)
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val takeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TAKEN
            putExtra("REQUEST_CODE", requestCode)
            putExtra("REPORT_ID", intent.getStringExtra("REPORT_ID") ?: requestCode.toString())
        }
        val takePendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            takeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("MEDICINE_NAME", medicineName)
            putExtra("HOUR", hour)
            putExtra("MINUTE", minute)
            putExtra("REQUEST_CODE", requestCode)
            putExtra("REPORT_ID", intent.getStringExtra("REPORT_ID") ?: requestCode.toString())
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("औषध घेण्याची वेळ झाली आहे!")
            .setContentText("कृपया तुमचे औषध घ्या: $medicineName")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(alarmSound)
            .setAutoCancel(true)
            .setContentIntent(takePendingIntent)
            .addAction(android.R.drawable.checkbox_on_background, "TAKEN", takePendingIntent)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "SNOOZE 10 MIN", snoozePendingIntent)
            .build()

        notificationManager.notify(requestCode, notification)

        if (!isSnooze && hour != -1 && minute != -1) {
            scheduleNextDayAlarm(context, medicineName, hour, minute, requestCode)
        }
    }

    private fun scheduleSnooze(context: Context, intent: Intent, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) return

        val snoozeCode = snoozeRequestCode(requestCode)
        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            putExtras(intent)
            action = null
            putExtra("IS_SNOOZE", true)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeCode,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + SNOOZE_DELAY_MS,
                pendingIntent
            )
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun cancelSnooze(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val snoozeIntent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(requestCode),
            snoozeIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun snoozeRequestCode(requestCode: Int) = requestCode xor 0x40000000

    private fun scheduleNextDayAlarm(
        context: Context,
        medicineName: String,
        hour: Int,
        minute: Int,
        requestCode: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val calendar = Calendar.getInstance().apply {
            add(Calendar.DATE, 1)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val nextIntent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("MEDICINE_NAME", medicineName)
            putExtra("HOUR", hour)
            putExtra("MINUTE", minute)
            putExtra("REQUEST_CODE", requestCode)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            return
        }

        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            calendar.timeInMillis,
            pendingIntent
        )
    }

    companion object {
        const val ACTION_TAKEN = "com.pratap.medicinereminder.ACTION_TAKEN"
        const val ACTION_SNOOZE = "com.pratap.medicinereminder.ACTION_SNOOZE"
        private const val SNOOZE_DELAY_MS = 10 * 60 * 1000L
    }
}
