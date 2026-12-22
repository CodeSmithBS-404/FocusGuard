package com.focusguard.app.worker

import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.service.UsageMonitorService
import kotlinx.coroutines.flow.first

class EyeCareWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FocusGuardApplication ?: return Result.success()
        val settings = app.container.preferencesRepository.settings.first()
        if (!settings.eyeCareEnabled) return Result.success()

        val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return Result.success()

        // Default: only fire 20-20-20 eye-rest alerts inside tracked distraction apps or active Study Timer!
        if (settings.eyeRestTrackedAppsOnly) {
            val inTrackedApp = UsageMonitorService.activeDistractionApp.value != null
            val inPomodoroFocus = app.container.pomodoroTimerManager.state.value.isFocusRunning
            if (!inTrackedApp && !inPomodoroFocus) {
                return Result.success()
            }
        }

        NotificationHelper.showEyeCareNotification(applicationContext)
        return Result.success()
    }
}
