package com.focusguard.app.core.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.focusguard.app.MainActivity
import com.focusguard.app.R

object NotificationHelper {

    // Consolidated high-priority heads-up channel for all user-facing alerts
    const val CHANNEL_ALERTS_HIGH = "focus_alerts_high"
    // Silent ongoing channel strictly for the persistent ForegroundService notification
    const val CHANNEL_MONITOR_ONGOING = "focus_monitor_ongoing"

    const val EXTRA_NAV_DESTINATION = "extra_nav_destination"

    const val NOTIF_ID_MONITOR = 1001
    const val NOTIF_ID_EYE_CARE = 2001
    const val NOTIF_ID_EAR_HEALTH = 2501
    const val NOTIF_ID_BEDTIME = 3001
    const val NOTIF_ID_POMODORO = 4001
    const val NOTIF_ID_SCROLL_ALERT = 4501
    const val NOTIF_ID_DAILY_DIGEST = 4601
    const val NOTIF_ID_TEST = 9001

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS_HIGH,
            "FocusGuard Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Heads-up alerts for study reminders, scroll limits, 20-20-20 eye breaks, and ear health warnings."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
            enableLights(true)
            setSound(defaultSound, audioAttrs)
            setShowBadge(true)
        }

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR_ONGOING,
            "FocusGuard Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Silent persistent status for the background usage & ear health monitor."
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        manager.createNotificationChannels(listOf(alertsChannel, monitorChannel))
    }

    fun canPostNotifications(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeGranted) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun createOpenAppPendingIntent(
        context: Context,
        destination: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NAV_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postHighPriorityAlert(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        destination: String,
        category: String = NotificationCompat.CATEGORY_REMINDER,
        actionLabel: String? = null
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS_HIGH)
            .setSmallIcon(R.drawable.ic_notification_status)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(category)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent(context, destination, notificationId))

        if (actionLabel != null) {
            builder.addAction(
                0,
                actionLabel,
                createOpenAppPendingIntent(context, destination, notificationId + 1)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked between check and notify call
        }
    }

    fun showTaskReminderNotification(
        context: Context,
        taskId: Long,
        title: String,
        subject: String
    ) {
        val body = if (subject.isNotBlank()) {
            "$subject — Time to switch back and focus."
        } else {
            "Your scheduled study reminder is due now."
        }
        postHighPriorityAlert(
            context = context,
            notificationId = (5000 + (kotlin.math.abs(taskId) % 1000)).toInt(),
            title = "Study Reminder: $title",
            body = body,
            destination = "study",
            category = NotificationCompat.CATEGORY_REMINDER,
            actionLabel = "Open Study"
        )
    }

    fun showScrollWarningNotification(context: Context, appName: String, elapsedMinutes: Int) {
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_SCROLL_ALERT,
            title = "Scroll Limit: ${elapsedMinutes}m on $appName",
            body = "Time to pause and return to your study focus.",
            destination = "study",
            category = NotificationCompat.CATEGORY_ALARM,
            actionLabel = "Study Now"
        )
    }

    fun showDailyDigestNotification(context: Context, title: String, body: String) {
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_DAILY_DIGEST,
            title = title,
            body = body,
            destination = "insights",
            category = NotificationCompat.CATEGORY_STATUS,
            actionLabel = "View Insights"
        )
    }

    fun showPomodoroCompleteNotification(context: Context, completedFocus: Boolean, nextMinutes: Int) {
        val title = if (completedFocus) "Focus session complete!" else "Break is over"
        val body = if (completedFocus) {
            "Great work. Take a $nextMinutes-minute recharge break away from scrolling."
        } else {
            "Ready for another $nextMinutes-minute focused study block?"
        }
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_POMODORO,
            title = title,
            body = body,
            destination = "study",
            category = NotificationCompat.CATEGORY_ALARM
        )
    }

    fun showEyeCareNotification(context: Context, isMicroBreakPrompt: Boolean = true) {
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_EYE_CARE,
            title = "20-20-20 Eye Break",
            body = "Look at something 20 feet away for 20 seconds to relax your eyes and prevent strain.",
            destination = "home",
            category = NotificationCompat.CATEGORY_REMINDER,
            actionLabel = if (isMicroBreakPrompt) "Start 20s Break" else null
        )
    }

    fun showEarHealthNotification(context: Context, title: String, body: String) {
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_EAR_HEALTH,
            title = title,
            body = body,
            destination = "guard",
            category = NotificationCompat.CATEGORY_ALARM
        )
    }

    fun showBedtimeWindDownNotification(context: Context, bedtimeFormatted: String) {
        postHighPriorityAlert(
            context = context,
            notificationId = NOTIF_ID_BEDTIME,
            title = "Bedtime Wind-Down Started",
            body = "Target bedtime is $bedtimeFormatted. Strict distraction guard is now active to protect sleep.",
            destination = "guard",
            category = NotificationCompat.CATEGORY_REMINDER
        )
    }

    fun showTestNotification(context: Context, title: String, body: String, notificationId: Int = NOTIF_ID_TEST) {
        postHighPriorityAlert(
            context = context,
            notificationId = notificationId,
            title = title,
            body = body,
            destination = "guard",
            category = NotificationCompat.CATEGORY_REMINDER,
            actionLabel = "Open Guard"
        )
    }

    fun buildMonitorForegroundNotification(
        context: Context,
        statusText: String
    ): Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_MONITOR_ONGOING)
            .setSmallIcon(R.drawable.ic_notification_status)
            .setContentTitle("FocusGuard Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(createOpenAppPendingIntent(context, "home", NOTIF_ID_MONITOR))
            .build()
    }

    const val NOTIF_ID_POMODORO_ONGOING = 4002

    private fun pomodoroActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, com.focusguard.app.domain.timer.PomodoroActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun updatePomodoroOngoingNotification(
        context: Context,
        phaseTitle: String,
        timeFormatted: String,
        subtitle: String,
        isRunning: Boolean,
        endEpochMillis: Long = 0L
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val pauseLabel = if (isRunning) "Pause" else "Resume"

        val deskClockIntent = Intent(context, com.focusguard.app.FocusClockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val deskPending = PendingIntent.getActivity(
            context,
            4100,
            deskClockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_MONITOR_ONGOING)
            .setSmallIcon(R.drawable.ic_notification_status)
            .setContentTitle(if (isRunning) phaseTitle else "$phaseTitle · $timeFormatted (Paused)")
            .setContentText(subtitle)
            .setOngoing(isRunning)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(deskPending)
            .addAction(
                0,
                pauseLabel,
                pomodoroActionPendingIntent(
                    context,
                    com.focusguard.app.domain.timer.PomodoroActionReceiver.ACTION_PAUSE_RESUME,
                    4101
                )
            )
            .addAction(
                0,
                "+5m",
                pomodoroActionPendingIntent(
                    context,
                    com.focusguard.app.domain.timer.PomodoroActionReceiver.ACTION_EXTEND_5M,
                    4102
                )
            )
            .addAction(
                0,
                "Skip",
                pomodoroActionPendingIntent(
                    context,
                    com.focusguard.app.domain.timer.PomodoroActionReceiver.ACTION_SKIP_PHASE,
                    4103
                )
            )

        if (isRunning && endEpochMillis > System.currentTimeMillis()) {
            builder.setShowWhen(true)
                .setWhen(endEpochMillis)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setUsesChronometer(false)
        }

        var finalNotification = builder.build()

        // Gracefully request Android 16+ (API 36+) Live Updates promotion when available
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                val method = Notification.Builder::class.java.getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                val platformBuilder = Notification.Builder.recoverBuilder(context, finalNotification)
                method.invoke(platformBuilder, isRunning)
                finalNotification = platformBuilder.build()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_POMODORO_ONGOING, finalNotification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify call
        }
    }

    fun cancelPomodoroOngoingNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_POMODORO_ONGOING)
        }
    }
}
