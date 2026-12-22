package com.focusguard.app.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object HealthWorkScheduler {

    private const val WORK_EYE_CARE = "focusguard_eye_care_20_20_20"
    private const val WORK_BEDTIME = "focusguard_bedtime_wind_down"
    private const val WORK_DAILY_DIGEST = "focusguard_daily_digest"

    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)

        val eyeRequest = PeriodicWorkRequestBuilder<EyeCareWorker>(20, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_EYE_CARE,
            ExistingPeriodicWorkPolicy.KEEP,
            eyeRequest
        )

        val bedtimeRequest = PeriodicWorkRequestBuilder<BedtimeGuardWorker>(15, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_BEDTIME,
            ExistingPeriodicWorkPolicy.KEEP,
            bedtimeRequest
        )

        val digestRequest = PeriodicWorkRequestBuilder<DailyDigestWorker>(30, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_DAILY_DIGEST,
            ExistingPeriodicWorkPolicy.KEEP,
            digestRequest
        )
    }

    fun cancelEyeCare(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_EYE_CARE)
    }

    fun cancelBedtime(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_BEDTIME)
    }

    fun cancelDailyDigest(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_DAILY_DIGEST)
    }
}
