package com.focusguard.app.ui.guard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.core.apps.InstalledAppsHelper
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.data.repository.AppLimitRepository
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.worker.HealthWorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GuardUiState(
    val settings: GuardSettings = GuardSettings(),
    val apps: List<AppLimitEntity> = emptyList(),
    val searchQuery: String = "",
    val isServiceRunning: Boolean = false,
    val isScanningApps: Boolean = false
)

class GuardViewModel(
    private val appLimitRepository: AppLimitRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val isScanningApps = MutableStateFlow(false)

    val uiState: StateFlow<GuardUiState> = combine(
        preferencesRepository.settings,
        appLimitRepository.observeAllAppLimits(),
        searchQuery,
        UsageMonitorService.isRunning,
        isScanningApps
    ) { settings, apps, query, running, scanning ->
        val filtered = if (query.isBlank()) {
            apps
        } else {
            apps.filter {
                it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
        GuardUiState(
            settings = settings,
            apps = filtered,
            searchQuery = query,
            isServiceRunning = running,
            isScanningApps = scanning
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GuardUiState()
    )

    fun onSearchChange(query: String) {
        searchQuery.value = query
    }

    fun toggleMonitorService(context: Context, enable: Boolean) {
        if (enable) {
            UsageMonitorService.start(context)
        } else {
            UsageMonitorService.stop(context)
        }
    }

    fun scanInstalledApps(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            isScanningApps.value = true
            try {
                val installed = InstalledAppsHelper.scanLaunchableApps(context)
                if (installed.isNotEmpty()) {
                    appLimitRepository.insertMissingApps(installed)
                }
            } finally {
                isScanningApps.value = false
            }
        }
    }

    fun toggleDistractionApp(app: AppLimitEntity, enabled: Boolean) {
        viewModelScope.launch {
            appLimitRepository.setDistractionEnabled(app.packageName, enabled)
        }
    }

    fun updateAppLimits(
        app: AppLimitEntity,
        softMinutes: Int,
        hardMinutes: Int,
        dailyCapMinutes: Int,
        cooldownMinutes: Int
    ) {
        val safeSoft = softMinutes.coerceIn(1, 120)
        val safeHard = hardMinutes.coerceAtLeast(safeSoft).coerceIn(1, 180)
        val safeDaily = dailyCapMinutes.coerceAtLeast(safeHard).coerceIn(5, 360)
        val safeCooldown = cooldownMinutes.coerceIn(1, 30)
        viewModelScope.launch {
            appLimitRepository.upsertAppLimit(
                app.copy(
                    softLimitMinutes = safeSoft,
                    hardLimitMinutes = safeHard,
                    dailyCapMinutes = safeDaily,
                    cooldownMinutes = safeCooldown
                )
            )
        }
    }

    fun setDailyBudget(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.updateDailyRecreationalBudget(minutes)
        }
    }

    fun setEyeCareEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setEyeCareEnabled(enabled)
            if (enabled) HealthWorkScheduler.scheduleAll(context) else HealthWorkScheduler.cancelEyeCare(context)
        }
    }

    fun setIntentionalLaunchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setIntentionalLaunchEnabled(enabled)
        }
    }

    fun setBedtimeGuard(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setBedtimeGuard(enabled, hour, minute)
            if (enabled) HealthWorkScheduler.scheduleAll(context) else HealthWorkScheduler.cancelBedtime(context)
        }
    }

    companion object {
        fun factory(
            appLimitRepository: AppLimitRepository,
            preferencesRepository: UserPreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GuardViewModel(appLimitRepository, preferencesRepository) as T
            }
        }
    }
}
