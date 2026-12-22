package com.focusguard.app.data.repository

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.data.local.dao.CachedDailyUsageDao
import com.focusguard.app.data.local.entity.CachedDailyUsageEntity
import com.focusguard.app.domain.history.AggregatedUsageHistory
import com.focusguard.app.domain.history.AppUsageEntry
import com.focusguard.app.domain.history.DailyUsageBucket
import com.focusguard.app.domain.history.RawActivityEvent
import com.focusguard.app.domain.history.RawActivityEventType
import com.focusguard.app.domain.history.TodayActivityAggregator
import com.focusguard.app.domain.history.TodayActivityDeltaState
import com.focusguard.app.domain.history.TodayActivitySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class SyncedUsageSnapshot(
    val dateKey: String = "",
    val history: AggregatedUsageHistory = AggregatedUsageHistory(),
    val todayActivity: TodayActivitySummary = TodayActivitySummary(),
    val lastSyncedAtMillis: Long = 0L,
    val appLabels: Map<String, String> = emptyMap()
)

/**
 * High-efficiency UsageHistoryRepository:
 * - Tracks `currentTrackingDate` and immediately resets all "Today" state on local midnight
 *   rollover so yesterday's per-app totals can NEVER leak into a new day's daily cap.
 * - Caches completed past days (yesterday .. 6 days ago) in Room `cached_daily_usage`.
 * - Uses incremental delta scanning for Today with a 15s non-forced cooldown to avoid
 *   redundant UsageStatsManager queries on rapid tab switches.
 */
class UsageHistoryRepository(
    private val context: Context,
    private val appLimitRepository: AppLimitRepository,
    private val cachedDailyUsageDao: CachedDailyUsageDao
) {
    private val _snapshot = MutableStateFlow(SyncedUsageSnapshot())
    val snapshot: StateFlow<SyncedUsageSnapshot> = _snapshot.asStateFlow()

    private val syncMutex = Mutex()
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val cachedIgnoredPackages: Set<String> by lazy { discoverIgnoredSystemPackages() }

    @Volatile
    private var currentTrackingDate: LocalDate = LocalDate.now()
    private var todayState: TodayActivityDeltaState? = null
    private var lastSyncedDistractionSet: Set<String> = emptySet()
    private var totalEventsSeenToday: Int = 0
    private var cachedPastDays: List<CachedDailyUsageEntity> = emptyList()
    private var cachedPastDaysForDate: String = ""
    private var lastLabelMap: Map<String, String> = emptyMap()
    private var lastSyncCompletedAtMillis: Long = 0L

    /**
     * Immediately clears stale "Today" per-app totals if local date changed (00:00 rollover
     * or timezone/date change). Safe to call from UsageMonitorService on every cycle.
     */
    fun resetIfDateChanged(today: LocalDate = LocalDate.now()): Boolean {
        if (today == currentTrackingDate && _snapshot.value.dateKey == today.format(dateFormatter)) {
            return false
        }
        if (today != currentTrackingDate) {
            currentTrackingDate = today
            val todayKey = today.format(dateFormatter)
            val todayStart = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            todayState = TodayActivityDeltaState(todayKey, todayStart).apply {
                lastScannedTimestampMillis = todayStart
            }
            totalEventsSeenToday = 0
            cachedPastDaysForDate = ""
            lastSyncCompletedAtMillis = 0L
            _snapshot.value = SyncedUsageSnapshot(
                dateKey = todayKey,
                history = AggregatedUsageHistory(),
                todayActivity = TodayActivitySummary(),
                lastSyncedAtMillis = 0L,
                appLabels = lastLabelMap
            )
            return true
        }
        return false
    }

    /**
     * Returns today's synced distraction seconds for a package ONLY if the cached snapshot
     * belongs strictly to today's local calendar date (prevents midnight bleed!).
     */
    fun getTodayAppSecondsStrictlyForToday(packageName: String, today: LocalDate = LocalDate.now()): Long {
        val snap = _snapshot.value
        if (snap.dateKey != today.format(dateFormatter)) return 0L
        return snap.history.todayPerAppSeconds[packageName] ?: 0L
    }

    fun getTodayAppOpens(packageName: String, today: LocalDate = LocalDate.now()): Int {
        val snap = _snapshot.value
        if (snap.dateKey != today.format(dateFormatter)) return 0
        return snap.todayActivity.usedApps.firstOrNull { it.packageName == packageName }?.openCount ?: 0
    }

    fun getPerAppDailyMinutesLast7Days(): Map<String, List<Int>> {
        val result = mutableMapOf<String, MutableList<Int>>()
        cachedPastDays.forEach { dayEntity ->
            decodeStringLongMap(dayEntity.perAppDistractionJson).forEach { (pkg, sec) ->
                result.getOrPut(pkg) { mutableListOf() }.add((sec / 60L).toInt())
            }
        }
        val snap = _snapshot.value
        snap.todayActivity.usedApps.filter { it.isDistraction }.forEach { app ->
            result.getOrPut(app.packageName) { mutableListOf() }.add((app.durationSeconds / 60L).toInt())
        }
        return result
    }

    suspend fun syncFromSystem(
        whitelistedStudyApps: Set<String> = emptySet(),
        forceFullRefresh: Boolean = false
    ): SyncedUsageSnapshot = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasUsageAccess(context)) {
            return@withContext _snapshot.value
        }

        val nowEarly = System.currentTimeMillis()
        val zoneEarly = ZoneId.systemDefault()
        val todayEarly = LocalDate.now(zoneEarly)
        val rolledOver = resetIfDateChanged(todayEarly)

        // Avoid redundant UsageStatsManager scans on rapid tab switches (15s cooldown unless forced/midnight)
        if (!forceFullRefresh && !rolledOver && lastSyncCompletedAtMillis > 0L &&
            (nowEarly - lastSyncCompletedAtMillis) < 15_000L
        ) {
            return@withContext _snapshot.value
        }

        syncMutex.withLock {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val todayKey = today.format(dateFormatter)
            val todayStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            currentTrackingDate = today

            val distractionApps = appLimitRepository.getDistractionApps()
            val distractionPackages = distractionApps.map { it.packageName }.toSet()
            val distractionChanged = lastSyncedDistractionSet.isNotEmpty() &&
                lastSyncedDistractionSet != distractionPackages
            lastSyncedDistractionSet = distractionPackages

            // 1. Ensure immutable past 6 completed days are cached in Room (computed ONCE per day)
            val needPastRefresh = forceFullRefresh ||
                rolledOver ||
                distractionChanged ||
                cachedPastDaysForDate != todayKey ||
                cachedPastDays.size < 6

            if (needPastRefresh) {
                cachedPastDays = loadOrBuildPastDaysCache(
                    usm = usm,
                    today = today,
                    zoneId = zoneId,
                    distractionPackages = distractionPackages,
                    forceRebuild = forceFullRefresh || distractionChanged
                )
                cachedPastDaysForDate = todayKey
            }

            // 2. Build or incrementally merge TODAY's events ONLY starting strictly at local 00:00
            val needsFullTodayRebuild = forceFullRefresh ||
                rolledOver ||
                distractionChanged ||
                todayState == null ||
                todayState?.dateKey != todayKey

            val state = if (needsFullTodayRebuild) {
                TodayActivityDeltaState(todayKey, todayStartMillis).also {
                    todayState = it
                    totalEventsSeenToday = 0
                }
            } else {
                todayState!!
            }

            val queryStart = if (needsFullTodayRebuild) {
                todayStartMillis
            } else {
                (state.lastScannedTimestampMillis + 1L).coerceAtLeast(todayStartMillis)
            }

            if (queryStart <= now) {
                val deltaEvents = queryRawActivityEvents(usm, queryStart, now)
                totalEventsSeenToday += deltaEvents.size
                TodayActivityAggregator.mergeDelta(
                    state = state,
                    newEvents = deltaEvents,
                    nowMillis = now,
                    zoneId = zoneId,
                    ownPackageName = context.packageName,
                    ignoredPackages = cachedIgnoredPackages,
                    whitelistedStudyApps = whitelistedStudyApps
                )
                if (state.lastScannedTimestampMillis < now && deltaEvents.isEmpty()) {
                    // Advance scan watermark slightly back? No — keep at last event or now - 2s buffer
                    state.lastScannedTimestampMillis = (now - 2_000L).coerceAtLeast(todayStartMillis)
                }
            }

            // 3. Combine cached yesterday hourly buckets for accurate same-time-of-day comparison
            val yesterdayKey = today.minusDays(1).format(dateFormatter)
            val yesterdayEntity = cachedPastDays.firstOrNull { it.dateKey == yesterdayKey }
            val yesterdayHourlyMap = decodeIntLongMap(yesterdayEntity?.hourlyTotalJson.orEmpty())
            val yesterdayHourlyList = (0..23).map { h -> yesterdayHourlyMap[h] ?: 0L }
            val yesterdayFullSec = yesterdayEntity?.totalScreenSeconds ?: 0L

            val todaySummary = TodayActivityAggregator.buildSummary(
                state = state,
                nowMillis = now,
                zoneId = zoneId,
                ownPackageName = context.packageName,
                distractionPackages = distractionPackages,
                ignoredPackages = cachedIgnoredPackages,
                whitelistedStudyApps = whitelistedStudyApps,
                yesterdayHourlySeconds = yesterdayHourlyList,
                yesterdayFullDaySeconds = yesterdayFullSec
            )

            // 4. Assemble 7-day weekly history from cached past days + live today summary
            val weeklyBuckets = ArrayList<DailyUsageBucket>(7)
            val weeklyDistractionPerApp = mutableMapOf<String, Long>()
            val distractionByHour = mutableMapOf<Int, Long>()

            for (daysAgo in 6 downTo 1) {
                val key = today.minusDays(daysAgo.toLong()).format(dateFormatter)
                val cached = cachedPastDays.firstOrNull { it.dateKey == key }
                weeklyBuckets.add(
                    DailyUsageBucket(
                        dateKey = key,
                        totalScreenSeconds = cached?.totalScreenSeconds ?: 0L,
                        distractionSeconds = cached?.distractionSeconds ?: 0L
                    )
                )
                decodeStringLongMap(cached?.perAppDistractionJson.orEmpty()).forEach { (pkg, sec) ->
                    weeklyDistractionPerApp[pkg] = (weeklyDistractionPerApp[pkg] ?: 0L) + sec
                }
                decodeIntLongMap(cached?.hourlyDistractionJson.orEmpty()).forEach { (hr, sec) ->
                    distractionByHour[hr] = (distractionByHour[hr] ?: 0L) + sec
                }
            }

            // Append live today stats
            val todayPerAppSec = todaySummary.usedApps.associate { it.packageName to it.durationSeconds }
            val todayDistractionSec = todaySummary.usedApps
                .filter { it.isDistraction }
                .sumOf { it.durationSeconds }
            todaySummary.usedApps.filter { it.isDistraction }.forEach { app ->
                weeklyDistractionPerApp[app.packageName] =
                    (weeklyDistractionPerApp[app.packageName] ?: 0L) + app.durationSeconds
            }
            // Add today's distraction hourly approximation from raw sessions
            todaySummary.timeline
                .filter { it.packageName in distractionPackages }
                .forEach { sess ->
                    val hr = Instant.ofEpochMilli(sess.startMillis).atZone(zoneId).hour
                    distractionByHour[hr] = (distractionByHour[hr] ?: 0L) + sess.durationSeconds
                }

            weeklyBuckets.add(
                DailyUsageBucket(
                    dateKey = todayKey,
                    totalScreenSeconds = todaySummary.totalScreenSecondsToday,
                    distractionSeconds = todayDistractionSec
                )
            )

            val topApps = weeklyDistractionPerApp.entries
                .sortedByDescending { it.value }
                .take(5)
                .map { (pkg, sec) -> AppUsageEntry(pkg, sec, isDistraction = true) }

            val peakEntry = distractionByHour.maxByOrNull { it.value }

            val history = AggregatedUsageHistory(
                todayTotalScreenSeconds = todaySummary.totalScreenSecondsToday,
                todayDistractionSeconds = todayDistractionSec,
                todayPerAppSeconds = todayPerAppSec,
                weeklyDailyBuckets = weeklyBuckets,
                weeklyTopDistractionApps = topApps,
                peakDistractionHour = peakEntry?.key,
                peakDistractionHourSeconds = peakEntry?.value ?: 0L,
                syncedEventCount = totalEventsSeenToday
            )

            // 5. Resolve only missing app labels on Dispatchers.IO (reuse previous label cache)
            val resolvedLabels = lastLabelMap.toMutableMap()
            distractionApps.forEach { resolvedLabels[it.packageName] = it.appName }
            val pm = context.packageManager
            val packagesToLabel = buildSet {
                topApps.forEach { add(it.packageName) }
                todaySummary.usedApps.forEach { add(it.packageName) }
                todaySummary.timeline.forEach { add(it.packageName) }
            }
            packagesToLabel.forEach { pkg ->
                if (pkg == context.packageName) {
                    resolvedLabels[pkg] = "FocusGuard"
                } else if (pkg !in resolvedLabels) {
                    resolvedLabels[pkg] = runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(info).toString()
                    }.getOrDefault(pkg.substringAfterLast('.').ifBlank { pkg })
                }
            }
            lastLabelMap = resolvedLabels

            val updated = SyncedUsageSnapshot(
                dateKey = todayKey,
                history = history,
                todayActivity = todaySummary,
                lastSyncedAtMillis = now,
                appLabels = resolvedLabels
            )
            lastSyncCompletedAtMillis = now
            _snapshot.value = updated
            updated
        }
    }

    private suspend fun loadOrBuildPastDaysCache(
        usm: UsageStatsManager,
        today: LocalDate,
        zoneId: ZoneId,
        distractionPackages: Set<String>,
        forceRebuild: Boolean
    ): List<CachedDailyUsageEntity> {
        val oldestDate = today.minusDays(6)
        val oldestKey = oldestDate.format(dateFormatter)
        cachedDailyUsageDao.pruneOlderThan(oldestKey)

        val existing = if (forceRebuild) {
            emptyMap()
        } else {
            cachedDailyUsageDao.getSince(oldestKey).associateBy { it.dateKey }
        }

        val toInsert = mutableListOf<CachedDailyUsageEntity>()
        val result = ArrayList<CachedDailyUsageEntity>(6)

        for (daysAgo in 6 downTo 1) {
            val day = today.minusDays(daysAgo.toLong())
            val key = day.format(dateFormatter)
            val cached = existing[key]
            if (cached != null) {
                result.add(cached)
            } else {
                val dayStart = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val dayEnd = day.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                val built = buildPastDayEntity(
                    usm = usm,
                    dateKey = key,
                    dayStart = dayStart,
                    dayEnd = dayEnd,
                    zoneId = zoneId,
                    distractionPackages = distractionPackages
                )
                toInsert.add(built)
                result.add(built)
            }
        }

        if (toInsert.isNotEmpty()) {
            cachedDailyUsageDao.upsertAll(toInsert)
        }
        return result
    }

    private fun buildPastDayEntity(
        usm: UsageStatsManager,
        dateKey: String,
        dayStart: Long,
        dayEnd: Long,
        zoneId: ZoneId,
        distractionPackages: Set<String>
    ): CachedDailyUsageEntity {
        val events = queryRawActivityEvents(usm, dayStart, dayEnd)
        var totalSec = 0L
        var distractionSec = 0L
        val perAppDistraction = mutableMapOf<String, Long>()
        val hourlyDistraction = mutableMapOf<Int, Long>()
        val hourlyTotal = mutableMapOf<Int, Long>()

        var activePkg: String? = null
        var activeStart = 0L

        fun record(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg.isBlank() || pkg == context.packageName || pkg in cachedIgnoredPackages) return
            val s = maxOf(rawStart, dayStart)
            val e = minOf(rawEnd, dayEnd, rawStart + 6 * 3600_000L)
            if (e <= s) return
            val isDist = pkg in distractionPackages
            var cursor = s
            while (cursor < e) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                val segEnd = minOf(e, nextHour)
                val delta = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                if (delta > 0L) {
                    totalSec += delta
                    hourlyTotal[zdt.hour] = (hourlyTotal[zdt.hour] ?: 0L) + delta
                    if (isDist) {
                        distractionSec += delta
                        perAppDistraction[pkg] = (perAppDistraction[pkg] ?: 0L) + delta
                        hourlyDistraction[zdt.hour] = (hourlyDistraction[zdt.hour] ?: 0L) + delta
                    }
                }
                cursor = if (segEnd > cursor) segEnd else cursor + 1000L
            }
        }

        for (ev in events) {
            when (ev.eventType) {
                RawActivityEventType.ACTIVITY_RESUMED -> {
                    val prev = activePkg
                    if (prev != null && activeStart > 0L && prev != ev.packageName) {
                        record(prev, activeStart, ev.timestampMillis)
                        activePkg = ev.packageName
                        activeStart = ev.timestampMillis
                    } else if (prev == null) {
                        activePkg = ev.packageName
                        activeStart = ev.timestampMillis
                    }
                }
                RawActivityEventType.ACTIVITY_PAUSED, RawActivityEventType.ACTIVITY_STOPPED -> {
                    if (activePkg == ev.packageName && activeStart > 0L) {
                        record(ev.packageName, activeStart, ev.timestampMillis)
                        activePkg = null
                        activeStart = 0L
                    }
                }
                RawActivityEventType.SCREEN_NON_INTERACTIVE -> {
                    val prev = activePkg
                    if (prev != null && activeStart > 0L) {
                        record(prev, activeStart, ev.timestampMillis)
                        activePkg = null
                        activeStart = 0L
                    }
                }
                RawActivityEventType.KEYGUARD_HIDDEN -> Unit
            }
        }
        val openPkg = activePkg
        if (openPkg != null && activeStart > 0L) {
            record(openPkg, activeStart, dayEnd)
        }

        return CachedDailyUsageEntity(
            dateKey = dateKey,
            totalScreenSeconds = totalSec,
            distractionSeconds = distractionSec,
            perAppDistractionJson = encodeStringLongMap(perAppDistraction),
            hourlyDistractionJson = encodeIntLongMap(hourlyDistraction),
            hourlyTotalJson = encodeIntLongMap(hourlyTotal),
            cachedAtMillis = System.currentTimeMillis()
        )
    }

    private fun queryRawActivityEvents(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long
    ): List<RawActivityEvent> {
        val list = ArrayList<RawActivityEvent>(256)
        runCatching {
            val usageEvents = usm.queryEvents(startMillis, endMillis)
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val mapped = when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> RawActivityEventType.ACTIVITY_RESUMED
                    UsageEvents.Event.ACTIVITY_PAUSED -> RawActivityEventType.ACTIVITY_PAUSED
                    UsageEvents.Event.ACTIVITY_STOPPED -> RawActivityEventType.ACTIVITY_STOPPED
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawActivityEventType.SCREEN_NON_INTERACTIVE
                    UsageEvents.Event.KEYGUARD_HIDDEN -> RawActivityEventType.KEYGUARD_HIDDEN
                    else -> null
                }
                if (mapped != null) {
                    list.add(
                        RawActivityEvent(
                            packageName = event.packageName.orEmpty(),
                            eventType = mapped,
                            timestampMillis = event.timeStamp
                        )
                    )
                }
            }
        }
        return list
    }

    private fun discoverIgnoredSystemPackages(): Set<String> {
        val ignored = mutableSetOf("com.android.systemui", "android", "com.android.settings")
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            context.packageManager.queryIntentActivities(homeIntent, 0).forEach { info ->
                info.activityInfo?.packageName?.let { ignored.add(it) }
            }
        }
        return ignored
    }

    // Minimal zero-dependency map serializers (safe for R8 & JVM unit tests)
    private fun encodeStringLongMap(map: Map<String, Long>): String {
        if (map.isEmpty()) return ""
        return map.entries.joinToString("\n") { "${it.key}=${it.value}" }
    }

    private fun decodeStringLongMap(raw: String): Map<String, Long> {
        if (raw.isBlank() || raw == "{}") return emptyMap()
        val out = mutableMapOf<String, Long>()
        raw.lineSequence().forEach { line ->
            val idx = line.lastIndexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx)
                val v = line.substring(idx + 1).toLongOrNull() ?: return@forEach
                out[k] = v
            }
        }
        return out
    }

    private fun encodeIntLongMap(map: Map<Int, Long>): String {
        if (map.isEmpty()) return ""
        return map.entries.joinToString(",") { "${it.key}:${it.value}" }
    }

    private fun decodeIntLongMap(raw: String): Map<Int, Long> {
        if (raw.isBlank() || raw == "{}") return emptyMap()
        val out = mutableMapOf<Int, Long>()
        raw.split(',').forEach { pair ->
            val idx = pair.indexOf(':')
            if (idx > 0) {
                val k = pair.substring(0, idx).toIntOrNull() ?: return@forEach
                val v = pair.substring(idx + 1).toLongOrNull() ?: return@forEach
                out[k] = v
            }
        }
        return out
    }
}
