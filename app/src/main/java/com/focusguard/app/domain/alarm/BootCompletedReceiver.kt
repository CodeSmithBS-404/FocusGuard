package com.focusguard.app.domain.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.worker.HealthWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? FocusGuardApplication ?: return@launch
                val tasks = app.container.studyTaskRepository.observeAllTasks().first()
                tasks.filter { !it.isCompleted }.forEach { task ->
                    StudyAlarmScheduler.scheduleTask(context, task)
                }
                HealthWorkScheduler.scheduleAll(context)
                com.focusguard.app.domain.routine.RoutineAlarmReceiver.scheduleNextCheck(context)
                val settings = app.container.preferencesRepository.settings.first()
                if (settings.monitorServiceEnabled && PermissionHelper.hasUsageAccess(context)) {
                    UsageMonitorService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
