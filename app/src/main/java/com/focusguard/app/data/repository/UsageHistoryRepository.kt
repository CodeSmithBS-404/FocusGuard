package com.focusguard.app.data.repository

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.domain.history.AggregatedUsageHistory
import com.focusguard.app.domain.history.RawActivityEvent
import com.focusguard.app.domain.history.RawActivityEventType
import com.focusguard.app.domain.history.RawEventType
import com.focusguard.app.domain.history.RawUsageEvent
import com.focusguard.app.domain.history.TodayActivityAggregator
import com.focusguard.app.domain.history.TodayActivitySummary
import com.focusguard.app.domain.history.UsageHistoryAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class SyncedUsageSnapshot(
    val history: AggregatedUsageHistory = AggregatedUsageHistory(),
    val todayActivity: TodayActivitySummary = TodayActivitySummary(),
    val lastSyncedAtMillis: Long = 0L,
    val appLabels: Map<String, String> = emptyMap()
)

class UsageHistoryRepository(
    private val context: Context,
    private val appLimitRepository: AppLimitRepository
) {
    private val _snapshot = MutableStateFlow(SyncedUsageSnapshot())
    val snapshot: StateFlow<SyncedUsageSnapshot> = _snapshot.asStateFlow()

    private val cachedIgnoredPackages: Set<String> by lazy { discoverIgnoredSystemPackages() }

    suspend fun syncFromSystem(whitelistedStudyApps: Set<String> = emptySet()): SyncedUsageSnapshot =
        withContext(Dispatchers.IO) {
            if (!PermissionHelper.hasUsageAccess(context)) {
                return@withContext _snapshot.value
            }

            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val zoneId = ZoneId.systemDefault()
            val startMillis = LocalDate.now(zoneId).minusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()

            val rawEvents = ArrayList<RawUsageEvent>(512)
            val activityEvents = ArrayList<RawActivityEvent>(512)
            runCatching {
                val usageEvents = usm.queryEvents(startMillis, now)
                val event = UsageEvents.Event()
                while (usageEvents.hasNextEvent()) {
                    usageEvents.getNextEvent(event)
                    val pkg = event.packageName.orEmpty()
                    val ts = event.timeStamp
                    val mappedHistory = when (event.eventType) {
                        UsageEvents.Event.ACTIVITY_RESUMED -> RawEventType.ACTIVITY_RESUMED
                        UsageEvents.Event.ACTIVITY_PAUSED -> RawEventType.ACTIVITY_PAUSED
                        UsageEvents.Event.ACTIVITY_STOPPED -> RawEventType.ACTIVITY_STOPPED
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawEventType.SCREEN_NON_INTERACTIVE
                        else -> null
                    }
                    if (mappedHistory != null && pkg.isNotBlank()) {
                        rawEvents.add(RawUsageEvent(pkg, mappedHistory, ts))
                    }
                    val mappedActivity = when (event.eventType) {
                        UsageEvents.Event.ACTIVITY_RESUMED -> RawActivityEventType.ACTIVITY_RESUMED
                        UsageEvents.Event.ACTIVITY_PAUSED -> RawActivityEventType.ACTIVITY_PAUSED
                        UsageEvents.Event.ACTIVITY_STOPPED -> RawActivityEventType.ACTIVITY_STOPPED
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawActivityEventType.SCREEN_NON_INTERACTIVE
                        UsageEvents.Event.KEYGUARD_HIDDEN -> RawActivityEventType.KEYGUARD_HIDDEN
                        else -> null
                    }
                    if (mappedActivity != null) {
                        activityEvents.add(RawActivityEvent(pkg, mappedActivity, ts))
                    }
                }
            }

            val distractionApps = appLimitRepository.getDistractionApps()
            val distractionPackages = distractionApps.map { it.packageName }.toSet()
            val labels = distractionApps.associate { it.packageName to it.appName }

            val history = UsageHistoryAggregator.aggregate(
                events = rawEvents,
                nowMillis = now,
                zoneId = zoneId,
                ownPackageName = context.packageName,
                distractionPackages = distractionPackages,
                ignoredPackages = cachedIgnoredPackages
            )

            val todayActivity = TodayActivityAggregator.aggregate(
                events = activityEvents,
                nowMillis = now,
                zoneId = zoneId,
                ownPackageName = context.packageName,
                distractionPackages = distractionPackages,
                ignoredPackages = cachedIgnoredPackages,
                whitelistedStudyApps = whitelistedStudyApps
            )

            val resolvedLabels = labels.toMutableMap()
            val pm = context.packageManager
            val packagesToLabel = buildSet {
                history.weeklyTopDistractionApps.forEach { add(it.packageName) }
                todayActivity.usedApps.forEach { add(it.packageName) }
                todayActivity.timeline.forEach { add(it.packageName) }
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

            val updated = SyncedUsageSnapshot(
                history = history,
                todayActivity = todayActivity,
                lastSyncedAtMillis = now,
                appLabels = resolvedLabels
            )
            _snapshot.value = updated
            updated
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
}
