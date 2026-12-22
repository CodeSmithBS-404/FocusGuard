package com.focusguard.app.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import com.focusguard.app.domain.ear.EarAction
import com.focusguard.app.domain.ear.EarSafetyEngine
import com.focusguard.app.domain.extreme.ExtremeSafetyPolicy
import com.focusguard.app.domain.history.RawEventType
import com.focusguard.app.domain.history.RawUsageEvent
import com.focusguard.app.domain.history.UsageHistoryAggregator
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import com.focusguard.app.domain.monitor.MonitorAction
import com.focusguard.app.domain.monitor.SessionTracker
import com.focusguard.app.domain.rewards.StudyUnlockEngine
import com.focusguard.app.widget.FocusGuardWidgetProvider
import com.focusguard.app.worker.BedtimeGuardWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class UsageMonitorService : LifecycleService() {

    private val sessionTracker = SessionTracker()
    private val earSafetyEngine = EarSafetyEngine()

    @Volatile
    private var isScreenInteractive: Boolean = true
    @Volatile
    private var currentForegroundPackage: String? = null
    private var lastEventPollMillis: Long = 0L

    private var pendingScreenOnSeconds: Long = 0L
    private var pendingDistractionSeconds = mutableMapOf<String, Long>()
    private var pendingEarnedSpentSeconds: Long = 0L
    private var pendingSafeEarSec: Long = 0L
    private var pendingCautionEarSec: Long = 0L
    private var pendingDangerEarSec: Long = 0L
    private var pendingHighVolAlerts: Boolean = false

    private var lastFlushMillis: Long = System.currentTimeMillis()
    private var strictBlockedLastPkg: String? = null
    private var screenLoopJob: Job? = null
    private var earLoopJob: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = System.currentTimeMillis()
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    sessionTracker.onScreenStateChanged(false, now)
                    currentForegroundPackage = null
                    strictBlockedLastPkg = null
                    _activeDistractionApp.value = null
                    LiveMonitorBridge.update {
                        it.copy(
                            isScreenInteractive = false,
                            currentPackageName = null,
                            currentAppName = null,
                            activeDistractionPackage = null,
                            activeSessionElapsedSeconds = 0L,
                            lastUpdatedMillis = now
                        )
                    }
                    screenLoopJob?.cancel()
                    screenLoopJob = null
                    lifecycleScope.launch(Dispatchers.IO) { flushBatchedLogs(now) }
                }

                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    sessionTracker.onScreenStateChanged(true, now)
                    LiveMonitorBridge.update {
                        it.copy(isScreenInteractive = true, lastUpdatedMillis = now)
                    }
                    ensureScreenPollingLoop()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        LiveMonitorBridge.update { it.copy(isServiceRunning = true) }

        val notification = NotificationHelper.buildMonitorForegroundNotification(
            context = this,
            statusText = "Protecting focus & ear health calmly"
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
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenInteractive = pm.isInteractive

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        container.headphoneMonitor.start()

        // Hook opt-in FocusAccessibilityService for ~0.1s instant detection
        LiveMonitorBridge.onInstantForegroundChanged = { pkg ->
            if (pkg != currentForegroundPackage) {
                lifecycleScope.launch(Dispatchers.IO) { flushBatchedLogs(System.currentTimeMillis()) }
            }
            currentForegroundPackage = pkg
            strictBlockedLastPkg = null
            lifecycleScope.launch(Dispatchers.IO) { evaluateForeground(deltaSeconds = 0L) }
        }

        // Hook Task Due reminder overlay (plus Force-Exit option) when inside a distraction app
        TaskReminderReceiver.taskDueListener = { title, subject ->
            val activePkg = _activeDistractionApp.value
            if (activePkg != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    val settings = container.preferencesRepository.settings.first()
                    if (settings.normalModeAutoForceExit) {
                        val pinned = container.studyNoteRepository.getPinnedFocusNote()
                        container.overlayManager.showAutoForceExitCountdown(
                            appName = resolveAppLabel(activePkg, container),
                            reasonLabel = "Study reminder due: $title",
                            nextTaskTitle = title,
                            pinnedNoteTitle = pinned?.title ?: "Today's Study Focus",
                            countdownSeconds = 5
                        )
                    } else {
                        container.overlayManager.showTaskDueOverlay(title, subject)
                    }
                }
            }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            container.usageHistoryRepository.syncFromSystem()
        }

        if (isScreenInteractive) {
            primeInitialForeground()
            ensureScreenPollingLoop()
        }
        startEarHealthLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        _activeDistractionApp.value = null
        LiveMonitorBridge.update {
            it.copy(
                isServiceRunning = false,
                activeDistractionPackage = null,
                detectionSource = "Stopped"
            )
        }
        LiveMonitorBridge.onInstantForegroundChanged = null
        TaskReminderReceiver.taskDueListener = null
        screenLoopJob?.cancel()
        earLoopJob?.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        val container = (application as FocusGuardApplication).container
        container.headphoneMonitor.stop()
    }

    private fun primeInitialForeground() {
        if (!PermissionHelper.hasUsageAccess(this)) return
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val lookbackStart = now - 2 * 60 * 60 * 1000L
        val events = readRawEvents(usm, lookbackStart, now)
        currentForegroundPackage = UsageHistoryAggregator.resolveForegroundFromEvents(events, null)
        lastEventPollMillis = now
    }

    private fun ensureScreenPollingLoop() {
        if (screenLoopJob?.isActive == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        screenLoopJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive && isScreenInteractive && pm.isInteractive) {
                val usingInstant = LiveMonitorBridge.accessibilityConnected.value
                val delaySeconds = when {
                    _activeDistractionApp.value != null -> 2L
                    usingInstant -> 10L
                    else -> 5L
                }
                delay(delaySeconds * 1000L)
                if (!pm.isInteractive || !isScreenInteractive) break
                evaluateForeground(deltaSeconds = delaySeconds)
            }
        }
    }

    private suspend fun evaluateForeground(deltaSeconds: Long) {
        val container = (application as FocusGuardApplication).container
        val now = System.currentTimeMillis()
        val settings = container.preferencesRepository.settings.first()

        val extremeActive = if (settings.extremeModeActive && now >= settings.extremeModeEndsAtMillis) {
            container.preferencesRepository.setExtremeMode(active = false)
            container.headphoneMonitor.releaseAudioKillSwitch()
            false
        } else {
            settings.extremeModeActive
        }

        if (deltaSeconds > 0L && settings.eyeCareEnabled && sessionTracker.onScreenTick(deltaSeconds, true)) {
            NotificationHelper.showEyeCareNotification(this@UsageMonitorService)
        }
        if (deltaSeconds > 0L) {
            pendingScreenOnSeconds += deltaSeconds
        }

        if (!PermissionHelper.hasUsageAccess(this@UsageMonitorService)) {
            LiveMonitorBridge.update {
                it.copy(
                    currentPackageName = null,
                    currentAppName = "Usage Access Needed",
                    detectionSource = "Permission missing",
                    lastUpdatedMillis = now
                )
            }
            return
        }

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val startQuery = if (lastEventPollMillis > 0L && (now - lastEventPollMillis) < 3 * 3600_000L) {
            lastEventPollMillis - 1000L
        } else {
            now - 2 * 60 * 60 * 1000L
        }
        val events = readRawEvents(usm, startQuery, now)
        val resolvedPkg = UsageHistoryAggregator.resolveForegroundFromEvents(events, currentForegroundPackage)
        lastEventPollMillis = now

        if (resolvedPkg != currentForegroundPackage) {
            flushBatchedLogs(now)
            currentForegroundPackage = resolvedPkg
            strictBlockedLastPkg = null
        }

        val fgPkg = currentForegroundPackage
        val resolvedLabel = fgPkg?.let { resolveAppLabel(it, container) }

        LiveMonitorBridge.update {
            it.copy(
                isServiceRunning = true,
                isScreenInteractive = true,
                currentPackageName = fgPkg,
                currentAppName = resolvedLabel ?: "Idle / Home",
                detectionSource = "UsageEvents (Stateful)",
                lastUpdatedMillis = now
            )
        }

        if (fgPkg == null || fgPkg == packageName) {
            _activeDistractionApp.value = null
            LiveMonitorBridge.update {
                it.copy(activeDistractionPackage = null, activeSessionElapsedSeconds = 0L)
            }
            flushIfDue(now)
            return
        }

        if (ExtremeSafetyPolicy.isAlwaysWhitelisted(fgPkg, packageName, settings.whitelistedStudyApps)) {
            _activeDistractionApp.value = null
            strictBlockedLastPkg = null
            flushIfDue(now)
            return
        }

        val appLimit = container.appLimitRepository.getAppLimit(fgPkg)
        if (appLimit == null || !appLimit.isDistractionApp) {
            _activeDistractionApp.value = null
            strictBlockedLastPkg = null
            sessionTracker.pruneExpired(now, settings.cooldownMinutes)
            LiveMonitorBridge.update {
                it.copy(activeDistractionPackage = null, activeSessionElapsedSeconds = 0L)
            }
            flushIfDue(now)
            return
        }

        _activeDistractionApp.value = fgPkg

        // Priority 1: Extreme Measures Mode (Zero Snooze + Immediate Force-Exit)
        if (extremeActive) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                if (settings.extremeAudioKillEnabled) {
                    container.headphoneMonitor.activateAudioKillSwitch(durationMillis = 15_000L)
                }
                val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                val minsLeft = TimeUnit.MILLISECONDS.toMinutes(
                    (settings.extremeModeEndsAtMillis - now).coerceAtLeast(0L)
                ).coerceAtLeast(1L)
                val sentHome = FocusAccessibilityService.sendUserHome()
                if (!sentHome) container.overlayManager.forceExitToFocusGuard("study")
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = "Extreme Mode hard-lock is active. Emergency/Study apps remain unlocked.",
                    allowSnooze = false,
                    isExtreme = true,
                    remainingLabel = "${minsLeft}m remaining",
                    pinnedNoteTitle = pinnedNote?.title,
                    pinnedNoteBody = pinnedNote?.content
                )
            }
            return
        }

        // Priority 2: Study-to-Unlock balance == 0
        if (StudyUnlockEngine.isSocialLockedByBalance(settings.studyToUnlockEnabled, settings.earnedBreakSeconds - pendingEarnedSpentSeconds)) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = "Earned break balance is 0m. Complete a Pomodoro or study task to unlock social time!",
                    allowSnooze = false,
                    isExtreme = false
                )
            }
            return
        }

        // Priority 3: Strict Study Lock (Pomodoro) or Bedtime Wind-Down Guard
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
                    "Bedtime wind-down is active to protect your melatonin & deep sleep."
                }
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = reason,
                    allowSnooze = false,
                    isExtreme = false
                )
            }
            return
        } else {
            strictBlockedLastPkg = null
        }

        if (deltaSeconds > 0L) {
            pendingDistractionSeconds[fgPkg] = (pendingDistractionSeconds[fgPkg] ?: 0L) + deltaSeconds
            if (settings.studyToUnlockEnabled) {
                pendingEarnedSpentSeconds += deltaSeconds
            }
        }

        val todayHistorySec = container.usageHistoryRepository.snapshot.value.history.todayPerAppSeconds[fgPkg] ?: 0L
        val todaySeconds = maxOf(
            todayHistorySec,
            container.usageLogRepository.getTodayAppDistractionSeconds(fgPkg) +
                (pendingDistractionSeconds[fgPkg] ?: 0L)
        )

        val action = sessionTracker.onDistractionForeground(
            packageName = fgPkg,
            nowMillis = now,
            deltaSeconds = deltaSeconds,
            softLimitMinutes = appLimit.softLimitMinutes,
            hardLimitMinutes = appLimit.hardLimitMinutes,
            dailyCapMinutes = appLimit.dailyCapMinutes,
            todayTotalSeconds = todaySeconds,
            cooldownMinutes = appLimit.cooldownMinutes,
            intentionalLaunchEnabled = settings.intentionalLaunchEnabled
        )

        LiveMonitorBridge.update {
            it.copy(
                activeDistractionPackage = fgPkg,
                activeSessionElapsedSeconds = sessionTracker.getElapsedSeconds(fgPkg)
            )
        }

        when (action) {
            is MonitorAction.ShowIntentionalLaunch -> {
                container.overlayManager.showIntentionalLaunchPrompt(appLimit.appName) { mins ->
                    sessionTracker.setIntendedLimit(fgPkg, mins)
                }
            }

            is MonitorAction.ShowSoftNudge -> {
                NotificationHelper.showScrollWarningNotification(this, appLimit.appName, action.elapsedMinutes)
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
                NotificationHelper.showScrollWarningNotification(this, appLimit.appName, action.elapsedMinutes)

                if (settings.normalModeAutoForceExit) {
                    container.overlayManager.showAutoForceExitCountdown(
                        appName = appLimit.appName,
                        reasonLabel = reason,
                        nextTaskTitle = nextTask?.title ?: "No pending study tasks",
                        pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                        countdownSeconds = 5
                    )
                } else {
                    container.overlayManager.showMindfulIntervention(
                        appName = appLimit.appName,
                        elapsedMinutes = action.elapsedMinutes,
                        reasonLabel = reason,
                        nextTaskTitle = nextTask?.title ?: "No pending study tasks",
                        pinnedNoteTitle = pinnedNote?.title ?: "Pin a Study Note in FocusGuard",
                        pinnedNoteBody = pinnedNote?.content
                            ?: "Use Notes → Pin as Study Focus to pull your goals here.",
                        allowSnooze = true,
                        onSnooze = {
                            sessionTracker.snooze(fgPkg, durationMinutes = 5)
                        }
                    )
                }
            }

            MonitorAction.None -> Unit
        }

        flushIfDue(now)
    }

    private fun startEarHealthLoop() {
        val container = (application as FocusGuardApplication).container
        earLoopJob?.cancel()
        earLoopJob = lifecycleScope.launch(Dispatchers.IO) {
            val tickSec = 5L
            while (isActive) {
                delay(tickSec * 1000L)
                val settings = container.preferencesRepository.settings.first()
                container.headphoneMonitor.updateRules(
                    autoSafeVolume = settings.autoSafeVolumeEnabled,
                    safeCapPercent = settings.safeVolumeCapPercent
                )
                val audio = container.headphoneMonitor.refreshState(enforceVolumeRules = settings.autoSafeVolumeEnabled)

                if (!settings.earGuardEnabled) continue

                val result = earSafetyEngine.onAudioTick(
                    nowMillis = System.currentTimeMillis(),
                    deltaSeconds = tickSec,
                    headphonesConnected = audio.isHeadphonesConnected,
                    isAudioPlaying = audio.isAudioPlaying,
                    volumePercent = audio.volumePercent,
                    extremeEarGuardEnabled = settings.extremeEarGuardEnabled,
                    forceCooldownEnabled = settings.forceEarRestCooldownEnabled
                )
                container.headphoneMonitor.updateContinuousMinutes((result.continuousListeningSec / 60L).toInt())

                pendingSafeEarSec += result.safeDeltaSec
                pendingCautionEarSec += result.cautionDeltaSec
                pendingDangerEarSec += result.dangerDeltaSec

                when (val earAction = result.action) {
                    is EarAction.HighVolumeWarning -> {
                        pendingHighVolAlerts = true
                        val msg = "Listening at ${earAction.volumePercent}% volume risks hearing strain. Lower below 60%."
                        NotificationHelper.showEarHealthNotification(
                            this@UsageMonitorService,
                            "High Volume Hearing Risk",
                            msg
                        )
                        if (isScreenInteractive) {
                            container.overlayManager.showEarSafetyOverlay(
                                title = "Volume at ${earAction.volumePercent}%",
                                message = msg,
                                isDanger = true,
                                showBluetoothDisconnect = audio.isHeadphonesConnected
                            )
                        }
                    }

                    is EarAction.EarRestBreakAlert -> {
                        container.soundscapeEngine.pauseForEarRest()
                        val msg = "You've listened continuously for ${earAction.continuousMinutes}m. Take a 10-minute quiet break (WHO 60/60 rule)."
                        NotificationHelper.showEarHealthNotification(
                            this@UsageMonitorService,
                            "Ear Rest Break Recommended",
                            msg
                        )
                        if (isScreenInteractive) {
                            container.overlayManager.showEarSafetyOverlay(
                                title = "${earAction.continuousMinutes}m Continuous Listening",
                                message = msg,
                                isDanger = false,
                                showBluetoothDisconnect = audio.isHeadphonesConnected
                            )
                        }
                    }

                    is EarAction.ForceEarCooldownCutoff -> {
                        pendingHighVolAlerts = true
                        container.soundscapeEngine.pauseForEarRest()
                        val cooldownMillis = earAction.cooldownMinutes * 60_000L
                        container.preferencesRepository.setEarRestEndsAt(
                            System.currentTimeMillis() + cooldownMillis
                        )
                        container.headphoneMonitor.activateAudioKillSwitch(cooldownMillis)
                        NotificationHelper.showEarHealthNotification(
                            this@UsageMonitorService,
                            "10-Min Ear Rest Cutoff Active",
                            earAction.reason
                        )
                        if (isScreenInteractive) {
                            container.overlayManager.showEarSafetyOverlay(
                                title = "Audio Paused for Ear Rest",
                                message = earAction.reason,
                                isDanger = true,
                                showBluetoothDisconnect = audio.isHeadphonesConnected
                            )
                        }
                    }

                    EarAction.None -> Unit
                }

                flushIfDue(System.currentTimeMillis())
            }
        }
    }

    private fun readRawEvents(usm: UsageStatsManager, startMillis: Long, endMillis: Long): List<RawUsageEvent> {
        val list = ArrayList<RawUsageEvent>(32)
        runCatching {
            val events = usm.queryEvents(startMillis, endMillis)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val mapped = when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> RawEventType.ACTIVITY_RESUMED
                    UsageEvents.Event.ACTIVITY_PAUSED -> RawEventType.ACTIVITY_PAUSED
                    UsageEvents.Event.ACTIVITY_STOPPED -> RawEventType.ACTIVITY_STOPPED
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawEventType.SCREEN_NON_INTERACTIVE
                    else -> null
                } ?: continue
                val pkg = event.packageName ?: continue
                list.add(RawUsageEvent(pkg, mapped, event.timeStamp))
            }
        }
        return list
    }

    private suspend fun resolveAppLabel(packageName: String, container: com.focusguard.app.core.di.AppContainer): String {
        container.appLimitRepository.getAppLimit(packageName)?.appName?.let { return it }
        return runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
    }

    private fun isBedtimeWindDownNow(bedtimeHour: Int, bedtimeMinute: Int): Boolean {
        val bedtime = LocalTime.of(bedtimeHour, bedtimeMinute)
        val start = bedtime.minusMinutes(60)
        return BedtimeGuardWorker.isWithinWindDownWindow(LocalTime.now(), start, bedtime)
    }

    private suspend fun flushIfDue(now: Long) {
        if (now - lastFlushMillis >= 60_000L) {
            flushBatchedLogs(now)
        }
    }

    private suspend fun flushBatchedLogs(now: Long) {
        lastFlushMillis = now
        val container = (application as FocusGuardApplication).container

        if (pendingScreenOnSeconds > 0L) {
            val sec = pendingScreenOnSeconds
            pendingScreenOnSeconds = 0L
            container.usageLogRepository.recordUsage("screen_total", sec, UsageLogType.SCREEN_ON)
        }
        if (pendingDistractionSeconds.isNotEmpty()) {
            val snapshot = pendingDistractionSeconds.toMap()
            pendingDistractionSeconds.clear()
            snapshot.forEach { (pkg, secs) ->
                container.usageLogRepository.recordUsage(pkg, secs, UsageLogType.DISTRACTION)
            }
        }
        if (pendingEarnedSpentSeconds > 0L) {
            val spent = pendingEarnedSpentSeconds
            pendingEarnedSpentSeconds = 0L
            container.preferencesRepository.adjustEarnedBreakSeconds(-spent)
        }
        if (pendingSafeEarSec > 0L || pendingCautionEarSec > 0L || pendingDangerEarSec > 0L || pendingHighVolAlerts) {
            val s = pendingSafeEarSec
            val c = pendingCautionEarSec
            val d = pendingDangerEarSec
            val alert = pendingHighVolAlerts
            pendingSafeEarSec = 0L
            pendingCautionEarSec = 0L
            pendingDangerEarSec = 0L
            pendingHighVolAlerts = false
            container.earHealthRepository.addListeningDelta(
                safeDeltaSec = s,
                cautionDeltaSec = c,
                dangerDeltaSec = d,
                continuousSessionSec = earSafetyEngine.getContinuousMinutes() * 60L,
                highVolumeAlertTriggered = alert
            )
            FocusGuardWidgetProvider.refreshAll(this)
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
