package com.focusguard.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
import kotlinx.coroutines.flow.first
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class BedtimeGuardWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FocusGuardApplication ?: return Result.success()
        val settings = app.container.preferencesRepository.settings.first()
        if (!settings.bedtimeGuardEnabled) return Result.success()

        val now = LocalTime.now()
        val bedtime = LocalTime.of(settings.bedtimeHour, settings.bedtimeMinute)
        val windDownStart = bedtime.minusMinutes(60)

        if (isWithinWindDownWindow(now, windDownStart, bedtime)) {
            val formatted = bedtime.format(DateTimeFormatter.ofPattern("h:mm a"))
            NotificationHelper.showBedtimeWindDownNotification(applicationContext, formatted)
        }
        return Result.success()
    }

    companion object {
        fun isWithinWindDownWindow(now: LocalTime, start: LocalTime, end: LocalTime): Boolean {
            return if (!start.isAfter(end)) {
                !now.isBefore(start) && !now.isAfter(end)
            } else {
                !now.isBefore(start) || !now.isAfter(end)
            }
        }
    }
}
