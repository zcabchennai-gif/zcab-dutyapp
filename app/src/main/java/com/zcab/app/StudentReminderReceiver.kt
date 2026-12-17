package com.zcab.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Calendar

object StudentReminderScheduler {
    private const val ACTION_REMIND = "com.zcab.app.action.STUDENT_DUTY_REMINDER"
    private const val CHANNEL_ID = "zcab_student_duty_reminders"

    fun schedule(context: Context, groupKey: String, studentId: String, studentName: String, time: String) {
        val parts = time.split(":")
        if (parts.size != 2) return
        val hour = parts[0].toIntOrNull() ?: return
        val minute = parts[1].toIntOrNull() ?: return
        if (hour !in 0..23 || minute !in 0..59) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, StudentReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra("groupKey", groupKey)
            putExtra("studentId", studentId)
            putExtra("studentName", studentName)
        }
        val requestCode = (groupKey + "|" + studentId).hashCode()
        val pendingIntent = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.timeInMillis, pendingIntent)
    }

    fun cancel(context: Context, groupKey: String, studentId: String) {
        val intent = Intent(context, StudentReminderReceiver::class.java).apply {
            action = ACTION_REMIND
        }
        val requestCode = (groupKey + "|" + studentId).hashCode()
        val pendingIntent = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent)
        pendingIntent.cancel()
    }
}

class StudentReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val studentName = intent.getStringExtra("studentName") ?: "Student"
        val groupKey = intent.getStringExtra("groupKey") ?: "duty"
        val channelId = "zcab_student_duty_reminders"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                android.app.NotificationChannel(
                    channelId, "Student duty reminders",
                    android.app.NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Pickup and drop reminders for assigned students" }
            )
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Z-CAB • Student reminder")
            .setContentText("$studentName • $groupKey")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Reminder for $studentName in $groupKey. Check the pickup and drop schedule."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify((groupKey + "|" + studentName).hashCode(), notification)
        } catch (_: SecurityException) {
            // Android 13+ notification permission may be denied by the user.
        }
        val groupKeyForLookup = intent.getStringExtra("groupKey")
        val studentId = intent.getStringExtra("studentId")
        if (!groupKeyForLookup.isNullOrBlank() && !studentId.isNullOrBlank()) {
            FirebaseFirestore.getInstance().collection("dutyGroupControls").document(groupKeyForLookup)
                .collection("students").document(studentId).get()
                .addOnSuccessListener { student ->
                    val enabled = student.getBoolean("reminderEnabled") == true
                    val time = student.getString("reminderTime").orEmpty()
                    val name = student.getString("studentName") ?: studentName
                    if (enabled && time.isNotBlank()) {
                        StudentReminderScheduler.schedule(context, groupKeyForLookup, studentId, name, time)
                    }
                }
        }
    }
}
