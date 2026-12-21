package com.focusguard.app

import com.focusguard.app.domain.monitor.MonitorAction
import com.focusguard.app.domain.monitor.SessionTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTrackerTest {

    @Test
    fun preservesSessionAcrossShortSwitchAndResetsAfterCooldown() {
        val tracker = SessionTracker()
        val pkg = "com.instagram.android"
        var now = 1_000_000L

        // Accumulate 9 minutes
        tracker.onDistractionForeground(
            packageName = pkg, nowMillis = now, deltaSeconds = 9 * 60L,
            softLimitMinutes = 10, hardLimitMinutes = 15, dailyCapMinutes = 60,
            todayTotalSeconds = 9 * 60L, cooldownMinutes = 3, intentionalLaunchEnabled = false
        )

        // Quick 1-min switch (< 3 min cooldown) should NOT reset timer -> hits 10m soft nudge
        now += 60_000L
        val actionSoft = tracker.onDistractionForeground(
            packageName = pkg, nowMillis = now, deltaSeconds = 60L,
            softLimitMinutes = 10, hardLimitMinutes = 15, dailyCapMinutes = 60,
            todayTotalSeconds = 10 * 60L, cooldownMinutes = 3, intentionalLaunchEnabled = false
        )
        assertTrue(actionSoft is MonitorAction.ShowSoftNudge)

        // Stay away for 5 mins (> 3 min cooldown) -> session resets to 1m, no hard intervention
        now += 5 * 60_000L
        val afterCooldown = tracker.onDistractionForeground(
            packageName = pkg, nowMillis = now, deltaSeconds = 60L,
            softLimitMinutes = 10, hardLimitMinutes = 15, dailyCapMinutes = 60,
            todayTotalSeconds = 11 * 60L, cooldownMinutes = 3, intentionalLaunchEnabled = false
        )
        assertTrue(afterCooldown is MonitorAction.None)
    }

    @Test
    fun eyeCareClockResetsAfterScreenOffBreak() {
        val tracker = SessionTracker()
        assertFalse(tracker.onScreenTick(15 * 60L, isScreenOn = true))
        tracker.onScreenStateChanged(isInteractive = false, nowMillis = 0L)
        tracker.onScreenStateChanged(isInteractive = true, nowMillis = 90_000L) // >= 60s break
        // Another 15 mins should NOT trigger yet since continuous clock reset
        assertFalse(tracker.onScreenTick(15 * 60L, isScreenOn = true))
        // 5 more minutes reaches 20 mins -> triggers 20-20-20 reminder
        assertTrue(tracker.onScreenTick(5 * 60L, isScreenOn = true))
    }
}
