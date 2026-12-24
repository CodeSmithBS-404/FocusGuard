package com.focusguard.app.ui.guard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.core.apps.InstalledAppsHelper
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.ear.AudioHealthSnapshot
import com.focusguard.app.core.prefs.ExtremeUnlockMethod
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import com.focusguard.app.domain.monitor.LiveMonitorSnapshot
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.worker.HealthWorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@androidx.compose.runtime.Immutable
data class GuardUiState(
    val settings: GuardSettings = GuardSettings(),
    val apps: List<AppLimitEntity> = emptyList(),
    val installedApps: List<AppLimitEntity> = emptyList(),
    val uninstalledApps: List<AppLimitEntity> = emptyList(),
    val allNotes: List<StudyNoteEntity> = emptyList(),
    val searchQuery: String = "",
    val isServiceRunning: Boolean = false,
    val isScanningApps: Boolean = false,
    val liveMonitor: LiveMonitorSnapshot = LiveMonitorSnapshot(),
    val audioSnapshot: AudioHealthSnapshot = AudioHealthSnapshot(),
    val earToday: EarHealthSummaryEntity = EarHealthSummaryEntity(dateKey = ""),
    val routines: List<com.focusguard.app.data.local.entity.ScheduledRoutineEntity> = emptyList(),
    val recoveryPlans: List<com.focusguard.app.data.local.entity.AppRecoveryPlanEntity> = emptyList(),
    val isRecalculatingDetox: Boolean = false,
    val syncedEventCount: Int = 0
)

private data class GuardBaseSlice(
    val settings: GuardSettings,
    val apps: List<AppLimitEntity>,
    val query: String,
    val running: Boolean,
    val scanning: Boolean
)

private data class GuardLiveSlice(
    val live: LiveMonitorSnapshot,
    val audio: AudioHealthSnapshot,
    val earToday: EarHealthSummaryEntity?,
    val syncedEventCount: Int,
    val notes: List<StudyNoteEntity>
)

class GuardViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val isScanningApps = MutableStateFlow(false)
    private val isRecalculatingDetox = MutableStateFlow(false)
    private val installedPackageSet = MutableStateFlow<Set<String>>(emptySet())

    init {
        refreshInstalledFlags()
        ensureInitialDetoxPlans()
    }

    private fun refreshInstalledFlags() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = container.applicationContext.packageManager
            val installed = runCatching {
                pm.getInstalledApplications(0).map { it.packageName }.toSet()
            }.getOrDefault(emptySet())
            installedPackageSet.value = installed
        }
    }

    private fun ensureInitialDetoxPlans() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = container.applicationContext.packageManager
            val installed = runCatching {
                pm.getInstalledApplications(0).map { it.packageName }.toSet()
            }.getOrDefault(emptySet())
            if (installed.isNotEmpty()) {
                installedPackageSet.value = installed
            }
            val distractionApps = container.appLimitRepository.getDistractionApps()
                .filter { installed.isEmpty() || it.packageName in installed }
            if (distractionApps.isEmpty()) return@launch
            val weeklyMins = container.usageHistoryRepository.getPerAppDailyMinutesLast7Days()
            val todayOpens = distractionApps.associate {
                it.packageName to container.usageHistoryRepository.getTodayAppOpens(it.packageName)
            }
            container.recoveryRepository.ensurePlansFromHistory(
                distractionApps = distractionApps,
                weeklyAppMinutes = weeklyMins,
                todayAppOpens = todayOpens,
                installedPackages = installed
            )
        }
    }

    private val baseFlow = combine(
        container.preferencesRepository.settings,
        container.appLimitRepository.observeAllAppLimits(),
        searchQuery,
        UsageMonitorService.isRunning,
        isScanningApps
    ) { settings, apps, query, running, scanning ->
        GuardBaseSlice(settings, apps, query, running, scanning)
    }

    private val liveFlow = combine(
        LiveMonitorBridge.state,
        container.headphoneMonitor.snapshot,
        container.earHealthRepository.observeToday(),
        container.usageHistoryRepository.snapshot,
        container.studyNoteRepository.observeAllNotes()
    ) { live, audio, ear, synced, notes ->
        GuardLiveSlice(live, audio, ear, synced.history.syncedEventCount, notes)
    }

    private val recoveryFlow = combine(
        container.recoveryRepository.observeAllPlans(),
        isRecalculatingDetox
    ) { plans, recalculating -> plans to recalculating }

    val uiState: StateFlow<GuardUiState> = combine(
        baseFlow,
        liveFlow,
        container.scheduledRoutineRepository.observeAllRoutines(),
        installedPackageSet,
        recoveryFlow
    ) { base, live, routines, installedSet, (plans, recalculating) ->
        val filtered = if (base.query.isBlank()) {
            base.apps
        } else {
            base.apps.filter {
                it.appName.contains(base.query, ignoreCase = true) ||
                    it.packageName.contains(base.query, ignoreCase = true)
            }
        }
        val (installedList, uninstalledList) = if (installedSet.isEmpty()) {
            filtered to emptyList()
        } else {
            filtered.partition { it.packageName in installedSet }
        }
        val sortedInstalled = installedList.sortedWith(
            compareByDescending<AppLimitEntity> { it.isDistractionApp }.thenBy { it.appName.lowercase() }
        )
        val sortedUninstalled = uninstalledList.sortedBy { it.appName.lowercase() }

        GuardUiState(
            settings = base.settings,
            apps = sortedInstalled + sortedUninstalled,
            installedApps = sortedInstalled,
            uninstalledApps = sortedUninstalled,
            allNotes = live.notes,
            searchQuery = base.query,
            isServiceRunning = base.running,
            isScanningApps = base.scanning,
            liveMonitor = live.live,
            audioSnapshot = live.audio,
            earToday = live.earToday ?: EarHealthSummaryEntity(dateKey = ""),
            routines = routines,
            recoveryPlans = plans.sortedByDescending { it.baselineDailyMinutes },
            isRecalculatingDetox = recalculating,
            syncedEventCount = live.syncedEventCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GuardUiState()
    )

    fun saveRoutine(routine: com.focusguard.app.data.local.entity.ScheduledRoutineEntity) {
        viewModelScope.launch {
            container.scheduledRoutineRepository.saveRoutine(routine)
        }
    }

    fun toggleRoutine(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            container.scheduledRoutineRepository.setEnabled(id, enabled)
        }
    }

    fun deleteRoutine(routine: com.focusguard.app.data.local.entity.ScheduledRoutineEntity) {
        viewModelScope.launch {
            container.scheduledRoutineRepository.deleteRoutine(routine)
        }
    }

    fun onSearchChange(query: String) {
        searchQuery.value = query
    }

    fun toggleMonitorService(context: Context, enable: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setMonitorServiceEnabled(enable)
        }
        if (enable) UsageMonitorService.start(context) else UsageMonitorService.stop(context)
    }

    fun toggleGlobalPausePopups(pause: Boolean, durationMinutes: Int = 120) {
        viewModelScope.launch {
            val until = if (pause) System.currentTimeMillis() + durationMinutes * 60_000L else 0L
            container.preferencesRepository.setGlobalGuardPausedUntil(until)
        }
    }

    fun setMinPopupGapMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setMinPopupGapMinutes(minutes)
        }
    }

    fun restartMonitorService(context: Context) {
        UsageMonitorService.stop(context)
        UsageMonitorService.start(context)
        viewModelScope.launch {
            container.usageHistoryRepository.syncFromSystem()
            container.headphoneMonitor.refreshState(enforceVolumeRules = false)
        }
    }

    fun scanInstalledApps(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            isScanningApps.value = true
            try {
                val installed = InstalledAppsHelper.scanLaunchableApps(context)
                if (installed.isNotEmpty()) {
                    container.appLimitRepository.insertMissingApps(installed)
                }
            } finally {
                isScanningApps.value = false
            }
        }
    }

    fun toggleDistractionApp(app: AppLimitEntity, enabled: Boolean) {
        viewModelScope.launch {
            container.appLimitRepository.setDistractionEnabled(app.packageName, enabled)
        }
    }

    fun toggleWhitelistedStudyApp(packageName: String) {
        viewModelScope.launch {
            container.preferencesRepository.toggleWhitelistedStudyApp(packageName)
        }
    }

    fun updateAppLimits(
        app: AppLimitEntity,
        softMinutes: Int,
        hardMinutes: Int,
        dailyCapMinutes: Int,
        cooldownMinutes: Int,
        reentryCooldownMinutes: Int = app.reentryCooldownMinutes,
        closeBehavior: String = app.closeBehavior
    ) {
        val safeSoft = softMinutes.coerceIn(1, 120)
        val safeHard = hardMinutes.coerceAtLeast(safeSoft).coerceIn(1, 180)
        val safeDaily = dailyCapMinutes.coerceAtLeast(safeHard).coerceIn(5, 360)
        val safeCooldown = cooldownMinutes.coerceIn(1, 30)
        val safeReentry = reentryCooldownMinutes.coerceIn(2, 30)
        viewModelScope.launch {
            container.appLimitRepository.upsertAppLimit(
                app.copy(
                    softLimitMinutes = safeSoft,
                    hardLimitMinutes = safeHard,
                    dailyCapMinutes = safeDaily,
                    cooldownMinutes = safeCooldown,
                    reentryCooldownMinutes = safeReentry,
                    closeBehavior = closeBehavior
                )
            )
        }
    }

    fun setDailyBudget(minutes: Int) {
        viewModelScope.launch { container.preferencesRepository.updateDailyRecreationalBudget(minutes) }
    }

    fun setEyeCareEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setEyeCareEnabled(enabled)
            if (enabled) HealthWorkScheduler.scheduleAll(context) else HealthWorkScheduler.cancelEyeCare(context)
        }
    }

    fun setIntentionalLaunchEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setIntentionalLaunchEnabled(enabled) }
    }

    fun setBedtimeGuard(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setBedtimeGuard(enabled, hour, minute)
            if (enabled) HealthWorkScheduler.scheduleAll(context) else HealthWorkScheduler.cancelBedtime(context)
        }
    }

    // Ear Health controls
    fun setEarGuardEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setEarGuardEnabled(enabled) }
    }

    fun setSafeVolumeCapPercent(percent: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setSafeVolumeCapPercent(percent)
            container.headphoneMonitor.updateRules(
                autoSafeVolume = uiState.value.settings.autoSafeVolumeEnabled,
                safeCapPercent = percent,
                strictVolumeLock = uiState.value.settings.strictVolumeLockEnabled,
                capSpeaker = uiState.value.settings.applyCapToSpeaker
            )
        }
    }

    fun setAutoSafeVolumeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setAutoSafeVolumeEnabled(enabled)
            container.headphoneMonitor.updateRules(
                autoSafeVolume = enabled,
                safeCapPercent = uiState.value.settings.safeVolumeCapPercent,
                strictVolumeLock = uiState.value.settings.strictVolumeLockEnabled,
                capSpeaker = uiState.value.settings.applyCapToSpeaker
            )
        }
    }

    fun setStrictVolumeLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setStrictVolumeLockEnabled(enabled)
            container.headphoneMonitor.updateRules(
                autoSafeVolume = uiState.value.settings.autoSafeVolumeEnabled,
                safeCapPercent = uiState.value.settings.safeVolumeCapPercent,
                strictVolumeLock = enabled,
                capSpeaker = uiState.value.settings.applyCapToSpeaker
            )
        }
    }

    fun setApplyCapToSpeaker(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setApplyCapToSpeaker(enabled)
            container.headphoneMonitor.updateRules(
                autoSafeVolume = uiState.value.settings.autoSafeVolumeEnabled,
                safeCapPercent = uiState.value.settings.safeVolumeCapPercent,
                strictVolumeLock = uiState.value.settings.strictVolumeLockEnabled,
                capSpeaker = enabled
            )
        }
    }

    fun setReentryCooldownMinutes(minutes: Int) {
        viewModelScope.launch { container.preferencesRepository.setReentryCooldownMinutes(minutes) }
    }

    fun setFlashRecallEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setFlashRecallEnabled(enabled) }
    }

    fun setDailyDigest(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setDailyDigest(enabled)
            if (enabled) HealthWorkScheduler.scheduleAll(context) else HealthWorkScheduler.cancelDailyDigest(context)
        }
    }

    fun setExtremeEarGuardEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setExtremeEarGuardEnabled(enabled) }
    }

    fun setForceEarRestCooldownEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setForceEarRestCooldownEnabled(enabled) }
    }

    // Extreme Measures & Normal Mode Force-Exit controls
    fun setNormalModeAutoForceExit(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setNormalModeAutoForceExit(enabled) }
    }

    fun setOverlayBackdropStyle(style: com.focusguard.app.core.prefs.OverlayBackdropStyle) {
        viewModelScope.launch { container.preferencesRepository.setOverlayBackdropStyle(style) }
    }

    fun setSoftRedTintWarningEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setSoftRedTintWarningEnabled(enabled) }
    }

    fun setEyeRestTrackedAppsOnly(trackedOnly: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setEyeRestTrackedAppsOnly(trackedOnly) }
    }

    fun setAutoPauseMediaEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAutoPauseMediaEnabled(enabled) }
    }

    fun activateExtremeMode(
        context: Context,
        durationMinutes: Int,
        unlockMethod: ExtremeUnlockMethod,
        antiBypass: Boolean,
        audioKill: Boolean
    ) {
        val endsAt = System.currentTimeMillis() + durationMinutes.coerceIn(5, 720) * 60_000L
        viewModelScope.launch {
            container.preferencesRepository.setExtremeMode(
                active = true,
                endsAtMillis = endsAt,
                unlockMethod = unlockMethod,
                antiBypass = antiBypass,
                audioKill = audioKill
            )
            UsageMonitorService.start(context)
        }
    }

    fun deactivateExtremeMode() {
        viewModelScope.launch {
            container.preferencesRepository.setExtremeMode(active = false)
            container.headphoneMonitor.releaseAudioKillSwitch()
        }
    }

    // Adaptive Detox Plan controls
    fun toggleAdaptiveDetox(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            container.preferencesRepository.setAdaptiveDetoxEnabled(enabled)
            container.preferencesRepository.setDetoxTaperingPaused(!enabled)
            container.recoveryRepository.setActiveForAll(enabled)
            if (enabled) {
                val installed = installedPackageSet.value
                val apps = container.appLimitRepository.getDistractionApps()
                    .filter { installed.isEmpty() || it.packageName in installed }
                val weeklyMins = container.usageHistoryRepository.getPerAppDailyMinutesLast7Days()
                val todayOpens = apps.associate {
                    it.packageName to container.usageHistoryRepository.getTodayAppOpens(it.packageName)
                }
                container.recoveryRepository.ensurePlansFromHistory(
                    distractionApps = apps,
                    weeklyAppMinutes = weeklyMins,
                    todayAppOpens = todayOpens,
                    installedPackages = installed
                )
            }
        }
    }

    fun selectDetoxPace(pace: com.focusguard.app.domain.recovery.RecoveryPace) {
        viewModelScope.launch(Dispatchers.IO) {
            container.preferencesRepository.setDetoxPaceName(pace.name)
            container.recoveryRepository.updateAllPace(pace)
        }
    }

    fun selectDetoxStage(stageLevel: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            container.recoveryRepository.setManualStageForAll(stageLevel)
        }
    }

    fun recalculateDetoxBaseline() {
        viewModelScope.launch(Dispatchers.IO) {
            isRecalculatingDetox.value = true
            try {
                container.usageHistoryRepository.syncFromSystem(forceFullRefresh = true)
                val installed = installedPackageSet.value.ifEmpty {
                    runCatching {
                        container.applicationContext.packageManager
                            .getInstalledApplications(0).map { it.packageName }.toSet()
                    }.getOrDefault(emptySet())
                }
                val apps = container.appLimitRepository.getDistractionApps()
                    .filter { installed.isEmpty() || it.packageName in installed }
                val weeklyMins = container.usageHistoryRepository.getPerAppDailyMinutesLast7Days()
                val todayOpens = apps.associate {
                    it.packageName to container.usageHistoryRepository.getTodayAppOpens(it.packageName)
                }
                val pace = runCatching {
                    com.focusguard.app.domain.recovery.RecoveryPace.valueOf(uiState.value.settings.detoxPaceName)
                }.getOrDefault(com.focusguard.app.domain.recovery.RecoveryPace.BALANCED)
                container.recoveryRepository.recalculatePlansFromHistory(
                    distractionApps = apps,
                    weeklyAppMinutes = weeklyMins,
                    todayAppOpens = todayOpens,
                    pace = pace,
                    isActive = uiState.value.settings.adaptiveDetoxEnabled && !uiState.value.settings.detoxTaperingPaused,
                    installedPackages = installed
                )
            } finally {
                isRecalculatingDetox.value = false
            }
        }
    }

    fun togglePickedDistractionApp(info: com.focusguard.app.core.apps.InstalledAppInfo, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = container.appLimitRepository.getAppLimit(info.packageName)
            if (existing != null) {
                container.appLimitRepository.setDistractionEnabled(info.packageName, enabled)
            } else if (enabled) {
                container.appLimitRepository.upsertAppLimit(
                    AppLimitEntity(
                        packageName = info.packageName,
                        appName = info.appName,
                        isDistractionApp = true,
                        softLimitMinutes = 20,
                        hardLimitMinutes = 30,
                        dailyCapMinutes = 60,
                        cooldownMinutes = 5,
                        isPreHighlighted = info.isPreHighlighted
                    )
                )
            }
        }
    }

    fun activateQuickBlockNow(minutes: Int) {
        viewModelScope.launch {
            val safeMins = minutes.coerceIn(5, 480)
            val endsAt = System.currentTimeMillis() + safeMins * 60_000L
            container.preferencesRepository.setStrictStudyLock(active = true, endsAtMillis = endsAt)
        }
    }

    fun stopQuickBlockNow() {
        viewModelScope.launch {
            container.preferencesRepository.setStrictStudyLock(active = false, endsAtMillis = 0L)
        }
    }

    fun saveAppGroup(name: String, packages: Set<String>, dailyBudgetMinutes: Int) {
        if (name.isBlank() || packages.size < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            container.appGroupDao.upsert(
                com.focusguard.app.data.local.entity.AppGroupEntity(
                    name = name.trim(),
                    memberPackagesCsv = packages.sorted().joinToString(","),
                    dailyBudgetMinutes = dailyBudgetMinutes.coerceIn(10, 240),
                    isEnabled = true
                )
            )
        }
    }

    fun toggleAppGroup(id: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            container.appGroupDao.setEnabled(id, enabled)
        }
    }

    fun deleteAppGroup(group: com.focusguard.app.data.local.entity.AppGroupEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.appGroupDao.delete(group)
        }
    }

    fun testVolumeCapNow(): String = container.headphoneMonitor.testAndEnforceCapNow()

    fun setPreOpenSpeedBumpEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setPreOpenSpeedBumpEnabled(enabled) }
    }

    fun setDailyOpenTrafficCapEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDailyOpenTrafficCapEnabled(enabled) }
    }

    fun setDopamineVeilEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDopamineVeilEnabled(enabled) }
    }

    fun setIntentionTriggerCheckEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setIntentionTriggerCheckEnabled(enabled) }
    }

    // Study-to-Unlock controls
    fun setStudyToUnlockEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setStudyToUnlockEnabled(enabled) }
    }

    fun setStudyToUnlockRatio(focusMin: Int, breakMin: Int) {
        viewModelScope.launch { container.preferencesRepository.setStudyToUnlockRatio(focusMin, breakMin) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return GuardViewModel(container) as T
                }
            }
    }
}
