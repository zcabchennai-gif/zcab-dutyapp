package com.zcab.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

/**
 * One shared alert channel for all audible Z-CAB app notifications.
 * Android notification channels are immutable after creation, so v3 intentionally
 * replaces the previous per-feature channel IDs and gives existing installs one
 * consistent sound setting.
 */
object ZCabNotificationChannels {
    const val ID = "zcab_notifications_sound_v3"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            ID,
            "Z-CAB notifications",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Consistent sound and vibration for Z-CAB duty, trip and student reminder alerts."
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 300L, 180L, 300L)
            setSound(sound, attributes)
        }
        manager.createNotificationChannel(channel)
    }
}
