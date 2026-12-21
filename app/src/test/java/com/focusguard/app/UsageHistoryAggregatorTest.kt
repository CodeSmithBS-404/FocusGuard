package com.focusguard.app

import com.focusguard.app.domain.history.RawEventType
import com.focusguard.app.domain.history.RawUsageEvent
import com.focusguard.app.domain.history.UsageHistoryAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class UsageHistoryAggregatorTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun clampsSessionCrossingMidnightAndCountsOpenApp() {
        val today = LocalDate.of(2026, 12, 21)
        val todayMidnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val now = todayMidnight + 20 * 60_000L // 00:20 today

        val events = listOf(
            // Instagram opened 23:50 yesterday, paused 00:10 today -> 10m yesterday, 10m today
            RawUsageEvent("com.instagram.android", RawEventType.ACTIVITY_RESUMED, todayMidnight - 10 * 60_000L),
            RawUsageEvent("com.instagram.android", RawEventType.ACTIVITY_PAUSED, todayMidnight + 10 * 60_000L),
            // YouTube opened 00:15 today and STILL OPEN at 00:20 -> 5m today
            RawUsageEvent("com.google.android.youtube", RawEventType.ACTIVITY_RESUMED, todayMidnight + 15 * 60_000L),
            // Launcher & FocusGuard own package should be ignored from totals
            RawUsageEvent("com.focusguard.app", RawEventType.ACTIVITY_RESUMED, todayMidnight + 10 * 60_000L),
            RawUsageEvent("com.focusguard.app", RawEventType.ACTIVITY_PAUSED, todayMidnight + 12 * 60_000L),
            RawUsageEvent("com.android.systemui", RawEventType.ACTIVITY_RESUMED, todayMidnight + 12 * 60_000L),
            RawUsageEvent("com.android.systemui", RawEventType.ACTIVITY_PAUSED, todayMidnight + 14 * 60_000L)
        )

        val result = UsageHistoryAggregator.aggregate(
            events = events,
            nowMillis = now,
            zoneId = zone,
            ownPackageName = "com.focusguard.app",
            distractionPackages = setOf("com.instagram.android", "com.google.android.youtube"),
            ignoredPackages = setOf("com.android.systemui")
        )

        assertEquals(15 * 60L, result.todayDistractionSeconds)
        assertEquals(15 * 60L, result.todayTotalScreenSeconds)
        assertEquals(10 * 60L, result.todayPerAppSeconds["com.instagram.android"])
        assertEquals(5 * 60L, result.todayPerAppSeconds["com.google.android.youtube"])

        // Yesterday bucket (index 5) should have exactly 10m
        val yesterdayBucket = result.weeklyDailyBuckets[5]
        assertEquals(10 * 60L, yesterdayBucket.distractionSeconds)
        // Hour 0 has 15m total (10m Instagram + 5m YouTube) vs hour 23 with 10m
        assertEquals(0, result.peakDistractionHour)
    }

    @Test
    fun resolveForegroundRetainsOpenAppWithoutNewEvents() {
        val fg = UsageHistoryAggregator.resolveForegroundFromEvents(
            events = emptyList(),
            previousForeground = "com.instagram.android"
        )
        assertEquals("com.instagram.android", fg)

        val afterScreenOff = UsageHistoryAggregator.resolveForegroundFromEvents(
            events = listOf(
                RawUsageEvent("android", RawEventType.SCREEN_NON_INTERACTIVE, 1000L)
            ),
            previousForeground = "com.instagram.android"
        )
        assertNull(afterScreenOff)
    }
}
