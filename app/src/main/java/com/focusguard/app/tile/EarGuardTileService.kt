package com.focusguard.app.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.service.UsageMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Second Quick Settings Tile: 1-tap toggle for Ear Volume Guard (safe headphone cap)
 * directly from the Android notification shade.
 */
class EarGuardTileService : TileService() {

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
            val enable = !settings.autoSafeVolumeEnabled
            prefs.setAutoSafeVolumeEnabled(enable)
            app.container.headphoneMonitor.updateRules(
                autoSafeVolume = enable,
                safeCapPercent = settings.safeVolumeCapPercent,
                strictVolumeLock = settings.strictVolumeLockEnabled,
                capSpeaker = settings.applyCapToSpeaker
            )
            if (enable) UsageMonitorService.start(applicationContext)
            updateTileState(enable, settings.safeVolumeCapPercent)
        }
    }

    private fun refreshTile() {
        val app = applicationContext as? FocusGuardApplication ?: return
        scope.launch {
            val settings = app.container.preferencesRepository.settings.first()
            updateTileState(settings.autoSafeVolumeEnabled, settings.safeVolumeCapPercent)
        }
    }

    private fun updateTileState(active: Boolean, capPercent: Int) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Ear Cap ${capPercent}%" else "Ear Guard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Safe listening ON" else "Tap to cap volume"
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
