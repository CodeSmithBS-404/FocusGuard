package com.focusguard.app

import com.focusguard.app.domain.ear.HealthScoreCalculator
import com.focusguard.app.domain.history.RawActivityEvent
import com.focusguard.app.domain.history.RawActivityEventType
import com.focusguard.app.domain.history.TodayActivityAggregator
import com.focusguard.app.domain.history.TodayActivityDeltaState
import com.focusguard.app.domain.monitor.MonitorAction
import com.focusguard.app.domain.monitor.SessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HealthAndPopupRulesTest {

    @Test
    fun screenAndEarHealthScoresNeverSlamToZero() {
        assertEquals(100, HealthScoreCalculator.computeScreenHealthScore(0, 90, 0))
        val heavyScreen = HealthScoreCalculator.computeScreenHealthScore(600, 90, 0)
        assertTrue("Expected smooth floor >= 15, got $heavyScreen", heavyScreen >= HealthScoreCalculator.MIN_SCORE_FLOOR)

        assertEquals(100, HealthScoreCalculator.computeEarHealthScore(30 * 60L, 0L, 0L, 120))
        val heavyEar = HealthScoreCalculator.computeEarHealthScore(0L, 0L, 60 * 60L, 120)
        assertTrue("Expected smooth floor >= 15, got $heavyEar", heavyEar >= HealthScoreCalculator.MIN_SCORE_FLOOR)
    }

    @Test
    fun sessionTrackerEnforcesMinPopupGapAndFullSnoozeDuration() {
        val tracker = SessionTracker()
        val pkg = "com.instagram.android"
        val t0 = 1_000_000L

        // Hit 20m soft nudge
        val first = tracker.onDistractionForeground(
            packageName = pkg,
            nowMillis = t0,
            deltaSeconds = 20 * 60L,
            softLimitMinutes = 20,
            hardLimitMinutes = 30,
            dailyCapMinutes = 90,
            todayTotalSeconds = 20 * 60L,
            cooldownMinutes = 5,
            intentionalLaunchEnabled = false,
            minPopupGapMinutes = 15
        )
        assertTrue(first is MonitorAction.ShowSoftNudge)

        // 5 minutes later, hard limit is crossed BUT minPopupGapMinutes (15m) suppresses spam
        val suppressed = tracker.onDistractionForeground(
            packageName = pkg,
            nowMillis = t0 + 5 * 60_000L,
            deltaSeconds = 11 * 60L,
            softLimitMinutes = 20,
            hardLimitMinutes = 30,
            dailyCapMinutes = 90,
            todayTotalSeconds = 31 * 60L,
            cooldownMinutes = 5,
            intentionalLaunchEnabled = false,
            minPopupGapMinutes = 15
        )
        assertEquals(MonitorAction.None, suppressed)

        // 16 minutes after first pop-up, hard intervention is allowed once limit/cap is met
        val second = tracker.onDistractionForeground(
            packageName = pkg,
            nowMillis = t0 + 16 * 60_000L,
            deltaSeconds = 31 * 60L,
            softLimitMinutes = 20,
            hardLimitMinutes = 30,
            dailyCapMinutes = 90,
            todayTotalSeconds = 31 * 60L,
            cooldownMinutes = 5,
            intentionalLaunchEnabled = false,
            minPopupGapMinutes = 15
        )
        assertTrue(second is MonitorAction.ShowHardIntervention)

        // Snooze 10m suppresses pop-ups even across a brief app switch
        tracker.snooze(pkg, durationMinutes = 10, nowMillis = t0 + 16 * 60_000L)
        assertTrue(tracker.isSnoozed(pkg, nowMillis = t0 + 25 * 60_000L))
        assertEquals(
            MonitorAction.None,
            tracker.onDistractionForeground(
                packageName = pkg,
                nowMillis = t0 + 25 * 60_000L,
                deltaSeconds = 60L,
                softLimitMinutes = 20,
                hardLimitMinutes = 30,
                dailyCapMinutes = 90,
                todayTotalSeconds = 95 * 60L,
                cooldownMinutes = 5,
                intentionalLaunchEnabled = false,
                minPopupGapMinutes = 15
            )
        )
        assertFalse(tracker.isSnoozed(pkg, nowMillis = t0 + 27 * 60_000L))
    }

    @Test
    fun todayActivityAggregatorDeduplicatesOverlappingDeltasAndBounces() {
        val zone = ZoneId.of("UTC")
        val dayStart = LocalDate.of(2026, 12, 23).atStartOfDay(zone).toInstant().toEpochMilli()
        val state = TodayActivityDeltaState("2026-12-23", dayStart)
        val ig = "com.instagram.android"
        val own = "com.focusguard.app"
        val ignored = setOf("com.android.systemui")

        val batch1 = listOf(
            RawActivityEvent(ig, RawActivityEventType.ACTIVITY_RESUMED, dayStart + 10_000L),
            RawActivityEvent(own, RawActivityEventType.ACTIVITY_RESUMED, dayStart + 70_000L),
            // Transient bounce back to IG within 5 seconds must NOT double-count as a new open
            RawActivityEvent(ig, RawActivityEventType.ACTIVITY_RESUMED, dayStart + 75_000L),
            RawActivityEvent(ig, RawActivityEventType.ACTIVITY_PAUSED, dayStart + 135_000L)
        )
        TodayActivityAggregator.mergeDelta(state, batch1, dayStart + 200_000L, zone, own, ignored)
        // Re-feeding overlapping events must add ZERO extra opens or seconds
        TodayActivityAggregator.mergeDelta(state, batch1, dayStart + 200_000L, zone, own, ignored)

        val summary = TodayActivityAggregator.buildSummary(
            state = state,
            nowMillis = dayStart + 200_000L,
            zoneId = zone,
            ownPackageName = own,
            distractionPackages = setOf(ig),
            ignoredPackages = ignored
        )
        assertEquals(1, summary.totalAppOpens)
        assertEquals(120L, summary.totalScreenSecondsToday)
    }
}
