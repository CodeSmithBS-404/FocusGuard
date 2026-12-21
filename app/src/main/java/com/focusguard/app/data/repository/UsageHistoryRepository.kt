package com.focusguard.app.data.repository

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.domain.history.AggregatedUsageHistory
import com.focusguard.app.domain.history.RawEventType
import com.focusguard.app.domain.history.RawUsageEvent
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

    suspend fun syncFromSystem(): SyncedUsageSnapshot = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasUsageAccess(context)) {
            return@withContext _snapshot.value
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        // Query from slightly before local midnight 6 days ago so sessions crossing midnight are captured
        val startMillis = LocalDate.now(zoneId).minusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val rawEvents = ArrayList<RawUsageEvent>(512)
        runCatching {
            val usageEvents = usm.queryEvents(startMillis, now)
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val mappedType = when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> RawEventType.ACTIVITY_RESUMED
                    UsageEvents.Event.ACTIVITY_PAUSED -> RawEventType.ACTIVITY_PAUSED
                    UsageEvents.Event.ACTIVITY_STOPPED -> RawEventType.ACTIVITY_STOPPED
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawEventType.SCREEN_NON_INTERACTIVE
                    else -> null
                } ?: continue
                val pkg = event.packageName ?: continue
                rawEvents.add(
                    RawUsageEvent(
                        packageName = pkg,
                        eventType = mappedType,
                        timestampMillis = event.timeStamp
                    )
                )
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

        val resolvedLabels = labels.toMutableMap()
        val pm = context.packageManager
        history.weeklyTopDistractionApps.forEach { entry ->
            if (entry.packageName !in resolvedLabels) {
                runCatching {
                    val info = pm.getApplicationInfo(entry.packageName, 0)
                    resolvedLabels[entry.packageName] = pm.getApplicationLabel(info).toString()
                }.onFailure {
                    resolvedLabels[entry.packageName] = entry.packageName.substringAfterLast('.')
                }
            }
        }

        val updated = SyncedUsageSnapshot(
            history = history,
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
