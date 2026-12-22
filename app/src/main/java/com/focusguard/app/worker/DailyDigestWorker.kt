package com.focusguard.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.domain.history.TodayActivityAggregator
import kotlinx.coroutines.flow.first
import java.time.LocalTime

/**
 * Optional end-of-day Smart Daily Focus Insights Digest notification summarizing
 * Focus minutes, Urges Defeated, Ear Health status, and vs. yesterday's screen time.
 */
class DailyDigestWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FocusGuardApplication ?: return Result.success()
        val settings = app.container.preferencesRepository.settings.first()
        if (!settings.dailyDigestEnabled) return Result.success()

        val now = LocalTime.now()
        val target = LocalTime.of(settings.dailyDigestHour, settings.dailyDigestMinute)
        val deltaMinutes = kotlin.math.abs(
            java.time.Duration.between(target, now).toMinutes()
        )
        // Fire only within a 45-minute window around the scheduled evening digest time
        if (deltaMinutes > 45) return Result.success()

        val studySec = app.container.usageLogRepository.observeTotalSecondsToday(UsageLogType.STUDY).first()
        val studyMin = (studySec / 60L).toInt()
        val urges = settings.totalUrgesDefeated
        val earToday = app.container.earHealthRepository.observeToday().first()
        val earLabel = if (earToday != null && earToday.dangerSeconds > 0L) {
            "Ear: ${(earToday.dangerSeconds / 60L).toInt()}m loud"
        } else {
            "Ear: Safe"
        }
        val act = app.container.usageHistoryRepository.snapshot.value.todayActivity
        val vsYest = TodayActivityAggregator.formatDeltaVsYesterday(act.deltaVsYesterdaySeconds)
        NotificationHelper.showDailyDigestNotification(
            context = applicationContext,
            title = "Daily Focus Digest · ${studyMin}m studied",
            body = "$urges urges defeated · $earLabel · $vsYest"
        )
        return Result.success()
    }
}
