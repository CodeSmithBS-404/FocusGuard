package com.focusguard.app.domain.modes

import android.content.Context
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.prefs.ExtremeUnlockMethod
import com.focusguard.app.core.prefs.SmartModePreset
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.widget.FocusGuardWidgetProvider

object SmartModeHelper {

    suspend fun applyPreset(
        context: Context,
        container: AppContainer,
        preset: SmartModePreset
    ) {
        val prefs = container.preferencesRepository
        prefs.setActiveSmartMode(preset)

        when (preset) {
            SmartModePreset.NONE -> {
                prefs.setStrictStudyLock(false)
                prefs.setExtremeMode(active = false)
                container.headphoneMonitor.releaseAudioKillSwitch()
                container.pomodoroTimerManager.pause()
            }

            SmartModePreset.DEEP_STUDY -> {
                prefs.setStrictStudyLock(true, System.currentTimeMillis() + 50 * 60_000L)
                prefs.setEyeCareEnabled(true)
                prefs.setEarGuardEnabled(true)
                prefs.setAutoSafeVolumeEnabled(true)
                prefs.setSafeVolumeCapPercent(60)
                UsageMonitorService.start(context)
            }

            SmartModePreset.EXAM_CRUNCH -> {
                prefs.setExtremeMode(
                    active = true,
                    endsAtMillis = System.currentTimeMillis() + 2 * 60 * 60_000L,
                    unlockMethod = ExtremeUnlockMethod.STUDY_QUIZ,
                    antiBypass = true,
                    audioKill = true
                )
                prefs.setEarGuardEnabled(true)
                prefs.setAutoSafeVolumeEnabled(true)
                UsageMonitorService.start(context)
            }

            SmartModePreset.SAFE_LISTENING -> {
                prefs.setEarGuardEnabled(true)
                prefs.setAutoSafeVolumeEnabled(true)
                prefs.setSafeVolumeCapPercent(60)
                prefs.setExtremeEarGuardEnabled(true)
                prefs.setForceEarRestCooldownEnabled(true)
                UsageMonitorService.start(context)
            }

            SmartModePreset.SLEEP_SHIELD -> {
                prefs.setBedtimeGuard(enabled = true, hour = 22, minute = 30)
                prefs.setAutoSafeVolumeEnabled(true)
                prefs.setSafeVolumeCapPercent(50)
                prefs.setEyeCareEnabled(true)
                UsageMonitorService.start(context)
            }
        }
        FocusGuardWidgetProvider.refreshAll(context)
    }
}
