package com.focusguard.app.domain.history

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class RawActivityEventType {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    ACTIVITY_STOPPED,
    SCREEN_NON_INTERACTIVE,
    KEYGUARD_HIDDEN
}

data class RawActivityEvent(
    val packageName: String,
    val eventType: RawActivityEventType,
    val timestampMillis: Long
)

enum class AppCategory(val label: String) {
    SOCIAL("Social"),
    VIDEO("Video"),
    STUDY("Study"),
    BROWSER("Browser"),
    OTHER("Other")
}

data class TodayAppUsage(
    val packageName: String,
    val durationSeconds: Long,
    val openCount: Int,
    val category: AppCategory,
    val isDistraction: Boolean
)

data class ActivitySessionEntry(
    val packageName: String,
    val startMillis: Long,
    val endMillis: Long,
    val durationSeconds: Long,
    val category: AppCategory
)

data class TodayActivitySummary(
    val totalScreenSecondsToday: Long = 0L,
    val yesterdayScreenSeconds: Long = 0L,
    val yesterdayScreenSecondsSameTimeOfDay: Long = 0L,
    val unlockCount: Int = 0,
    val totalAppOpens: Int = 0,
    val hourlyScreenSeconds: List<Long> = List(24) { 0L },
    val usedApps: List<TodayAppUsage> = emptyList(),
    val timeline: List<ActivitySessionEntry> = emptyList()
) {
    val deltaVsYesterdaySeconds: Long
        get() = totalScreenSecondsToday - yesterdayScreenSecondsSameTimeOfDay
}

/**
 * Incremental running state for Today's Activity so UsageHistoryRepository only scans
 * new UsageEvents after lastScannedEventTimestamp instead of re-parsing the whole day.
 */
class TodayActivityDeltaState(
    val dateKey: String,
    val todayStartMillis: Long
) {
    var lastScannedTimestampMillis: Long = todayStartMillis
    var unlockCount: Int = 0
    var todayScreenSeconds: Long = 0L
    val hourlyScreenSeconds = LongArray(24) { 0L }
    val perAppSeconds = mutableMapOf<String, Long>()
    val perAppOpens = mutableMapOf<String, Int>()
    val rawSessions = mutableListOf<ActivitySessionEntry>()

    var activePackage: String? = null
    var activeStartMillis: Long = 0L
    // Tracks last package resumed/exited so intra-app activity-to-activity jumps never inflate openCount
    var lastMeaningfulPackage: String? = null
    // Tracks exact last processed event timestamp to prevent overlapping delta scans from double-counting
    var lastProcessedEventMillis: Long = 0L
    // Tracks last committed end timestamp per package to merge sub-15s micro-flickers/transient overlays
    val lastExitMillisByPackage = mutableMapOf<String, Long>()
}

/**
 * Pure-Kotlin Digital Wellbeing-style Today's Activity parser:
 * - Calculates exact today (00:00 -> now) and compares against yesterday's SAME time-of-day
 * - Counts phone unlocks/pickups (KEYGUARD_HIDDEN)
 * - Counts genuine App Opens (package switches or post-screen-off/unlock resumes only,
 *   ignoring intra-app activity-to-activity transitions, transient overlays, and overlapping deltas)
 * - Supports both full aggregate() and incremental mergeDelta()
 */
object TodayActivityAggregator {

    private const val OPEN_DEBOUNCE_MILLIS = 15_000L

    private val socialHints = setOf(
        "instagram", "snapchat", "reddit", "twitter", "facebook", "whatsapp",
        "telegram", "discord", "threads", "pinterest", "linkedin", "bumble", "tinder"
    )
    private val videoHints = setOf(
        "youtube", "netflix", "musically", "tiktok", "twitch", "hotstar",
        "primevideo", "disney", "vimeo", "mxtech", "vlc", "spotify"
    )
    private val studyHints = setOf(
        "focusguard", "notion", "obsidian", "anki", "quizlet", "docs", "sheets",
        "classroom", "coursera", "udemy", "khanacademy", "kindle", "adobe.reader", "evernote", "keep"
    )
    private val browserHints = setOf(
        "chrome", "firefox", "brave", "opera", "duckduckgo", "browser", "edge", "samsung.android.app.sbrowser"
    )

    fun classifyCategory(
        packageName: String,
        ownPackageName: String,
        whitelistedStudyApps: Set<String>
    ): AppCategory {
        if (packageName == ownPackageName || packageName in whitelistedStudyApps) return AppCategory.STUDY
        val lower = packageName.lowercase()
        return when {
            studyHints.any { lower.contains(it) } -> AppCategory.STUDY
            videoHints.any { lower.contains(it) } -> AppCategory.VIDEO
            socialHints.any { lower.contains(it) } -> AppCategory.SOCIAL
            browserHints.any { lower.contains(it) } -> AppCategory.BROWSER
            else -> AppCategory.OTHER
        }
    }

    /**
     * Computes yesterday's total screen seconds up to the same time-of-day as nowMillis.
     * Sums full hours before currentHour and prorates the current hour by minute/60.
     */
    fun computeYesterdaySameTimeOfDaySeconds(
        yesterdayHourlySeconds: List<Long>,
        nowMillis: Long,
        zoneId: ZoneId
    ): Long {
        if (yesterdayHourlySeconds.isEmpty()) return 0L
        val zdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val currentHour = zdt.hour.coerceIn(0, 23)
        val minuteFraction = (zdt.minute * 60 + zdt.second).coerceIn(0, 3600) / 3600.0
        var sum = 0L
        for (h in 0 until currentHour) {
            sum += yesterdayHourlySeconds.getOrElse(h) { 0L }.coerceAtLeast(0L)
        }
        val partialHour = yesterdayHourlySeconds.getOrElse(currentHour) { 0L }.coerceAtLeast(0L)
        sum += (partialHour * minuteFraction).toLong()
        return sum
    }

    fun formatDeltaVsYesterday(deltaSeconds: Long): String {
        val absMinutes = kotlin.math.abs(deltaSeconds) / 60L
        if (absMinutes == 0L) return "Same as yesterday"
        val arrow = if (deltaSeconds < 0L) "↓" else "↑"
        val formatted = formatDurationCompact(kotlin.math.abs(deltaSeconds))
        return "$arrow $formatted vs yesterday"
    }

    fun formatDurationCompact(seconds: Long): String {
        val safeMins = (seconds / 60L).coerceAtLeast(0L)
        val hours = safeMins / 60L
        val mins = safeMins % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            else -> "${mins}m"
        }
    }

    /**
     * Merges strictly new raw events (timestamp > state.lastProcessedEventMillis) into state.
     * Does NOT close the currently open session so subsequent deltas continue accurately.
     */
    fun mergeDelta(
        state: TodayActivityDeltaState,
        newEvents: List<RawActivityEvent>,
        nowMillis: Long,
        zoneId: ZoneId,
        ownPackageName: String,
        ignoredPackages: Set<String>,
        whitelistedStudyApps: Set<String> = emptySet()
    ) {
        val minTs = maxOf(state.todayStartMillis, state.lastProcessedEventMillis)
        val sorted = newEvents
            .filter { it.timestampMillis in minTs..nowMillis }
            .filter { it.timestampMillis > state.lastProcessedEventMillis || state.lastProcessedEventMillis == 0L }
            .sortedBy { it.timestampMillis }

        fun isTransientSystemPkg(pkg: String): Boolean =
            pkg == "com.android.systemui" || pkg == ownPackageName

        fun commitInterval(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg.isBlank() || pkg in ignoredPackages) return
            val lastExit = state.lastExitMillisByPackage[pkg] ?: 0L
            val dedupStart = maxOf(rawStart, state.todayStartMillis, lastExit)
            val effectiveEnd = minOf(rawEnd, nowMillis, rawStart + 6 * 3600_000L)
            if (effectiveEnd <= dedupStart) return
            val durationSec = (effectiveEnd - dedupStart) / 1000L
            if (durationSec <= 0L) return

            state.lastExitMillisByPackage[pkg] = effectiveEnd

            if (pkg != ownPackageName) {
                state.todayScreenSeconds += durationSec
                state.perAppSeconds[pkg] = (state.perAppSeconds[pkg] ?: 0L) + durationSec

                var cursor = dedupStart
                while (cursor < effectiveEnd) {
                    val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                    val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                    val segEnd = minOf(effectiveEnd, nextHour)
                    val delta = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                    if (zdt.hour in 0..23) {
                        state.hourlyScreenSeconds[zdt.hour] += delta
                    }
                    cursor = if (segEnd > cursor) segEnd else cursor + 1000L
                }
            }

            val cat = classifyCategory(pkg, ownPackageName, whitelistedStudyApps)
            state.rawSessions.add(
                ActivitySessionEntry(
                    packageName = pkg,
                    startMillis = dedupStart,
                    endMillis = effectiveEnd,
                    durationSeconds = durationSec,
                    category = cat
                )
            )
        }

        fun recordOpenIfTransition(pkg: String, eventMillis: Long) {
            if (pkg.isBlank() || pkg in ignoredPackages || pkg == ownPackageName) return
            val lastExit = state.lastExitMillisByPackage[pkg] ?: 0L
            val isQuickBounce = lastExit > 0L && (eventMillis - lastExit) in 0L..OPEN_DEBOUNCE_MILLIS
            // Only count an app open when switching from a DIFFERENT non-ignored package and not bouncing from an overlay
            if (state.lastMeaningfulPackage != pkg && !isQuickBounce) {
                state.perAppOpens[pkg] = (state.perAppOpens[pkg] ?: 0) + 1
            }
            state.lastMeaningfulPackage = pkg
        }

        for (event in sorted) {
            when (event.eventType) {
                RawActivityEventType.KEYGUARD_HIDDEN -> {
                    state.unlockCount += 1
                    state.lastMeaningfulPackage = null
                }

                RawActivityEventType.ACTIVITY_RESUMED -> {
                    val prev = state.activePackage
                    val pkg = event.packageName
                    if (prev != null && state.activeStartMillis > 0L) {
                        if (prev != pkg) {
                            commitInterval(prev, state.activeStartMillis, event.timestampMillis)
                            state.activePackage = pkg
                            state.activeStartMillis = event.timestampMillis
                            if (pkg in ignoredPackages || pkg == ownPackageName) {
                                if (!isTransientSystemPkg(pkg)) {
                                    state.lastMeaningfulPackage = null
                                }
                            } else {
                                recordOpenIfTransition(pkg, event.timestampMillis)
                            }
                        }
                    } else {
                        state.activePackage = pkg
                        state.activeStartMillis = event.timestampMillis
                        if (pkg in ignoredPackages || pkg == ownPackageName) {
                            if (!isTransientSystemPkg(pkg)) {
                                state.lastMeaningfulPackage = null
                            }
                        } else {
                            recordOpenIfTransition(pkg, event.timestampMillis)
                        }
                    }
                }

                RawActivityEventType.ACTIVITY_PAUSED, RawActivityEventType.ACTIVITY_STOPPED -> {
                    if (state.activePackage == event.packageName && state.activeStartMillis > 0L) {
                        commitInterval(event.packageName, state.activeStartMillis, event.timestampMillis)
                        state.activePackage = null
                        state.activeStartMillis = 0L
                        // Preserve lastMeaningfulPackage so intra-app activity jumps don't double-count
                    }
                }

                RawActivityEventType.SCREEN_NON_INTERACTIVE -> {
                    val prev = state.activePackage
                    if (prev != null && state.activeStartMillis > 0L) {
                        commitInterval(prev, state.activeStartMillis, event.timestampMillis)
                        state.activePackage = null
                        state.activeStartMillis = 0L
                    }
                    state.lastMeaningfulPackage = null
                }
            }
            if (event.timestampMillis > state.lastScannedTimestampMillis) {
                state.lastScannedTimestampMillis = event.timestampMillis
            }
            if (event.timestampMillis > state.lastProcessedEventMillis) {
                state.lastProcessedEventMillis = event.timestampMillis
            }
        }

        // Keep raw session list bounded for memory safety
        if (state.rawSessions.size > 400) {
            val trim = state.rawSessions.size - 300
            repeat(trim) { state.rawSessions.removeAt(0) }
        }
    }

    /**
     * Produces a snapshot summary from an incremental state WITHOUT mutating it,
     * projecting the currently active open session up to nowMillis.
     */
    fun buildSummary(
        state: TodayActivityDeltaState,
        nowMillis: Long,
        zoneId: ZoneId,
        ownPackageName: String,
        distractionPackages: Set<String>,
        ignoredPackages: Set<String>,
        whitelistedStudyApps: Set<String> = emptySet(),
        yesterdayHourlySeconds: List<Long> = emptyList(),
        yesterdayFullDaySeconds: Long = yesterdayHourlySeconds.sum(),
        minTimelineDurationSeconds: Long = 10L
    ): TodayActivitySummary {
        var totalSec = state.todayScreenSeconds
        val hourly = state.hourlyScreenSeconds.copyOf()
        val perApp = state.perAppSeconds.toMutableMap()
        val sessions = state.rawSessions.toMutableList()

        val openPkg = state.activePackage
        if (openPkg != null && state.activeStartMillis > 0L && openPkg !in ignoredPackages) {
            val tStart = maxOf(state.activeStartMillis, state.todayStartMillis)
            val effectiveEnd = minOf(nowMillis, state.activeStartMillis + 6 * 3600_000L)
            if (effectiveEnd > tStart) {
                val dur = (effectiveEnd - tStart) / 1000L
                if (dur > 0L) {
                    if (openPkg != ownPackageName) {
                        totalSec += dur
                        perApp[openPkg] = (perApp[openPkg] ?: 0L) + dur
                        var cursor = tStart
                        while (cursor < effectiveEnd) {
                            val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                            val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                            val segEnd = minOf(effectiveEnd, nextHour)
                            val delta = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                            if (zdt.hour in 0..23) {
                                hourly[zdt.hour] += delta
                            }
                            cursor = if (segEnd > cursor) segEnd else cursor + 1000L
                        }
                    }
                    sessions.add(
                        ActivitySessionEntry(
                            packageName = openPkg,
                            startMillis = tStart,
                            endMillis = effectiveEnd,
                            durationSeconds = dur,
                            category = classifyCategory(openPkg, ownPackageName, whitelistedStudyApps)
                        )
                    )
                }
            }
        }

        val usedApps = perApp.entries
            .sortedByDescending { it.value }
            .map { (pkg, sec) ->
                TodayAppUsage(
                    packageName = pkg,
                    durationSeconds = sec,
                    openCount = (state.perAppOpens[pkg] ?: 1).coerceAtLeast(1),
                    category = classifyCategory(pkg, ownPackageName, whitelistedStudyApps),
                    isDistraction = pkg in distractionPackages
                )
            }

        val merged = mutableListOf<ActivitySessionEntry>()
        for (sess in sessions) {
            val prev = merged.lastOrNull()
            if (prev != null &&
                prev.packageName == sess.packageName &&
                (sess.startMillis - prev.endMillis) <= 15_000L
            ) {
                merged[merged.lastIndex] = prev.copy(
                    endMillis = sess.endMillis,
                    durationSeconds = ((sess.endMillis - prev.startMillis) / 1000L).coerceAtLeast(prev.durationSeconds)
                )
            } else {
                merged.add(sess)
            }
        }

        val cleanTimeline = merged
            .filter { it.durationSeconds >= minTimelineDurationSeconds }
            .sortedByDescending { it.startMillis }
            .take(50)

        val sameTimeYesterday = if (yesterdayHourlySeconds.isNotEmpty()) {
            computeYesterdaySameTimeOfDaySeconds(yesterdayHourlySeconds, nowMillis, zoneId)
        } else {
            yesterdayFullDaySeconds
        }

        return TodayActivitySummary(
            totalScreenSecondsToday = totalSec,
            yesterdayScreenSeconds = yesterdayFullDaySeconds,
            yesterdayScreenSecondsSameTimeOfDay = sameTimeYesterday,
            unlockCount = state.unlockCount,
            totalAppOpens = state.perAppOpens.values.sum(),
            hourlyScreenSeconds = hourly.toList(),
            usedApps = usedApps,
            timeline = cleanTimeline
        )
    }

    /**
     * Full one-shot aggregation across yesterday (00:00 -> 24:00) and today (00:00 -> now).
     * Used by unit tests and full rebuilds.
     */
    fun aggregate(
        events: List<RawActivityEvent>,
        nowMillis: Long,
        zoneId: ZoneId,
        ownPackageName: String,
        distractionPackages: Set<String>,
        ignoredPackages: Set<String>,
        whitelistedStudyApps: Set<String> = emptySet(),
        minTimelineDurationSeconds: Long = 10L
    ): TodayActivitySummary {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todayStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val yesterdayStartMillis = today.minusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val sorted = events
            .filter { it.timestampMillis in yesterdayStartMillis..nowMillis }
            .sortedBy { it.timestampMillis }

        // Compute yesterday hourly buckets first
        val yHourly = LongArray(24) { 0L }
        var yFull = 0L
        var yActivePkg: String? = null
        var yActiveStart = 0L

        fun recordYesterday(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg.isBlank() || pkg in ignoredPackages || pkg == ownPackageName) return
            val yStart = maxOf(rawStart, yesterdayStartMillis)
            val yEnd = minOf(rawEnd, todayStartMillis, rawStart + 6 * 3600_000L)
            if (yEnd <= yStart) return
            yFull += (yEnd - yStart) / 1000L
            var cursor = yStart
            while (cursor < yEnd) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                val segEnd = minOf(yEnd, nextHour)
                val delta = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                if (zdt.hour in 0..23) {
                    yHourly[zdt.hour] += delta
                }
                cursor = if (segEnd > cursor) segEnd else cursor + 1000L
            }
        }

        for (event in sorted) {
            if (event.timestampMillis >= todayStartMillis) break
            when (event.eventType) {
                RawActivityEventType.ACTIVITY_RESUMED -> {
                    val prev = yActivePkg
                    if (prev != null && yActiveStart > 0L && prev != event.packageName) {
                        recordYesterday(prev, yActiveStart, event.timestampMillis)
                        yActivePkg = event.packageName
                        yActiveStart = event.timestampMillis
                    } else if (prev == null) {
                        yActivePkg = event.packageName
                        yActiveStart = event.timestampMillis
                    }
                }
                RawActivityEventType.ACTIVITY_PAUSED, RawActivityEventType.ACTIVITY_STOPPED -> {
                    if (yActivePkg == event.packageName && yActiveStart > 0L) {
                        recordYesterday(event.packageName, yActiveStart, event.timestampMillis)
                        yActivePkg = null
                        yActiveStart = 0L
                    }
                }
                RawActivityEventType.SCREEN_NON_INTERACTIVE -> {
                    val prev = yActivePkg
                    if (prev != null && yActiveStart > 0L) {
                        recordYesterday(prev, yActiveStart, event.timestampMillis)
                        yActivePkg = null
                        yActiveStart = 0L
                    }
                }
                RawActivityEventType.KEYGUARD_HIDDEN -> Unit
            }
        }
        val carryOverPkg = yActivePkg
        if (carryOverPkg != null && yActiveStart > 0L) {
            recordYesterday(carryOverPkg, yActiveStart, todayStartMillis)
        }

        val todayState = TodayActivityDeltaState(
            dateKey = today.toString(),
            todayStartMillis = todayStartMillis
        )
        // Carry over active app from midnight boundary if still open
        if (carryOverPkg != null && yActiveStart > 0L) {
            todayState.activePackage = carryOverPkg
            todayState.activeStartMillis = todayStartMillis
            todayState.lastMeaningfulPackage = carryOverPkg
        }

        val todayEvents = sorted.filter { it.timestampMillis >= todayStartMillis }
        mergeDelta(
            state = todayState,
            newEvents = todayEvents,
            nowMillis = nowMillis,
            zoneId = zoneId,
            ownPackageName = ownPackageName,
            ignoredPackages = ignoredPackages,
            whitelistedStudyApps = whitelistedStudyApps
        )

        return buildSummary(
            state = todayState,
            nowMillis = nowMillis,
            zoneId = zoneId,
            ownPackageName = ownPackageName,
            distractionPackages = distractionPackages,
            ignoredPackages = ignoredPackages,
            whitelistedStudyApps = whitelistedStudyApps,
            yesterdayHourlySeconds = yHourly.toList(),
            yesterdayFullDaySeconds = yFull,
            minTimelineDurationSeconds = minTimelineDurationSeconds
        )
    }
}
