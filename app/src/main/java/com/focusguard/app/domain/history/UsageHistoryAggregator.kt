package com.focusguard.app.domain.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class RawEventType {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    ACTIVITY_STOPPED,
    SCREEN_NON_INTERACTIVE
}

data class RawUsageEvent(
    val packageName: String,
    val eventType: RawEventType,
    val timestampMillis: Long
)

data class AppUsageEntry(
    val packageName: String,
    val durationSeconds: Long,
    val isDistraction: Boolean
)

data class DailyUsageBucket(
    val dateKey: String,
    val totalScreenSeconds: Long,
    val distractionSeconds: Long
)

data class AggregatedUsageHistory(
    val todayTotalScreenSeconds: Long = 0L,
    val todayDistractionSeconds: Long = 0L,
    val todayPerAppSeconds: Map<String, Long> = emptyMap(),
    val weeklyDailyBuckets: List<DailyUsageBucket> = emptyList(),
    val weeklyTopDistractionApps: List<AppUsageEntry> = emptyList(),
    val peakDistractionHour: Int? = null,
    val peakDistractionHourSeconds: Long = 0L,
    val syncedEventCount: Int = 0
)

/**
 * Pure-Kotlin UsageEvents aggregator that accurately clamps sessions across local midnight,
 * ignores FocusGuard / launcher / SystemUI packages from recreational time, and handles
 * currently-open foreground sessions cleanly.
 */
object UsageHistoryAggregator {

    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun aggregate(
        events: List<RawUsageEvent>,
        nowMillis: Long,
        zoneId: ZoneId,
        ownPackageName: String,
        distractionPackages: Set<String>,
        ignoredPackages: Set<String>
    ): AggregatedUsageHistory {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todayKey = today.format(DATE_FORMATTER)
        val weekStartDate = today.minusDays(6)
        val weekStartMillis = weekStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val sorted = events
            .filter { it.timestampMillis <= nowMillis }
            .sortedBy { it.timestampMillis }

        val dailyTotalSec = mutableMapOf<String, Long>()
        val dailyDistractionSec = mutableMapOf<String, Long>()
        val todayPerAppSec = mutableMapOf<String, Long>()
        val weeklyDistractionPerAppSec = mutableMapOf<String, Long>()
        val distractionByHourSec = mutableMapOf<Int, Long>()

        var activePkg: String? = null
        var activeStartMillis: Long = 0L

        fun recordInterval(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg.isBlank() || pkg == ownPackageName || pkg in ignoredPackages) return
            val clampedStart = maxOf(rawStart, weekStartMillis)
            val clampedEnd = minOf(rawEnd, nowMillis)
            if (clampedEnd <= clampedStart) return

            // Ignore implausibly long orphaned sessions (> 6 hours without any event)
            val maxSingleSession = 6 * 60 * 60 * 1000L
            val effectiveEnd = minOf(clampedEnd, clampedStart + maxSingleSession)

            val isDistraction = pkg in distractionPackages
            var cursor = clampedStart
            while (cursor < effectiveEnd) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val day = zdt.toLocalDate()
                val nextMidnight = day.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val nextHour = zdt.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                    .plusHours(1).toInstant().toEpochMilli()
                val segmentEnd = minOf(effectiveEnd, nextMidnight, nextHour)
                val deltaSec = ((segmentEnd - cursor) / 1000L).coerceAtLeast(0L)

                if (deltaSec > 0L) {
                    val dateKey = day.format(DATE_FORMATTER)
                    dailyTotalSec[dateKey] = (dailyTotalSec[dateKey] ?: 0L) + deltaSec
                    if (isDistraction) {
                        dailyDistractionSec[dateKey] = (dailyDistractionSec[dateKey] ?: 0L) + deltaSec
                        weeklyDistractionPerAppSec[pkg] = (weeklyDistractionPerAppSec[pkg] ?: 0L) + deltaSec
                        val hour = zdt.hour
                        distractionByHourSec[hour] = (distractionByHourSec[hour] ?: 0L) + deltaSec
                    }
                    if (dateKey == todayKey) {
                        todayPerAppSec[pkg] = (todayPerAppSec[pkg] ?: 0L) + deltaSec
                    }
                }
                cursor = if (segmentEnd > cursor) segmentEnd else cursor + 1000L
            }
        }

        for (event in sorted) {
            when (event.eventType) {
                RawEventType.ACTIVITY_RESUMED -> {
                    val prev = activePkg
                    if (prev != null && activeStartMillis > 0L) {
                        if (prev != event.packageName) {
                            recordInterval(prev, activeStartMillis, event.timestampMillis)
                            activePkg = event.packageName
                            activeStartMillis = event.timestampMillis
                        }
                    } else {
                        activePkg = event.packageName
                        activeStartMillis = event.timestampMillis
                    }
                }

                RawEventType.ACTIVITY_PAUSED, RawEventType.ACTIVITY_STOPPED -> {
                    if (activePkg == event.packageName && activeStartMillis > 0L) {
                        recordInterval(event.packageName, activeStartMillis, event.timestampMillis)
                        activePkg = null
                        activeStartMillis = 0L
                    }
                }

                RawEventType.SCREEN_NON_INTERACTIVE -> {
                    val prev = activePkg
                    if (prev != null && activeStartMillis > 0L) {
                        recordInterval(prev, activeStartMillis, event.timestampMillis)
                        activePkg = null
                        activeStartMillis = 0L
                    }
                }
            }
        }

        // Handle currently open foreground app
        val openPkg = activePkg
        if (openPkg != null && activeStartMillis > 0L) {
            recordInterval(openPkg, activeStartMillis, nowMillis)
        }

        val weeklyBuckets = (6 downTo 0).map { daysAgo ->
            val key = today.minusDays(daysAgo.toLong()).format(DATE_FORMATTER)
            DailyUsageBucket(
                dateKey = key,
                totalScreenSeconds = dailyTotalSec[key] ?: 0L,
                distractionSeconds = dailyDistractionSec[key] ?: 0L
            )
        }

        val topApps = weeklyDistractionPerAppSec.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (pkg, sec) -> AppUsageEntry(pkg, sec, isDistraction = true) }

        val peakEntry = distractionByHourSec.maxByOrNull { it.value }

        return AggregatedUsageHistory(
            todayTotalScreenSeconds = dailyTotalSec[todayKey] ?: 0L,
            todayDistractionSeconds = dailyDistractionSec[todayKey] ?: 0L,
            todayPerAppSeconds = todayPerAppSec,
            weeklyDailyBuckets = weeklyBuckets,
            weeklyTopDistractionApps = topApps,
            peakDistractionHour = peakEntry?.key,
            peakDistractionHourSeconds = peakEntry?.value ?: 0L,
            syncedEventCount = sorted.size
        )
    }

    /**
     * Stateful foreground-package resolver for live polling. Scans events forward from last poll
     * without losing the active package when no new ACTIVITY_RESUMED arrives.
     */
    fun resolveForegroundFromEvents(
        events: List<RawUsageEvent>,
        previousForeground: String?
    ): String? {
        var current = previousForeground
        val sorted = events.sortedBy { it.timestampMillis }
        for (event in sorted) {
            when (event.eventType) {
                RawEventType.ACTIVITY_RESUMED -> current = event.packageName
                RawEventType.SCREEN_NON_INTERACTIVE -> current = null
                RawEventType.ACTIVITY_PAUSED, RawEventType.ACTIVITY_STOPPED -> {
                    // Only clear if the paused package matches what we think is on top AND no newer resume occurs
                    if (current == event.packageName) {
                        current = null
                    }
                }
            }
        }
        return current
    }
}
