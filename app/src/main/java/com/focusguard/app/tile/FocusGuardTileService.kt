package com.focusguard.app.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.prefs.SmartModePreset
import com.focusguard.app.service.UsageMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 1-tap Quick Settings Tile toggling FocusGuard Deep Study Mode directly from the Android shade.
 */
class FocusGuardTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? FocusGuardApplication ?: return
        scope.launch {
            val prefs = app.container.preferencesRepository
            val settings = prefs.settings.first()
            val enable = !settings.strictStudyLockActive

            if (enable) {
                prefs.setStrictStudyLock(true, System.currentTimeMillis() + 25 * 60_000L)
                prefs.setActiveSmartMode(SmartModePreset.DEEP_STUDY)
                UsageMonitorService.start(applicationContext)
                app.container.pomodoroTimerManager.startOrResume()
            } else {
                prefs.setStrictStudyLock(false)
                prefs.setActiveSmartMode(SmartModePreset.NONE)
                app.container.pomodoroTimerManager.pause()
            }
            updateTileState(enable)
        }
    }

    private fun refreshTile() {
        val app = applicationContext as? FocusGuardApplication ?: return
        scope.launch {
            val settings = app.container.preferencesRepository.settings.first()
            updateTileState(settings.strictStudyLockActive || settings.extremeModeActive)
        }
    }

    private fun updateTileState(active: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Focus ON" else "FocusGuard"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Deep Study active" else "Tap to focus"
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
