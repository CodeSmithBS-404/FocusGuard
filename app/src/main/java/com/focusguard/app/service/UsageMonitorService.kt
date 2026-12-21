package com.focusguard.app.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.domain.alarm.TaskReminderReceiver
import com.focusguard.app.domain.monitor.MonitorAction
import com.focusguard.app.domain.monitor.SessionTracker
import com.focusguard.app.worker.BedtimeGuardWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime

class UsageMonitorService : LifecycleService() {

    private val sessionTracker = SessionTracker()
    private var lastForegroundPackage: String? = null
    private var pendingScreenOnSeconds: Long = 0L
    private var pendingDistractionSeconds = mutableMapOf<String, Long>()
    private var lastFlushMillis: Long = System.currentTimeMillis()
    private var strictBlockedLastPkg: String? = null

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true

        val notification = NotificationHelper.buildMonitorForegroundNotification(
            context = this,
            statusText = "Monitoring distraction sessions calmly"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIF_ID_MONITOR,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_MONITOR, notification)
        }

        val container = (application as FocusGuardApplication).container

        // Connect scheduled task reminders to immediate overlay when scrolling
        TaskReminderReceiver.taskDueListener = { title, subject ->
            if (_activeDistractionApp.value != null) {
                container.overlayManager.showTaskDueOverlay(title, subject)
            }
        }

        startMonitoringLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        _activeDistractionApp.value = null
        TaskReminderReceiver.taskDueListener = null
    }

    private fun startMonitoringLoop() {
        val container = (application as FocusGuardApplication).container
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        lifecycleScope.launch(Dispatchers.IO) {
            val pollSeconds = 4L
            while (isActive) {
                delay(pollSeconds * 1000L)

                val interactive = pm.isInteractive
                val settings = container.preferencesRepository.settings.first()

                // 20-20-20 eye-strain check
                if (settings.eyeCareEnabled && sessionTracker.onScreenTick(pollSeconds, interactive)) {
                    NotificationHelper.showEyeCareNotification(this@UsageMonitorService)
                }

                if (!interactive) {
                    _activeDistractionApp.value = null
                    strictBlockedLastPkg = null
                    flushUsageLogs()
                    continue
                }

                pendingScreenOnSeconds += pollSeconds

                if (!PermissionHelper.hasUsageAccess(this@UsageMonitorService)) {
                    continue
                }

                val now = System.currentTimeMillis()
                val fgPkg = queryForegroundPackage(usm, now) ?: lastForegroundPackage
                if (fgPkg != null) {
                    lastForegroundPackage = fgPkg
                }

                if (fgPkg == null || fgPkg == packageName) {
                    _activeDistractionApp.value = null
                    strictBlockedLastPkg = null
                    flushUsageLogsIfDue(now)
                    continue
                }

                val appLimit = container.appLimitRepository.getAppLimit(fgPkg)
                if (appLimit == null || !appLimit.isDistractionApp) {
                    _activeDistractionApp.value = null
                    strictBlockedLastPkg = null
                    sessionTracker.pruneExpired(now, settings.cooldownMinutes)
                    flushUsageLogsIfDue(now)
                    continue
                }

                _activeDistractionApp.value = fgPkg

                // Check Strict Study Lock or Bedtime Wind-Down Guard
                val bedtimeActive = settings.bedtimeGuardEnabled && isBedtimeWindDownNow(
                    settings.bedtimeHour,
                    settings.bedtimeMinute
                )
                if (settings.strictStudyLockActive || bedtimeActive) {
                    if (strictBlockedLastPkg != fgPkg) {
                        strictBlockedLastPkg = fgPkg
                        val reason = if (settings.strictStudyLockActive) {
                            "A Pomodoro focus session is currently active. Stay locked in!"
                        } else {
                            "Bedtime wind-down is active to protect your sleep."
                        }
                        container.overlayManager.showStrictStudyBlock(appLimit.appName, reason)
                    }
                    continue
                } else {
                    strictBlockedLastPkg = null
                }

                pendingDistractionSeconds[fgPkg] = (pendingDistractionSeconds[fgPkg] ?: 0L) + pollSeconds
                val todaySeconds = container.usageLogRepository.getTodayAppDistractionSeconds(fgPkg) +
                    (pendingDistractionSeconds[fgPkg] ?: 0L)

                val action = sessionTracker.onDistractionForeground(
                    packageName = fgPkg,
                    nowMillis = now,
                    deltaSeconds = pollSeconds,
                    softLimitMinutes = appLimit.softLimitMinutes,
                    hardLimitMinutes = appLimit.hardLimitMinutes,
                    dailyCapMinutes = appLimit.dailyCapMinutes,
                    todayTotalSeconds = todaySeconds,
                    cooldownMinutes = appLimit.cooldownMinutes,
                    intentionalLaunchEnabled = settings.intentionalLaunchEnabled
                )

                when (action) {
                    is MonitorAction.ShowIntentionalLaunch -> {
                        container.overlayManager.showIntentionalLaunchPrompt(appLimit.appName) { mins ->
                            sessionTracker.setIntendedLimit(fgPkg, mins)
                        }
                    }

                    is MonitorAction.ShowSoftNudge -> {
                        container.overlayManager.showSoftNudge(appLimit.appName, action.elapsedMinutes)
                    }

                    is MonitorAction.ShowHardIntervention -> {
                        val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                        val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                        val reason = if (action.dailyCapReached) {
                            "Daily cap (${appLimit.dailyCapMinutes}m) reached"
                        } else {
                            "Continuous session limit reached"
                        }
                        container.overlayManager.showMindfulIntervention(
                            appName = appLimit.appName,
                            elapsedMinutes = action.elapsedMinutes,
                            reasonLabel = reason,
                            nextTaskTitle = nextTask?.title ?: "No pending study tasks",
                            pinnedNoteTitle = pinnedNote?.title ?: "Pin a Study Note in FocusGuard",
                            pinnedNoteBody = pinnedNote?.content
                                ?: "Use Notes → Pin as Study Focus to pull your goals here.",
                            onSnooze = {
                                sessionTracker.snooze(fgPkg, durationMinutes = 5)
                            }
                        )
                    }

                    MonitorAction.None -> Unit
                }

                flushUsageLogsIfDue(now)
            }
        }
    }

    private fun isBedtimeWindDownNow(bedtimeHour: Int, bedtimeMinute: Int): Boolean {
        val bedtime = LocalTime.of(bedtimeHour, bedtimeMinute)
        val start = bedtime.minusMinutes(60)
        return BedtimeGuardWorker.isWithinWindDownWindow(LocalTime.now(), start, bedtime)
    }

    private fun queryForegroundPackage(usm: UsageStatsManager, now: Long): String? {
        val events = usm.queryEvents(now - 12_000L, now)
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                event.timeStamp >= latestTime
            ) {
                latestTime = event.timeStamp
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }

    private suspend fun flushUsageLogsIfDue(now: Long) {
        if (now - lastFlushMillis >= 30_000L) {
            flushUsageLogs()
            lastFlushMillis = now
        }
    }

    private suspend fun flushUsageLogs() {
        val container = (application as FocusGuardApplication).container
        if (pendingScreenOnSeconds > 0L) {
            container.usageLogRepository.recordUsage(
                packageName = "screen_total",
                durationSeconds = pendingScreenOnSeconds,
                logType = UsageLogType.SCREEN_ON
            )
            pendingScreenOnSeconds = 0L
        }
        if (pendingDistractionSeconds.isNotEmpty()) {
            val snapshot = pendingDistractionSeconds.toMap()
            pendingDistractionSeconds.clear()
            snapshot.forEach { (pkg, secs) ->
                container.usageLogRepository.recordUsage(
                    packageName = pkg,
                    durationSeconds = secs,
                    logType = UsageLogType.DISTRACTION
                )
            }
        }
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeDistractionApp = MutableStateFlow<String?>(null)
        val activeDistractionApp: StateFlow<String?> = _activeDistractionApp.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, UsageMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, UsageMonitorService::class.java)
            context.stopService(intent)
        }
    }
}
