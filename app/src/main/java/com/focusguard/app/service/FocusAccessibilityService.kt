package com.focusguard.app.service

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.domain.extreme.ExtremeSafetyPolicy
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Opt-in Instant Guard, Safe Volume Key Intercept & Anti-Bypass AccessibilityService.
 * - Strictly listens to TYPE_WINDOW_STATE_CHANGED with canRetrieveWindowContent="false".
 * - Never reads screen text, passwords, or messages.
 * - Intercepts hardware Volume Up strictly when headphones are connected, Strict Volume Lock
 *   is enabled, current volume is at/above safe cap, and NO call/ringtone is active.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        LiveMonitorBridge.setAccessibilityConnected(true)
        instance = this
        val app = applicationContext as? FocusGuardApplication
        if (app != null) {
            scope.launch {
                app.container.preferencesRepository.settings.collect { settings ->
                    app.container.headphoneMonitor.updateRules(
                        autoSafeVolume = settings.autoSafeVolumeEnabled,
                        safeCapPercent = settings.safeVolumeCapPercent,
                        strictVolumeLock = settings.strictVolumeLockEnabled,
                        capSpeaker = settings.applyCapToSpeaker
                    )
                }
            }
        }
    }

    private var lastVolumePillElapsedMs: Long = -60_000L

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || event.keyCode != KeyEvent.KEYCODE_VOLUME_UP) return false
        val app = applicationContext as? FocusGuardApplication ?: return false
        val blocked = app.container.headphoneMonitor.interceptVolumeUpKeyIfNeeded()
        if (blocked && event.action == KeyEvent.ACTION_DOWN) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastVolumePillElapsedMs >= 45_000L) {
                lastVolumePillElapsedMs = now
                val cap = app.container.headphoneMonitor.currentCapPercent
                app.container.overlayManager.showSafeVolumeCapPill(cap)
            }
        }
        return blocked
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == packageName) return

        // Picture-in-Picture (PiP) & floating window safety: ignore non-fullscreen windows
        val cls = event.className?.toString().orEmpty()
        if (!event.isFullScreen &&
            (cls.contains("Pip", ignoreCase = true) ||
                cls.contains("PictureInPicture", ignoreCase = true) ||
                cls.contains("Overlay", ignoreCase = true) ||
                cls.contains("Dialog", ignoreCase = true) ||
                cls.contains("PopupWindow", ignoreCase = true) ||
                cls.contains("Toast", ignoreCase = true))
        ) {
            return
        }

        // Ignore transition frames for an app actively exiting within the 4s grace window
        val elapsed = android.os.SystemClock.elapsedRealtime()
        if (LiveMonitorBridge.coordinator.isSuppressedDuringExit(pkg, elapsed)) return

        // ~0.1s instant foreground notification to UsageMonitorService via coordinator
        LiveMonitorBridge.notifyInstantForeground(pkg)

        // Anti-Bypass Settings Shield strictly while Extreme Mode is actively running
        val app = applicationContext as? FocusGuardApplication ?: return
        scope.launch {
            val settings = app.container.preferencesRepository.settings.first()
            val extremeActive = settings.extremeModeActive &&
                System.currentTimeMillis() < settings.extremeModeEndsAtMillis
            if (!extremeActive || !settings.antiBypassEnabled) return@launch

            if (ExtremeSafetyPolicy.isSettingsPackage(pkg)) {
                val sensitiveScreen = cls.contains("InstalledAppDetails", ignoreCase = true) ||
                    cls.contains("AppInfo", ignoreCase = true) ||
                    cls.contains("AccessibilitySettings", ignoreCase = true) ||
                    cls.contains("DeviceAdmin", ignoreCase = true) ||
                    cls.contains("SubSettings", ignoreCase = true)
                if (sensitiveScreen) {
                    LiveMonitorBridge.beginExit(pkg, android.os.SystemClock.elapsedRealtime())
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    app.container.overlayManager.showStrictStudyBlock(
                        appName = "Settings",
                        reason = "Anti-Bypass Shield is active during Extreme Mode. Wait out the timer or use the Emergency Escape Valve inside FocusGuard.",
                        allowSnooze = false,
                        isExtreme = true
                    )
                }
            }
        }
    }

    override fun onInterrupt() {
        LiveMonitorBridge.setAccessibilityConnected(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        LiveMonitorBridge.setAccessibilityConnected(false)
        if (instance === this) instance = null
    }

    companion object {
        @Volatile
        private var instance: FocusAccessibilityService? = null

        fun sendUserHome(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false
    }
}
