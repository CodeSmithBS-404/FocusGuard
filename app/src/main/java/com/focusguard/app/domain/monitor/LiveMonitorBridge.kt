package com.focusguard.app.domain.monitor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveMonitorSnapshot(
    val isServiceRunning: Boolean = false,
    val isScreenInteractive: Boolean = true,
    val currentPackageName: String? = null,
    val currentAppName: String? = null,
    val activeDistractionPackage: String? = null,
    val activeSessionElapsedSeconds: Long = 0L,
    val detectionSource: String = "Idle",
    val lastUpdatedMillis: Long = 0L
)

/**
 * Process-wide reactive bridge exposing live foreground detection state to UI and overlays
 * from both UsageMonitorService and opt-in FocusAccessibilityService.
 */
object LiveMonitorBridge {
    private val _state = MutableStateFlow(LiveMonitorSnapshot())
    val state: StateFlow<LiveMonitorSnapshot> = _state.asStateFlow()

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    @Volatile
    var onInstantForegroundChanged: ((packageName: String) -> Unit)? = null

    val coordinator = ForegroundAppCoordinator()

    fun update(transform: (LiveMonitorSnapshot) -> LiveMonitorSnapshot) {
        _state.value = transform(_state.value)
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityConnected.value = connected
    }

    fun notifyInstantForeground(packageName: String) {
        onInstantForegroundChanged?.invoke(packageName)
    }

    fun beginExit(packageName: String?, elapsedMs: Long = android.os.SystemClock.elapsedRealtime()) {
        coordinator.beginExit(packageName ?: _state.value.activeDistractionPackage, elapsedMs)
    }
}
