package com.focusguard.app

import com.focusguard.app.core.ear.CallSafeAudioGuard
import com.focusguard.app.domain.ear.VolumeCeilingMath
import com.focusguard.app.domain.monitor.MonitorAction
import com.focusguard.app.domain.monitor.SessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeAndCooldownTest {

    @Test
    fun volumeCeilingMathUsesExactFloorAcrossDifferentStreamMaxSteps() {
        // 15-step Android default stream @ 60% = exact 9
        assertEquals(9, VolumeCeilingMath.maxAllowedIndex(maxStreamVolume = 15, capPercent = 60))
        // 25-step Samsung stream @ 60% = exact 15
        assertEquals(15, VolumeCeilingMath.maxAllowedIndex(maxStreamVolume = 25, capPercent = 60))
        // 100-step BT stream @ 65% = 65
        assertEquals(65, VolumeCeilingMath.maxAllowedIndex(maxStreamVolume = 100, capPercent = 65))
        // 15-step @ 55% = floor(8.25) = 8 (never rounds up!)
        assertEquals(8, VolumeCeilingMath.maxAllowedIndex(maxStreamVolume = 15, capPercent = 55))
    }

    @Test
    fun volumeClampAndKeyInterceptRespectSpeakerOptInAndCalls() {
        // Should NOT clamp speaker unless opted in
        assertFalse(
            VolumeCeilingMath.shouldClamp(
                currentVolumeIndex = 14, maxStreamVolume = 15, capPercent = 60,
                isHeadphonesConnected = false, applyCapToSpeaker = false,
                autoSafeVolumeEnabled = true, isCallActive = false
            )
        )
        // Should clamp headphones above ceiling
        assertTrue(
            VolumeCeilingMath.shouldClamp(
                currentVolumeIndex = 10, maxStreamVolume = 15, capPercent = 60,
                isHeadphonesConnected = true, applyCapToSpeaker = false,
                autoSafeVolumeEnabled = true, isCallActive = false
            )
        )
        // Never intercept Volume-Up during calls
        assertFalse(
            VolumeCeilingMath.shouldInterceptVolumeUpKey(
                currentVolumeIndex = 12, maxStreamVolume = 15, capPercent = 60,
                isHeadphonesConnected = true, strictVolumeLockEnabled = true,
                autoSafeVolumeEnabled = true, isCallActive = true
            )
        )
        assertTrue(CallSafeAudioGuard.isCallOrVoiceActive(CallSafeAudioGuard.MODE_IN_CALL, emptyList()))
        assertFalse(CallSafeAudioGuard.isSafeToPauseMedia(CallSafeAudioGuard.MODE_RINGTONE, emptyList()))
    }

    @Test
    fun midnightRolloverResets35MinYesterdayTotalAndDoesNotTrigger30MinCapAt00_01() {
        val tracker = SessionTracker()
        val t2359 = 1_766_361_540_000L
        val t0001 = t2359 + 120_000L

        // Yesterday at 23:59: 35m used -> hits daily cap (30m)
        val beforeMidnight = tracker.onDistractionForeground(
            packageName = "com.instagram.android",
            nowMillis = t2359,
            deltaSeconds = 60L,
            softLimitMinutes = 10,
            hardLimitMinutes = 15,
            dailyCapMinutes = 30,
            todayTotalSeconds = 35 * 60L,
            cooldownMinutes = 3,
            intentionalLaunchEnabled = false
        )
        assertTrue(beforeMidnight is MonitorAction.ShowHardIntervention)
        assertTrue((beforeMidnight as MonitorAction.ShowHardIntervention).dailyCapReached)

        // Midnight rollover at 00:00 resets all in-memory daily state!
        tracker.resetAllDailyState()

        // New day at 00:01: 1m on Instagram MUST NOT trigger the 30m daily cap
        val afterMidnight = tracker.onDistractionForeground(
            packageName = "com.instagram.android",
            nowMillis = t0001,
            deltaSeconds = 60L,
            softLimitMinutes = 10,
            hardLimitMinutes = 15,
            dailyCapMinutes = 30,
            todayTotalSeconds = 60L,
            cooldownMinutes = 3,
            intentionalLaunchEnabled = false
        )
        assertEquals(MonitorAction.None, afterMidnight)
        assertEquals(60L, tracker.getElapsedSeconds("com.instagram.android"))
    }

    @Test
    fun reentryBounceBackCooldownBlocksImpulsiveReopen() {
        val tracker = SessionTracker()
        val now = 1_766_361_600_000L
        tracker.activateReentryCooldown("com.twitter.android", durationMinutes = 5, nowMillis = now)

        val action = tracker.onDistractionForeground(
            packageName = "com.twitter.android",
            nowMillis = now + 30_000L, // re-opened 30s later from Recents
            deltaSeconds = 0L,
            softLimitMinutes = 10,
            hardLimitMinutes = 15,
            dailyCapMinutes = 30,
            todayTotalSeconds = 120L,
            cooldownMinutes = 3,
            intentionalLaunchEnabled = false
        )
        assertTrue(action is MonitorAction.ShowReentryBlocked)
        assertEquals(270L, (action as MonitorAction.ShowReentryBlocked).remainingSeconds)
    }
}
