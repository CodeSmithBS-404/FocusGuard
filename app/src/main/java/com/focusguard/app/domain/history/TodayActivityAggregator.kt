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
    val unlockCount: Int = 0,
    val totalAppOpens: Int = 0,
    val hourlyScreenSeconds: List<Long> = List(24) { 0L },
    val usedApps: List<TodayAppUsage> = emptyList(),
    val timeline: List<ActivitySessionEntry> = emptyList()
) {
    val deltaVsYesterdaySeconds: Long
        get() = totalScreenSecondsToday - yesterdayScreenSeconds
}

/**
 * Pure-Kotlin Digital Wellbeing-style Today's Activity parser:
 * - Calculates exact today (00:00 -> now) vs yesterday totals
 * - Counts phone unlocks/pickups (KEYGUARD_HIDDEN) and app opens
 * - Builds 24-hour hourly activity buckets
 * - Categorizes apps (Social, Video, Study, Browser, Other)
 * - Merges sub-10-second micro-flickers into a clean reverse-chronological timeline
 */
object TodayActivityAggregator {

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

    fun classifyCategory(packageName: String, ownPackageName: String, whitelistedStudyApps: Set<String>): AppCategory {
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

        var unlockCount = 0
        var yesterdayScreenSec = 0L
        var todayScreenSec = 0L
        val hourlySec = LongArray(24) { 0L }
        val perAppSec = mutableMapOf<String, Long>()
        val perAppOpens = mutableMapOf<String, Int>()
        val rawSessions = mutableListOf<ActivitySessionEntry>()

        var activePkg: String? = null
        var activeStartMillis = 0L

        fun recordInterval(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg.isBlank() || pkg in ignoredPackages) return
            val effectiveEnd = minOf(rawEnd, nowMillis, rawStart + 6 * 3600_000L)
            if (effectiveEnd <= rawStart) return

            // Record yesterday overlap
            if (pkg != ownPackageName && rawStart < todayStartMillis) {
                val yStart = maxOf(rawStart, yesterdayStartMillis)
                val yEnd = minOf(effectiveEnd, todayStartMillis)
                if (yEnd > yStart) {
                    yesterdayScreenSec += (yEnd - yStart) / 1000L
                }
            }

            // Record today overlap
            val tStart = maxOf(rawStart, todayStartMillis)
            if (effectiveEnd <= tStart) return
            val durationSec = (effectiveEnd - tStart) / 1000L
            if (durationSec <= 0L) return

            if (pkg != ownPackageName) {
                todayScreenSec += durationSec
                perAppSec[pkg] = (perAppSec[pkg] ?: 0L) + durationSec

                var cursor = tStart
                while (cursor < effectiveEnd) {
                    val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                    val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                    val segEnd = minOf(effectiveEnd, nextHour)
                    val delta = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                    if (zdt.hour in 0..23) {
                        hourlySec[zdt.hour] += delta
                    }
                    cursor = if (segEnd > cursor) segEnd else cursor + 1000L
                }
            }

            val cat = classifyCategory(pkg, ownPackageName, whitelistedStudyApps)
            rawSessions.add(
                ActivitySessionEntry(
                    packageName = pkg,
                    startMillis = tStart,
                    endMillis = effectiveEnd,
                    durationSeconds = durationSec,
                    category = cat
                )
            )
        }

        for (event in sorted) {
            when (event.eventType) {
                RawActivityEventType.KEYGUARD_HIDDEN -> {
                    if (event.timestampMillis >= todayStartMillis) {
                        unlockCount += 1
                    }
                }

                RawActivityEventType.ACTIVITY_RESUMED -> {
                    val prev = activePkg
                    if (prev != null && activeStartMillis > 0L) {
                        if (prev != event.packageName) {
                            recordInterval(prev, activeStartMillis, event.timestampMillis)
                            activePkg = event.packageName
                            activeStartMillis = event.timestampMillis
                            if (event.timestampMillis >= todayStartMillis &&
                                event.packageName !in ignoredPackages &&
                                event.packageName != ownPackageName
                            ) {
                                perAppOpens[event.packageName] = (perAppOpens[event.packageName] ?: 0) + 1
                            }
                        }
                    } else {
                        activePkg = event.packageName
                        activeStartMillis = event.timestampMillis
                        if (event.timestampMillis >= todayStartMillis &&
                            event.packageName !in ignoredPackages &&
                            event.packageName != ownPackageName
                        ) {
                            perAppOpens[event.packageName] = (perAppOpens[event.packageName] ?: 0) + 1
                        }
                    }
                }

                RawActivityEventType.ACTIVITY_PAUSED, RawActivityEventType.ACTIVITY_STOPPED -> {
                    if (activePkg == event.packageName && activeStartMillis > 0L) {
                        recordInterval(event.packageName, activeStartMillis, event.timestampMillis)
                        activePkg = null
                        activeStartMillis = 0L
                    }
                }

                RawActivityEventType.SCREEN_NON_INTERACTIVE -> {
                    val prev = activePkg
                    if (prev != null && activeStartMillis > 0L) {
                        recordInterval(prev, activeStartMillis, event.timestampMillis)
                        activePkg = null
                        activeStartMillis = 0L
                    }
                }
            }
        }

        // Capture active session right now
        val openPkg = activePkg
        if (openPkg != null && activeStartMillis > 0L) {
            recordInterval(openPkg, activeStartMillis, nowMillis)
        }

        val usedApps = perAppSec.entries
            .sortedByDescending { it.value }
            .map { (pkg, sec) ->
                TodayAppUsage(
                    packageName = pkg,
                    durationSeconds = sec,
                    openCount = (perAppOpens[pkg] ?: 1).coerceAtLeast(1),
                    category = classifyCategory(pkg, ownPackageName, whitelistedStudyApps),
                    isDistraction = pkg in distractionPackages
                )
            }

        // Merge consecutive same-app sessions separated by < 15s and drop micro-flickers < minTimelineDurationSeconds
        val merged = mutableListOf<ActivitySessionEntry>()
        for (sess in rawSessions) {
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

        return TodayActivitySummary(
            totalScreenSecondsToday = todayScreenSec,
            yesterdayScreenSeconds = yesterdayScreenSec,
            unlockCount = unlockCount,
            totalAppOpens = perAppOpens.values.sum(),
            hourlyScreenSeconds = hourlySec.toList(),
            usedApps = usedApps,
            timeline = cleanTimeline
        )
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
}
