package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object SentraNotificationHelper {
    const val CHANNEL_SOS = "sentra_sos_alerts"
    const val CHANNEL_VOICE_SERVICE = "sentra_voice_guardian"
    const val CHANNEL_CHECKIN = "sentra_safety_checkins"

    const val NOTIFICATION_ID_VOICE_SERVICE = 4001
    const val NOTIFICATION_ID_SOS_ACTIVE = 4002
    const val NOTIFICATION_ID_CHECKIN = 4003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val sosChannel = NotificationChannel(
            CHANNEL_SOS,
            "SOS Emergency Status",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Displays active emergency SOS status and quick access to 112."
            enableVibration(true)
        }

        val voiceChannel = NotificationChannel(
            CHANNEL_VOICE_SERVICE,
            "Voice SOS Guardian",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status notification while user-enabled Voice SOS listening is active."
        }

        val checkInChannel = NotificationChannel(
            CHANNEL_CHECKIN,
            "Safety Check-In Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders and alerts when a scheduled safety check-in is due or missed."
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(sosChannel, voiceChannel, checkInChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildVoiceServiceNotification(
        context: Context,
        phrase: String,
        stopPendingIntent: PendingIntent
    ): Notification {
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_VOICE_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SENTRA Voice Guard Active")
            .setContentText("Listening in foreground for: \"$phrase\"")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Listening", stopPendingIntent)
            .build()
    }

    fun postSosNotification(context: Context, incidentId: String, statusText: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SOS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SENTRA SOS Active ($incidentId)")
            .setContentText(statusText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SOS_ACTIVE, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked externally
        }
    }

    fun postCheckInNotification(context: Context, title: String, body: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            102,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_CHECKIN)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CHECKIN, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked externally
        }
    }
}
