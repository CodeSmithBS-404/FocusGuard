package com.focusguard.app.domain.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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

        CoroutineScope(Dispatchers.IO).launch {
            try {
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

                // Notify active usage monitor / overlay engine (wired in Phase 3)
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
                pendingResult.finish()
            }
        }
    }

    companion object {
        @Volatile
        var taskDueListener: ((title: String, subject: String) -> Unit)? = null
    }
}
