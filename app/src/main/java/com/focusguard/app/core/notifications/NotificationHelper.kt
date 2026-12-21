package com.focusguard.app.core.notifications

import android.Manifest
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
import com.focusguard.app.MainActivity
import com.focusguard.app.R

object NotificationHelper {

    const val CHANNEL_MONITOR = "focusguard_monitor"
    const val CHANNEL_REMINDERS = "focusguard_reminders"
    const val CHANNEL_EYE_CARE = "focusguard_eye_care"
    const val CHANNEL_EAR_HEALTH = "focusguard_ear_health"
    const val CHANNEL_BEDTIME = "focusguard_bedtime"

    const val EXTRA_NAV_DESTINATION = "extra_nav_destination"

    const val NOTIF_ID_MONITOR = 1001
    const val NOTIF_ID_EYE_CARE = 2001
    const val NOTIF_ID_EAR_HEALTH = 2501
    const val NOTIF_ID_BEDTIME = 3001
    const val NOTIF_ID_POMODORO = 4001

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Usage & Ear Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps FocusGuard's anti-doomscroll and headphone safety monitor active."
            setShowBadge(false)
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Study Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Exact alarms for scheduled study tasks and focus milestones."
            enableVibration(true)
        }

        val eyeCareChannel = NotificationChannel(
            CHANNEL_EYE_CARE,
            "20-20-20 Eye Care",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Doctor-recommended eye rest reminders every 20 minutes of screen time."
        }

        val earHealthChannel = NotificationChannel(
            CHANNEL_EAR_HEALTH,
            "Headphone & Ear Health",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "WHO 60/60 safe listening alerts and high-volume hearing risk warnings."
            enableVibration(true)
        }

        val bedtimeChannel = NotificationChannel(
            CHANNEL_BEDTIME,
            "Bedtime Wind-Down",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Sleep hygiene reminders and strict guard activation before bedtime."
        }

        manager.createNotificationChannels(
            listOf(monitorChannel, reminderChannel, eyeCareChannel, earHealthChannel, bedtimeChannel)
        )
    }

    fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun createOpenAppPendingIntent(
        context: Context,
        destination: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NAV_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showTaskReminderNotification(
        context: Context,
        taskId: Long,
        title: String,
        subject: String
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val body = if (subject.isNotBlank()) {
            "$subject — Time to switch back and focus."
        } else {
            "Your scheduled study reminder is due now."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Study Reminder: $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, "study", taskId.toInt()))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                (5000 + (taskId % 1000)).toInt(),
                notification
            )
        }
    }

    fun showPomodoroCompleteNotification(context: Context, completedFocus: Boolean, nextMinutes: Int) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val title = if (completedFocus) "Focus session complete!" else "Break is over"
        val body = if (completedFocus) {
            "Great work. Take a $nextMinutes-minute recharge break away from scrolling."
        } else {
            "Ready for another $nextMinutes-minute focused study block?"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, "study", NOTIF_ID_POMODORO))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_POMODORO, notification)
        }
    }

    fun showEyeCareNotification(context: Context, isMicroBreakPrompt: Boolean = true) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val body = "Look at something 20 feet away for 20 seconds to relax your eyes and prevent strain."
        val builder = NotificationCompat.Builder(context, CHANNEL_EYE_CARE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("20-20-20 Eye Break")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, "guard", NOTIF_ID_EYE_CARE))

        if (isMicroBreakPrompt) {
            builder.addAction(
                0,
                "Start 20s Break",
                createOpenAppPendingIntent(context, "home", NOTIF_ID_EYE_CARE + 1)
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EYE_CARE, builder.build())
        }
    }

    fun showEarHealthNotification(context: Context, title: String, body: String) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_EAR_HEALTH)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, "guard", NOTIF_ID_EAR_HEALTH))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EAR_HEALTH, notification)
        }
    }

    fun showBedtimeWindDownNotification(context: Context, bedtimeFormatted: String) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val body = "Your target bedtime is $bedtimeFormatted. Strict distraction guard is now active to protect melatonin & deep sleep."
        val notification = NotificationCompat.Builder(context, CHANNEL_BEDTIME)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Bedtime Wind-Down Started")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, "guard", NOTIF_ID_BEDTIME))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_BEDTIME, notification)
        }
    }

    fun buildMonitorForegroundNotification(
        context: Context,
        statusText: String
    ): android.app.Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FocusGuard Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(createOpenAppPendingIntent(context, "home", NOTIF_ID_MONITOR))
            .build()
    }
}
