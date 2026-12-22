package com.focusguard.app.domain.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskRecurrence
import java.util.Calendar

object StudyAlarmScheduler {

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_TASK_SUBJECT = "extra_task_subject"
    const val EXTRA_IS_TEST = "extra_is_test"

    fun scheduleTask(context: Context, task: StudyTaskEntity) {
        if (task.isCompleted || task.id <= 0L) {
            cancelTask(context, task.id)
            return
        }

        val triggerAt = nextValidTriggerMillis(task.dueAtMillis, task.recurrence)
        if (triggerAt <= System.currentTimeMillis() - 60_000L && task.recurrence == TaskRecurrence.ONCE) {
            return
        }

        scheduleAtMillis(
            context = context,
            requestCode = task.id.toInt(),
            triggerAtMillis = triggerAt,
            taskId = task.id,
            title = task.title,
            subject = task.subject,
            isTest = false
        )
    }

    /**
     * Schedules an explicit 10-second test AlarmManager reminder so the user can verify
     * exact/inexact alarm delivery on their device immediately.
     */
    fun scheduleTestReminder(context: Context, delaySeconds: Long = 10L): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delaySeconds.coerceAtLeast(3L) * 1000L
        scheduleAtMillis(
            context = context,
            requestCode = 9901,
            triggerAtMillis = triggerAt,
            taskId = 9901L,
            title = "10s AlarmManager Test Passed!",
            subject = "FocusGuard Reminder Engine",
            isTest = true
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun scheduleAtMillis(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        taskId: Long,
        title: String,
        subject: String,
        isTest: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
            putExtra(EXTRA_TASK_SUBJECT, subject)
            putExtra(EXTRA_IS_TEST, isTest)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelTask(context: Context, taskId: Long) {
        if (taskId <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            setPackage(context.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun nextValidTriggerMillis(baseDueMillis: Long, recurrence: TaskRecurrence): Long {
        val now = System.currentTimeMillis()
        if (recurrence == TaskRecurrence.ONCE) return baseDueMillis

        val cal = Calendar.getInstance().apply { timeInMillis = baseDueMillis }
        val targetHour = cal.get(Calendar.HOUR_OF_DAY)
        val targetMin = cal.get(Calendar.MINUTE)

        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMin)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (candidate.timeInMillis <= now + 5_000L) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        if (recurrence == TaskRecurrence.WEEKDAYS) {
            while (
                candidate.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                candidate.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
            ) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return candidate.timeInMillis
    }
}
