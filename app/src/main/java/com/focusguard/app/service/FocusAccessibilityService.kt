package com.focusguard.app.service

import android.accessibilityservice.AccessibilityService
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
 * Opt-in, ultra-lightweight, privacy-first AccessibilityService.
 * - Listens strictly to TYPE_WINDOW_STATE_CHANGED
 * - canRetrieveWindowContent="false" (never reads screen text, messages, or passwords)
 * - Powers instant zero-polling detection and optional Extreme Mode anti-bypass protection.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        LiveMonitorBridge.setAccessibilityConnected(true)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == packageName) return

        // Update instant foreground feed
        LiveMonitorBridge.notifyInstantForeground(pkg)

        // Check Anti-Bypass Settings Shield strictly while Extreme Mode is active
        val app = applicationContext as? FocusGuardApplication ?: return
        scope.launch {
            val settings = app.container.preferencesRepository.settings.first()
            val extremeActive = settings.extremeModeActive &&
                System.currentTimeMillis() < settings.extremeModeEndsAtMillis
            if (!extremeActive || !settings.antiBypassEnabled) return@launch

            if (ExtremeSafetyPolicy.isSettingsPackage(pkg)) {
                val cls = event.className?.toString().orEmpty()
                val sensitiveScreen = cls.contains("InstalledAppDetails", ignoreCase = true) ||
                    cls.contains("AppInfo", ignoreCase = true) ||
                    cls.contains("AccessibilitySettings", ignoreCase = true) ||
                    cls.contains("DeviceAdmin", ignoreCase = true) ||
                    cls.contains("SubSettings", ignoreCase = true)
                if (sensitiveScreen) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    app.container.overlayManager.showStrictStudyBlock(
                        appName = "Settings",
                        reason = "Anti-Bypass Shield is active during Extreme Mode. Complete your timer or use the Emergency Escape Valve inside FocusGuard.",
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
