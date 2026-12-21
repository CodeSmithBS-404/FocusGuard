package com.focusguard.app.worker

import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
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
        if (pm.isInteractive) {
            NotificationHelper.showEyeCareNotification(applicationContext)
        }
        return Result.success()
    }
}
