package com.focusguard.app.domain.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.data.local.entity.TaskRecurrence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val taskId = intent.getLongExtra(StudyAlarmScheduler.EXTRA_TASK_ID, -1L)
        val fallbackTitle = intent.getStringExtra(StudyAlarmScheduler.EXTRA_TASK_TITLE) ?: "Study Task"
        val fallbackSubject = intent.getStringExtra(StudyAlarmScheduler.EXTRA_TASK_SUBJECT) ?: ""
        val isTest = intent.getBooleanExtra(StudyAlarmScheduler.EXTRA_IS_TEST, false)

        // Acquire a brief 5-second timeout wake lock strictly while posting the reminder notification
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FocusGuard:ReminderWakeLock").apply {
                setReferenceCounted(false)
                acquire(5_000L)
            }
        }.getOrNull()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isTest) {
                    NotificationHelper.showTestNotification(
                        context = context,
                        title = fallbackTitle,
                        body = "Scheduled AlarmManager delivery works reliably on this device.",
                        notificationId = NotificationHelper.NOTIF_ID_TEST + 1
                    )
                    return@launch
                }

                val app = context.applicationContext as? FocusGuardApplication
                val task = if (app != null && taskId > 0L) {
                    app.container.studyTaskRepository.getTaskById(taskId)
                } else {
                    null
                }

                if (task != null && task.isCompleted) return@launch

                val title = task?.title ?: fallbackTitle
                val subject = task?.subject ?: fallbackSubject

                NotificationHelper.showTaskReminderNotification(
                    context = context,
                    taskId = if (taskId > 0L) taskId else System.currentTimeMillis(),
                    title = title,
                    subject = subject
                )

                // Notify active usage monitor / overlay engine to pop up above distraction apps
                taskDueListener?.invoke(title, subject)

                // Reschedule recurring tasks for the next occurrence
                if (task != null && task.recurrence != TaskRecurrence.ONCE) {
                    val nextMillis = StudyAlarmScheduler.nextValidTriggerMillis(
                        task.dueAtMillis,
                        task.recurrence
                    )
                    val updated = task.copy(dueAtMillis = nextMillis)
                    app?.container?.studyTaskRepository?.updateTask(updated)
                    StudyAlarmScheduler.scheduleTask(context, updated)
                }
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pendingResult.finish()
            }
        }
    }

    companion object {
        @Volatile
        var taskDueListener: ((title: String, subject: String) -> Unit)? = null
    }
}
