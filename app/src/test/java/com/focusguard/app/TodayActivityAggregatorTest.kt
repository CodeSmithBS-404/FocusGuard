package com.focusguard.app

import com.focusguard.app.domain.history.AppCategory
import com.focusguard.app.domain.history.RawActivityEvent
import com.focusguard.app.domain.history.RawActivityEventType
import com.focusguard.app.domain.history.TodayActivityAggregator
import com.focusguard.app.domain.history.TodayActivityDeltaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TodayActivityAggregatorTest {

    @Test
    fun calculatesUnlocksOpensCategoriesYesterdaySameTimeDeltaAndMergesTimeline() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 22)
        val yest9am = today.minusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val yest930am = today.minusDays(1).atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
        val yest11pm = today.minusDays(1).atTime(23, 0).atZone(zone).toInstant().toEpochMilli()
        val yest1145pm = today.minusDays(1).atTime(23, 45).atZone(zone).toInstant().toEpochMilli()

        val today9am = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val today905 = today9am + 5 * 60_000L
        val today905_03 = today905 + 3_000L // brief notification shade pull
        val today905_08 = today905_03 + 5_000L
        val today910 = today905_08 + 5 * 60_000L
        val today920 = today910 + 10 * 60_000L
        val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val events = listOf(
            // Yesterday: 30m at 9:00-9:30 AM (included in same-time-of-day) + 45m at 11:00-11:45 PM (excluded!)
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_RESUMED, yest9am),
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_PAUSED, yest930am),
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_RESUMED, yest11pm),
            RawActivityEvent("com.google.android.youtube", RawActivityEventType.ACTIVITY_PAUSED, yest1145pm),
            // Today: 2 unlocks
            RawActivityEvent("", RawActivityEventType.KEYGUARD_HIDDEN, today9am - 1_000L),
            RawActivityEvent("", RawActivityEventType.KEYGUARD_HIDDEN, today910 - 1_000L),
            // Instagram 5m + brief systemui shade + 5m (merged into 10m session, counted as 1 open!)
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
        assertEquals(2, summary.totalAppOpens) // Instagram (1) + YouTube (1); systemui shade didn't inflate!
        assertEquals(4500L, summary.yesterdayScreenSeconds) // full day: 30m + 45m
        assertEquals(1800L, summary.yesterdayScreenSecondsSameTimeOfDay) // only 9:00-9:30 AM before 10:00 AM!
        assertEquals(1200L, summary.totalScreenSecondsToday)
        assertEquals(-600L, summary.deltaVsYesterdaySeconds)
        assertEquals(1200L, summary.hourlyScreenSeconds[9])

        val insta = summary.usedApps.first { it.packageName == "com.instagram.android" }
        assertEquals(AppCategory.SOCIAL, insta.category)
        assertEquals(1, insta.openCount)
        assertTrue(insta.isDistraction)

        val yt = summary.usedApps.first { it.packageName == "com.google.android.youtube" }
        assertEquals(AppCategory.VIDEO, yt.category)

        assertEquals(2, summary.timeline.size)
        assertEquals("com.google.android.youtube", summary.timeline[0].packageName)
        assertEquals("com.instagram.android", summary.timeline[1].packageName)
    }

    @Test
    fun ignoresIntraAppActivityJumpsAndCountsPostScreenOffReopen() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 22)
        val t0 = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val events = listOf(
            // 3 consecutive intra-app activity jumps in Instagram -> MUST count as 1 open!
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, t0),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_PAUSED, t0 + 10_000L),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, t0 + 10_100L),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_PAUSED, t0 + 20_000L),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, t0 + 20_100L),
            // Screen turns off -> next resume MUST count as open #2
            RawActivityEvent("", RawActivityEventType.SCREEN_NON_INTERACTIVE, t0 + 60_000L),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, t0 + 120_000L),
            RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_PAUSED, t0 + 180_000L)
        )

        val summary = TodayActivityAggregator.aggregate(
            events = events,
            nowMillis = t0 + 200_000L,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            distractionPackages = setOf("com.instagram.android"),
            ignoredPackages = emptySet()
        )

        val insta = summary.usedApps.first { it.packageName == "com.instagram.android" }
        assertEquals(2, insta.openCount)
        assertEquals(2, summary.totalAppOpens)
    }

    @Test
    fun formatsYesterdayDeltaCleanlyInHoursAndMinutes() {
        assertEquals("↓ 6h 14m vs yesterday", TodayActivityAggregator.formatDeltaVsYesterday(-(6 * 3600L + 14 * 60L)))
        assertEquals("↑ 1h 5m vs yesterday", TodayActivityAggregator.formatDeltaVsYesterday(65 * 60L))
        assertEquals("↓ 18m vs yesterday", TodayActivityAggregator.formatDeltaVsYesterday(-18 * 60L))
        assertEquals("Same as yesterday", TodayActivityAggregator.formatDeltaVsYesterday(25L))
    }

    @Test
    fun incrementalDeltaMergesAccuratelyAcrossTwoPolls() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 22)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val t1 = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val t2 = t1 + 5 * 60_000L
        val t3 = t2 + 10 * 60_000L

        val state = TodayActivityDeltaState(today.toString(), start)
        // Batch 1: Instagram opened and still open at t2
        TodayActivityAggregator.mergeDelta(
            state = state,
            newEvents = listOf(
                RawActivityEvent("com.instagram.android", RawActivityEventType.ACTIVITY_RESUMED, t1)
            ),
            nowMillis = t2,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            ignoredPackages = emptySet()
        )
        val snap1 = TodayActivityAggregator.buildSummary(
            state = state,
            nowMillis = t2,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            distractionPackages = setOf("com.instagram.android"),
            ignoredPackages = emptySet()
        )
        assertEquals(300L, snap1.totalScreenSecondsToday)
        assertEquals(1, snap1.totalAppOpens)

        // Batch 2: switches to Chrome at t2 and pauses at t3
        TodayActivityAggregator.mergeDelta(
            state = state,
            newEvents = listOf(
                RawActivityEvent("com.android.chrome", RawActivityEventType.ACTIVITY_RESUMED, t2),
                RawActivityEvent("com.android.chrome", RawActivityEventType.ACTIVITY_PAUSED, t3)
            ),
            nowMillis = t3,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            ignoredPackages = emptySet()
        )
        val snap2 = TodayActivityAggregator.buildSummary(
            state = state,
            nowMillis = t3,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            distractionPackages = setOf("com.instagram.android"),
            ignoredPackages = emptySet()
        )
        assertEquals(900L, snap2.totalScreenSecondsToday)
        assertEquals(2, snap2.totalAppOpens)
        assertEquals(300L, snap2.usedApps.first { it.packageName == "com.instagram.android" }.durationSeconds)
        assertEquals(600L, snap2.usedApps.first { it.packageName == "com.android.chrome" }.durationSeconds)
    }
}
