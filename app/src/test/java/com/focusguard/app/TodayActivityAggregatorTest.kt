package com.focusguard.app

import com.focusguard.app.domain.history.AppCategory
import com.focusguard.app.domain.history.RawActivityEvent
import com.focusguard.app.domain.history.RawActivityEventType
import com.focusguard.app.domain.history.TodayActivityAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TodayActivityAggregatorTest {

    @Test
    fun calculatesUnlocksOpensCategoriesYesterdayDeltaAndMergesTimeline() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 22)
        val yest10am = today.minusDays(1).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val yest1030am = today.minusDays(1).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        val today9am = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val today905 = today9am + 5 * 60_000L
        val today905_03 = today905 + 3_000L // tiny 3s flicker
        val today905_08 = today905_03 + 5_000L
        val today910 = today905_08 + 5 * 60_000L
        val today920 = today910 + 10 * 60_000L
        val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val events = listOf(
            // Yesterday: 30m YouTube
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_RESUMED, yest10am),
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_PAUSED, yest1030am),
            // Today: 2 unlocks
            RawActivityEvent("", RawActivityEventType.KEYGUARD_HIDDEN, today9am - 1_000L),
            RawActivityEvent("", RawActivityEventType.KEYGUARD_HIDDEN, today910 - 1_000L),
            // Instagram 5m + 5s micro-flicker + 5m (merged into 10m session!)
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, today9am),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_PAUSED, today905),
            RawActivityEvent("com.android.systemui", RawActivityEventType.ACTIVITY_RESUMED, today905_03),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, today905_08),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_PAUSED, today910),
            // YouTube 10m
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_RESUMED, today910),
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_PAUSED, today920)
        )

        val summary = TodayActivityAggregator.aggregate(
            events = events,
            nowMillis = now,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            distractionPackages = setOf("com.instagram.android", "com.google.android.youtube"),
            ignoredPackages = setOf("com.android.systemui")
        )

        assertEquals(2, summary.unlockCount)
        assertEquals(3, summary.totalAppOpens)
        assertEquals(1800L, summary.yesterdayScreenSeconds)
        assertEquals(1200L, summary.totalScreenSecondsToday)
        assertEquals(-600L, summary.deltaVsYesterdaySeconds)
        assertEquals(1200L, summary.hourlyScreenSeconds[9])

        val insta = summary.usedApps.first { it.packageName == "com.instagram.android" }
        assertEquals(AppCategory.SOCIAL, insta.category)
        assertEquals(2, insta.openCount)
        assertTrue(insta.isDistraction)

        val yt = summary.usedApps.first { it.packageName == "com.google.android.youtube" }
        assertEquals(AppCategory.VIDEO, yt.category)

        // Timeline merged Instagram into 1 session + YouTube = 2 sessions (newest first)
        assertEquals(2, summary.timeline.size)
        assertEquals("com.google.android.youtube", summary.timeline[0].packageName)
        assertEquals("com.instagram.android", summary.timeline[1].packageName)
    }
}
