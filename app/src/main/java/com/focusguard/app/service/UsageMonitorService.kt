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
    private var preWarningShownForPkg: String? = null
    private var speedBumpShownForPkg: String? = null
    private var screenLoopJob: Job? = null
    private var earLoopJob: Job? = null
    private var ignoredSystemPackages: Set<String> = emptySet()
    @Volatile
    private var currentTrackingDate: java.time.LocalDate = java.time.LocalDate.now()

    private fun checkMidnightRollover(now: Long, container: com.focusguard.app.core.di.AppContainer) {
        val today = java.time.LocalDate.now()
        if (today != currentTrackingDate) {
            currentTrackingDate = today
            val startOfDayMillis = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            sessionTracker.resetAllDailyState()
            pendingDistractionSeconds.clear()
            pendingScreenOnSeconds = 0L
            pendingEarnedSpentSeconds = 0L
            pendingSafeEarSec = 0L
            pendingCautionEarSec = 0L
            pendingDangerEarSec = 0L
            strictBlockedLastPkg = null
            preWarningShownForPkg = null
            speedBumpShownForPkg = null
            lastEventPollMillis = startOfDayMillis
            container.usageHistoryRepository.resetIfDateChanged(today)
            container.overlayManager.dismissDistractionOverlay()
            lifecycleScope.launch(Dispatchers.IO) {
                container.usageHistoryRepository.syncFromSystem(forceFullRefresh = true)
            }
            LiveMonitorBridge.update {
                it.copy(
                    activeDistractionPackage = null,
                    activeSessionElapsedSeconds = 0L,
                    lastUpdatedMillis = now
                )
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = System.currentTimeMillis()
            val container = (application as FocusGuardApplication).container
            when (intent.action) {
                Intent.ACTION_DATE_CHANGED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> {
                    checkMidnightRollover(now, container)
                }

                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    sessionTracker.onScreenStateChanged(false, now)
                    currentForegroundPackage = null
                    strictBlockedLastPkg = null
                    preWarningShownForPkg = null
                    speedBumpShownForPkg = null
                    _activeDistractionApp.value = null
                    container.overlayManager.dismissDistractionOverlay()
                    container.headphoneMonitor.releaseMediaPause()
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
                    checkMidnightRollover(now, container)
                    sessionTracker.onScreenStateChanged(true, now)
                    container.pomodoroTimerManager.syncFromClock()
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
        currentTrackingDate = java.time.LocalDate.now()
        ignoredSystemPackages = discoverIgnoredPackages()
        LiveMonitorBridge.update { it.copy(isServiceRunning = true) }

        val notification = NotificationHelper.buildMonitorForegroundNotification(
            context = this,
            statusText = "Guard Active · Protecting focus & ear health"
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
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        container.headphoneMonitor.onHeadphonesDisconnected = {
            container.overlayManager.dismissSafeVolumePill()
        }
        container.headphoneMonitor.start()
        lifecycleScope.launch(Dispatchers.IO) {
            val savedWeights = container.preferencesRepository.settings.first().neuralWeightsJson
            if (savedWeights.isNotBlank()) {
                container.neuralEngine.importFromJson(savedWeights)
            }
        }

        // Hook opt-in FocusAccessibilityService for ~0.1s instant detection via synchronized coordinator
        LiveMonitorBridge.onInstantForegroundChanged = { pkg ->
            val elapsed = android.os.SystemClock.elapsedRealtime()
            val changed = LiveMonitorBridge.coordinator.onForegroundDetected(
                packageName = pkg,
                elapsedMs = elapsed,
                fromAccessibility = true,
                accessibilityActive = true
            )
            if (changed) {
                lifecycleScope.launch(Dispatchers.IO) { flushBatchedLogs(System.currentTimeMillis()) }
                currentForegroundPackage = pkg
                strictBlockedLastPkg = null
                preWarningShownForPkg = null
                lifecycleScope.launch(Dispatchers.IO) { evaluateForeground(deltaSeconds = 0L, fromAccessibility = true) }
            }
        }

        // Hook Task Due reminder overlay STRICTLY when inside an actively tracked distraction app
        TaskReminderReceiver.taskDueListener = { title, subject ->
            val activePkg = _activeDistractionApp.value
            if (activePkg != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    val settings = container.preferencesRepository.settings.first()
                    if (settings.autoPauseMediaEnabled) {
                        container.headphoneMonitor.pauseMediaSafely()
                    }
                    if (settings.normalModeAutoForceExit) {
                        val pinned = container.studyNoteRepository.getPinnedFocusNote()
                        container.overlayManager.showAutoForceExitCountdown(
                            appName = resolveAppLabel(activePkg, container),
                            reasonLabel = "Study reminder due: $title",
                            nextTaskTitle = title,
                            pinnedNoteTitle = pinned?.title ?: "Today's Study Focus",
                            backdropStyle = settings.overlayBackdropStyle,
                            countdownSeconds = 5,
                            onDismissed = { container.headphoneMonitor.releaseMediaPause() }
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
        container.overlayManager.dismissDistractionOverlay()
        container.headphoneMonitor.stop()
    }

    private fun discoverIgnoredPackages(): Set<String> {
        val ignored = mutableSetOf(
            packageName,
            "com.android.systemui",
            "android",
            "com.android.settings",
            "com.samsung.android.settings",
            "com.miui.securitycenter"
        )
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(homeIntent, 0).forEach { info ->
                info.activityInfo?.packageName?.let { ignored.add(it) }
            }
        }
        ignored.addAll(ExtremeSafetyPolicy.discoverEmergencyPackages(this))
        return ignored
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
                    _activeDistractionApp.value != null -> 3L
                    usingInstant -> 30L
                    else -> 10L
                }
                delay(delaySeconds * 1000L)
                if (!pm.isInteractive || !isScreenInteractive) break
                evaluateForeground(deltaSeconds = delaySeconds)
            }
        }
    }

    private suspend fun evaluateForeground(deltaSeconds: Long, fromAccessibility: Boolean = false) {
        val container = (application as FocusGuardApplication).container
        val now = System.currentTimeMillis()
        val elapsedMs = android.os.SystemClock.elapsedRealtime()
        checkMidnightRollover(now, container)
        val settings = container.preferencesRepository.settings.first()

        // Keep background Pomodoro countdown completely drift-free
        container.pomodoroTimerManager.syncFromClock()

        val extremeActive = if (settings.extremeModeActive && now >= settings.extremeModeEndsAtMillis) {
            container.preferencesRepository.setExtremeMode(active = false)
            container.headphoneMonitor.releaseAudioKillSwitch()
            false
        } else {
            settings.extremeModeActive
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

        val accessibilityActive = LiveMonitorBridge.accessibilityConnected.value
        val resolvedPkg = if (fromAccessibility) {
            LiveMonitorBridge.coordinator.currentPackage() ?: currentForegroundPackage
        } else {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val startQuery = if (lastEventPollMillis > 0L && (now - lastEventPollMillis) < 3 * 3600_000L) {
                lastEventPollMillis - 1000L
            } else {
                now - 2 * 60 * 60 * 1000L
            }
            val events = readRawEvents(usm, startQuery, now)
            lastEventPollMillis = now
            val next = UsageHistoryAggregator.resolveForegroundFromEvents(events, currentForegroundPackage)
            if (LiveMonitorBridge.coordinator.isSuppressedDuringExit(next, elapsedMs)) {
                return
            }
            LiveMonitorBridge.coordinator.onForegroundDetected(
                packageName = next,
                elapsedMs = elapsedMs,
                fromAccessibility = false,
                accessibilityActive = accessibilityActive
            )
            next
        }

        if (LiveMonitorBridge.coordinator.isSuppressedDuringExit(resolvedPkg, elapsedMs)) {
            return
        }

        if (resolvedPkg != currentForegroundPackage) {
            flushBatchedLogs(now)
            currentForegroundPackage = resolvedPkg
            strictBlockedLastPkg = null
            preWarningShownForPkg = null
        }

        val fgPkg = currentForegroundPackage
        val resolvedLabel = fgPkg?.let { resolveAppLabel(it, container) }

        LiveMonitorBridge.update {
            it.copy(
                isServiceRunning = true,
                isScreenInteractive = true,
                currentPackageName = fgPkg,
                currentAppName = resolvedLabel ?: "Idle / Home",
                detectionSource = if (LiveMonitorBridge.accessibilityConnected.value) "Instant Guard" else "UsageEvents (Stateful)",
                lastUpdatedMillis = now
            )
        }

        // Strict exclusion: home screen, system UI, settings, dialer, FocusGuard itself
        if (fgPkg == null ||
            fgPkg in ignoredSystemPackages ||
            ExtremeSafetyPolicy.isAlwaysWhitelisted(fgPkg, packageName, settings.whitelistedStudyApps)
        ) {
            clearActiveDistractionAndAutoDismiss(container, now, settings.cooldownMinutes)
            // Eye-rest tick still counts during active Pomodoro Study sessions
            val inStudy = container.pomodoroTimerManager.state.value.isFocusRunning
            if (deltaSeconds > 0L && settings.eyeCareEnabled && (!settings.eyeRestTrackedAppsOnly || inStudy)) {
                if (sessionTracker.onScreenTick(deltaSeconds, true)) {
                    NotificationHelper.showEyeCareNotification(this@UsageMonitorService)
                }
            }
            flushIfDue(now)
            return
        }

        val appLimit = container.appLimitRepository.getAppLimit(fgPkg)
        if (appLimit == null || !appLimit.isDistractionApp) {
            clearActiveDistractionAndAutoDismiss(container, now, settings.cooldownMinutes)
            val inStudy = container.pomodoroTimerManager.state.value.isFocusRunning
            if (deltaSeconds > 0L && settings.eyeCareEnabled && (!settings.eyeRestTrackedAppsOnly || inStudy)) {
                if (sessionTracker.onScreenTick(deltaSeconds, true)) {
                    NotificationHelper.showEyeCareNotification(this@UsageMonitorService)
                }
            }
            flushIfDue(now)
            return
        }

        // At this point fgPkg IS strictly a user-selected distraction / doomscrolling app!
        _activeDistractionApp.value = fgPkg

        // Respect global "Pause All Pop-Ups" toggle (except opt-in Extreme Mode)
        val globalGuardPaused = settings.globalGuardPausedUntilMillis > now
        if (globalGuardPaused && !extremeActive) {
            container.overlayManager.dismissDopamineDrainVeil()
            container.overlayManager.dismissDistractionOverlay()
            flushIfDue(now)
            return
        }

        // Helper for study-pass eligibility (YouTube, Browsers, or Bedtime)
        val isStudyPassEligibleApp = fgPkg == "com.google.android.youtube" ||
            fgPkg.contains("chrome", ignoreCase = true) ||
            fgPkg.contains("browser", ignoreCase = true) ||
            fgPkg.contains("firefox", ignoreCase = true) ||
            fgPkg.contains("brave", ignoreCase = true) ||
            fgPkg.contains("edge", ignoreCase = true)

        // Eye-rest tick inside active distraction app
        if (deltaSeconds > 0L && settings.eyeCareEnabled && sessionTracker.onScreenTick(deltaSeconds, true)) {
            if (PermissionHelper.hasOverlayPermission(this)) {
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                container.overlayManager.showEyeRestShield(
                    appName = appLimit.appName,
                    pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                    backdropStyle = settings.overlayBackdropStyle,
                    countdownSeconds = 20,
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                )
            } else {
                NotificationHelper.showEyeCareNotification(this@UsageMonitorService)
            }
            return
        }

        // Priority 1: Extreme Measures Mode (Zero Snooze + Immediate Force-Exit)
        if (extremeActive) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                container.pomodoroTimerManager.recordUrgeDefeated()
                if (settings.extremeAudioKillEnabled) {
                    container.headphoneMonitor.activateAudioKillSwitch(durationMillis = 15_000L)
                } else if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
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
                    backdropStyle = settings.overlayBackdropStyle,
                    allowSnooze = false,
                    isExtreme = true,
                    badgeLabel = "EXTREME LOCK",
                    remainingLabel = "${minsLeft}m remaining",
                    pinnedNoteTitle = pinnedNote?.title,
                    pinnedNoteBody = pinnedNote?.content,
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                )
            }
            return
        }

        // Priority 1.5: Habit-to-Unlock (Morning Anchor Gate)
        if (settings.habitAnchorGateEnabled &&
            !sessionTracker.isSnoozed(fgPkg, now) &&
            container.habitRepository.isAnchorHabitPendingToday()
        ) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                val topHabit = container.habitRepository.getTopPendingStarterHabit()
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = "Complete your Anchor Habit first: ${topHabit?.twoMinStarter?.ifBlank { topHabit.title } ?: "Check off your Anchor Habit in Focus tab"}",
                    backdropStyle = settings.overlayBackdropStyle,
                    allowSnooze = false,
                    isExtreme = false,
                    badgeLabel = "HABIT GATE",
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                )
            }
            return
        }

        // Priority 2: Study-to-Unlock balance == 0
        if (!sessionTracker.isSnoozed(fgPkg, now) &&
            StudyUnlockEngine.isSocialLockedByBalance(settings.studyToUnlockEnabled, settings.earnedBreakSeconds - pendingEarnedSpentSeconds)
        ) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                container.pomodoroTimerManager.recordUrgeDefeated()
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = "Earned break balance is 0m. Complete a Pomodoro or study task to unlock social time.",
                    backdropStyle = settings.overlayBackdropStyle,
                    allowSnooze = false,
                    isExtreme = false,
                    badgeLabel = "STUDY TO UNLOCK",
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                )
            }
            return
        }

        // Auto-expire Quick "Block Now" Focus Shield if end timestamp has passed
        if (settings.strictStudyLockActive && settings.strictStudyEndsAtMillis in 1L..now) {
            lifecycleScope.launch(Dispatchers.IO) {
                container.preferencesRepository.setStrictStudyLock(active = false, endsAtMillis = 0L)
            }
        }
        val quickBlockActive = settings.strictStudyLockActive &&
            (settings.strictStudyEndsAtMillis == 0L || now < settings.strictStudyEndsAtMillis)

        // Track rapid distraction-app switching for Impulse-Burst Guardian (Engine v2)
        if (strictBlockedLastPkg != fgPkg) {
            container.impulseBurstDetector.recordDistractionOpen(fgPkg, now)
        }

        // Priority 3: Quick Block Now / Strict Study Lock (Pomodoro), Bedtime Wind-Down Guard, or active Scheduled Routine
        val todayDateKey = currentTrackingDate.toString()
        val bedtimePausedTonight = settings.bedtimePausedForDateKey == todayDateKey
        val bedtimeActive = settings.bedtimeGuardEnabled &&
            !bedtimePausedTonight &&
            isBedtimeWindDownNow(settings.bedtimeHour, settings.bedtimeMinute)
        val nowTime = LocalTime.now()
        val todayDow = currentTrackingDate.dayOfWeek
        val activeRoutine = container.scheduledRoutineRepository.getEnabledRoutines().firstOrNull { r ->
            com.focusguard.app.domain.routine.RoutineScheduleMatcher.isWithinWindow(
                nowTime, todayDow, r.startHour, r.startMinute, r.endHour, r.endMinute, r.daysMask
            )
        }
        val pomoLockActive = container.pomodoroTimerManager.state.value.isStrictLockActive
        val strictBlockApplicable = (pomoLockActive || quickBlockActive || bedtimeActive || activeRoutine != null) &&
            !sessionTracker.isSnoozed(fgPkg, now)
        if (strictBlockApplicable) {
            if (strictBlockedLastPkg != fgPkg) {
                strictBlockedLastPkg = fgPkg
                container.pomodoroTimerManager.recordUrgeDefeated()
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                val isBedtimeTrigger = !pomoLockActive && !quickBlockActive && activeRoutine == null && bedtimeActive
                val quickBlockRemaining = if (quickBlockActive && settings.strictStudyEndsAtMillis > now) {
                    val m = TimeUnit.MILLISECONDS.toMinutes(settings.strictStudyEndsAtMillis - now).coerceAtLeast(1L)
                    "${m}m remaining"
                } else null
                val badge = when {
                    pomoLockActive -> "STUDY LOCK"
                    quickBlockActive -> "FOCUS SHIELD"
                    activeRoutine != null -> "FOCUS ROUTINE"
                    else -> "BEDTIME WIND-DOWN"
                }
                val reason = when {
                    pomoLockActive -> "A Pomodoro focus session is currently active."
                    quickBlockActive -> "Your instant Focus Shield is active right now."
                    activeRoutine != null -> "Scheduled routine '${activeRoutine.name}' is active right now."
                    else -> "Bedtime wind-down is active to protect your sleep."
                }
                val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                container.overlayManager.showStrictStudyBlock(
                    appName = appLimit.appName,
                    reason = reason,
                    backdropStyle = settings.overlayBackdropStyle,
                    allowSnooze = false,
                    isExtreme = false,
                    badgeLabel = badge,
                    remainingLabel = quickBlockRemaining,
                    pinnedNoteTitle = pinnedNote?.title,
                    pinnedNoteBody = pinnedNote?.content,
                    allowStudyPass = isStudyPassEligibleApp || isBedtimeTrigger,
                    onStudyPass = {
                        sessionTracker.grantStudyPass(fgPkg, durationMinutes = 15, nowMillis = System.currentTimeMillis())
                        strictBlockedLastPkg = null
                        container.headphoneMonitor.releaseMediaPause()
                    },
                    isBedtime = isBedtimeTrigger,
                    onPauseBedtimeTonight = if (isBedtimeTrigger) {
                        {
                            strictBlockedLastPkg = null
                            container.headphoneMonitor.releaseMediaPause()
                            lifecycleScope.launch(Dispatchers.IO) {
                                container.preferencesRepository.setBedtimePausedForDateKey(todayDateKey)
                            }
                        }
                    } else null,
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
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

        val todayHistorySec = container.usageHistoryRepository.getTodayAppSecondsStrictlyForToday(
            fgPkg,
            currentTrackingDate
        )
        val todaySeconds = maxOf(
            todayHistorySec,
            container.usageLogRepository.getTodayAppDistractionSeconds(fgPkg) +
                (pendingDistractionSeconds[fgPkg] ?: 0L)
        )

        val capSec = appLimit.dailyCapMinutes.coerceAtLeast(1) * 60L
        val detoxActive = settings.adaptiveDetoxEnabled && !settings.detoxTaperingPaused
        val recoveryPlan = if (detoxActive) container.recoveryRepository.getPlan(fgPkg) else null
        val effectiveCapSec = if (recoveryPlan != null && recoveryPlan.isActive && !recoveryPlan.isPaused) {
            minOf(capSec, recoveryPlan.currentDailyMinutesCap.coerceAtLeast(5) * 60L)
        } else {
            capSec
        }
        val effectiveCapMinutes = (effectiveCapSec / 60L).toInt().coerceAtLeast(5)
        // Always ensure any legacy dimming veil is dismissed — FocusGuard never lowers brightness
        container.overlayManager.dismissDopamineDrainVeil()

        // Shared App Group daily budgets: closing Instagram and jumping to Reddit/X can't bypass the group cap
        if (!sessionTracker.isSnoozed(fgPkg, now)) {
            val enabledGroups = container.appGroupDao.getEnabledOnce().map {
                com.focusguard.app.domain.recovery.AppGroupBudgetSpec(
                    id = it.id,
                    name = it.name,
                    memberPackages = it.memberPackages(),
                    dailyBudgetMinutes = it.dailyBudgetMinutes,
                    isEnabled = it.isEnabled
                )
            }
            if (enabledGroups.isNotEmpty()) {
                val todayMap = container.usageHistoryRepository.snapshot.value.todayActivity.usedApps
                    .associate { it.packageName to it.durationSeconds }
                    .toMutableMap()
                todayMap[fgPkg] = maxOf(todayMap[fgPkg] ?: 0L, todaySeconds)
                val exceeded = com.focusguard.app.domain.recovery.AppGroupBudgetEngine
                    .findExceededGroupForPackage(fgPkg, enabledGroups, todayMap)
                if (exceeded != null && strictBlockedLastPkg != fgPkg) {
                    strictBlockedLastPkg = fgPkg
                    if (settings.autoPauseMediaEnabled) container.headphoneMonitor.pauseMediaSafely()
                    container.overlayManager.showStrictStudyBlock(
                        appName = appLimit.appName,
                        reason = "${exceeded.group.name} shared limit (${exceeded.usedMinutesToday}/${exceeded.group.dailyBudgetMinutes}m) reached today.",
                        backdropStyle = settings.overlayBackdropStyle,
                        allowSnooze = false,
                        isExtreme = false,
                        badgeLabel = "GROUP LIMIT · ${exceeded.group.name.uppercase()}",
                        onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                    )
                    return
                }
            }
        }

        val action = sessionTracker.onDistractionForeground(
            packageName = fgPkg,
            nowMillis = now,
            deltaSeconds = deltaSeconds,
            softLimitMinutes = appLimit.softLimitMinutes,
            hardLimitMinutes = appLimit.hardLimitMinutes,
            dailyCapMinutes = effectiveCapMinutes,
            todayTotalSeconds = todaySeconds,
            cooldownMinutes = appLimit.cooldownMinutes,
            intentionalLaunchEnabled = settings.intentionalLaunchEnabled,
            minPopupGapMinutes = settings.minPopupGapMinutes
        )

        val elapsedSec = sessionTracker.getElapsedSeconds(fgPkg)
        val hardSec = appLimit.hardLimitMinutes.coerceAtLeast(1) * 60L
        if (settings.softRedTintWarningEnabled &&
            preWarningShownForPkg != fgPkg &&
            hardSec > 15L &&
            elapsedSec in (hardSec - 12L) until hardSec
        ) {
            preWarningShownForPkg = fgPkg
            container.overlayManager.showSoftRedWarningTint(durationMillis = 10_000L)
        }

        LiveMonitorBridge.update {
            it.copy(
                activeDistractionPackage = fgPkg,
                activeSessionElapsedSeconds = elapsedSec
            )
        }

        val canOverlay = PermissionHelper.hasOverlayPermission(this)

        when (action) {
            is MonitorAction.ShowReentryBlocked -> {
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                lifecycleScope.launch(Dispatchers.IO) {
                    val nowHour = java.time.LocalTime.now().hour
                    container.neuralEngine.trainOnline(
                        features = com.focusguard.app.domain.neural.NeuralFeatures(
                            hourOfDay = nowHour,
                            unlocksLast30Mins = container.impulseBurstDetector.recentUnlockCount(now).coerceAtMost(12),
                            appSwitchesLast10Mins = container.impulseBurstDetector.recentSwitchCount(now).coerceAtMost(12),
                            todayAppMinutes = (todaySeconds / 60f),
                            dailyCapMinutes = effectiveCapMinutes.toFloat().coerceAtLeast(1f),
                            historicalRelapseRateAtHour = container.neuralEngine.getHistoricalRelapseRate(nowHour)
                        ),
                        didRelapse = true,
                        strategyUsed = com.focusguard.app.domain.neural.InterventionStrategy.QUICK_AUTO_EXIT,
                        strategyRewardPositive = false
                    )
                    container.preferencesRepository.setNeuralWeightsJson(container.neuralEngine.exportToJson())
                }
                container.overlayManager.showReentryCooldownShield(
                    appName = appLimit.appName,
                    remainingSeconds = action.remainingSeconds,
                    backdropStyle = settings.overlayBackdropStyle,
                    onExitAction = {
                        container.pomodoroTimerManager.recordUrgeDefeated()
                        if (settings.autoPauseMediaEnabled) {
                            container.headphoneMonitor.pauseMediaSafely()
                        }
                    },
                    onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                )
            }

            is MonitorAction.ShowIntentionalLaunch -> {
                container.overlayManager.showIntentionalLaunchPrompt(
                    appName = appLimit.appName,
                    backdropStyle = settings.overlayBackdropStyle
                ) { mins ->
                    sessionTracker.setIntendedLimit(fgPkg, mins)
                }
            }

            is MonitorAction.ShowSoftNudge -> {
                // Single clean signal: overlay if permitted, otherwise notification (never both)
                if (canOverlay) {
                    container.overlayManager.showSoftNudge(appLimit.appName, action.elapsedMinutes)
                } else {
                    NotificationHelper.showScrollWarningNotification(this, appLimit.appName, action.elapsedMinutes)
                }
            }

            is MonitorAction.ShowHardIntervention -> {
                if (appLimit.closeBehavior == com.focusguard.app.data.local.entity.AppCloseBehavior.STUDY_LOCK_ONLY &&
                    !pomoLockActive && !extremeActive && !bedtimeActive
                ) {
                    return
                }
                if (!LiveMonitorBridge.coordinator.shouldAllowOverlayTrigger(fgPkg, elapsedMs)) {
                    return
                }
                val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                val topHabit = container.habitRepository.getTopPendingStarterHabit()
                val habitSwapText = topHabit?.let { it.twoMinStarter.ifBlank { it.title } }

                val todayOpens = container.usageHistoryRepository.getTodayAppOpens(fgPkg, currentTrackingDate).coerceAtLeast(1)
                val dailyOpensCap = (recoveryPlan?.currentDailyOpensCap ?: 12).coerceAtLeast(1)
                val nowDate = java.time.LocalDate.now()
                val nowHour = java.time.LocalTime.now().hour
                val isWeekend = nowDate.dayOfWeek == java.time.DayOfWeek.SATURDAY || nowDate.dayOfWeek == java.time.DayOfWeek.SUNDAY
                val studyMinsToday = (container.usageLogRepository.getTodayStudySeconds() / 60L).toFloat()
                val neuralFeatures = com.focusguard.app.domain.neural.NeuralFeatures(
                    hourOfDay = nowHour,
                    isWeekend = isWeekend,
                    unlocksLast30Mins = container.usageHistoryRepository.snapshot.value.todayActivity.unlockCount.coerceAtMost(12),
                    appSwitchesLast10Mins = 0,
                    sessionMinutes = (elapsedSec / 60f),
                    sessionLimitMinutes = appLimit.hardLimitMinutes.toFloat().coerceAtLeast(1f),
                    todayAppMinutes = (todaySeconds / 60f),
                    dailyCapMinutes = effectiveCapMinutes.toFloat().coerceAtLeast(1f),
                    todayAppOpens = todayOpens,
                    dailyOpensCap = dailyOpensCap,
                    studyMinutesToday = studyMinsToday,
                    historicalRelapseRateAtHour = container.neuralEngine.getHistoricalRelapseRate(nowHour),
                    fatigueOrBedtimeProximity = if (bedtimeActive) 1f else if (nowHour >= 22 || nowHour <= 5) 0.7f else 0.15f
                )
                val prediction = container.neuralEngine.predict(neuralFeatures)
                val strategyUsed = prediction.bestStrategy

                val reason = if (action.dailyCapReached) {
                    "Daily limit (${effectiveCapMinutes}m) reached"
                } else {
                    "Session limit (${appLimit.hardLimitMinutes}m) reached"
                }
                val badge = if (action.dailyCapReached) {
                    "DAILY LIMIT · ${appLimit.appName.uppercase()}"
                } else {
                    "${action.elapsedMinutes}M ON ${appLimit.appName.uppercase()}"
                }
                if (settings.autoPauseMediaEnabled) {
                    container.headphoneMonitor.pauseMediaSafely()
                }
                // Single clean signal: overlay if permitted, otherwise notification (never both)
                if (!canOverlay) {
                    NotificationHelper.showScrollWarningNotification(this, appLimit.appName, action.elapsedMinutes)
                    return
                }

                val reentryMins = appLimit.reentryCooldownMinutes.coerceIn(2, 30)
                val exitCallback: (com.focusguard.app.overlay.ExitActionMode) -> Unit = {
                    LiveMonitorBridge.beginExit(fgPkg)
                    if (settings.autoPauseMediaEnabled) {
                        container.headphoneMonitor.pauseMediaSafely()
                    }
                    container.pomodoroTimerManager.recordUrgeDefeated()
                    sessionTracker.activateReentryCooldown(fgPkg, reentryMins, System.currentTimeMillis())
                    lifecycleScope.launch(Dispatchers.IO) {
                        container.neuralEngine.trainOnline(
                            features = neuralFeatures,
                            didRelapse = action.dailyCapReached,
                            strategyUsed = strategyUsed,
                            strategyRewardPositive = true
                        )
                        container.preferencesRepository.setNeuralWeightsJson(container.neuralEngine.exportToJson())
                        container.neuralFeedbackRepository.record(
                            com.focusguard.app.data.local.entity.NeuralFeedbackEntity(
                                packageName = fgPkg,
                                strategyName = strategyUsed.name,
                                outcomePositive = true,
                                hourOfDay = nowHour,
                                predictedRiskPercent = prediction.relapseRiskPercent
                            )
                        )
                    }
                }

                val useAutoExit = settings.normalModeAutoForceExit ||
                    appLimit.closeBehavior == com.focusguard.app.data.local.entity.AppCloseBehavior.AUTO_EXIT
                if (useAutoExit) {
                    container.overlayManager.showAutoForceExitCountdown(
                        appName = appLimit.appName,
                        reasonLabel = reason,
                        nextTaskTitle = nextTask?.title ?: "No pending study tasks",
                        pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                        backdropStyle = settings.overlayBackdropStyle,
                        countdownSeconds = 5,
                        onExitAction = exitCallback,
                        onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                    )
                } else {
                    container.overlayManager.showMindfulIntervention(
                        appName = appLimit.appName,
                        elapsedMinutes = action.elapsedMinutes,
                        reasonLabel = reason,
                        nextTaskTitle = nextTask?.title ?: "No upcoming reminder",
                        pinnedNoteTitle = pinnedNote?.title ?: "",
                        pinnedNoteBody = pinnedNote?.content ?: "",
                        backdropStyle = settings.overlayBackdropStyle,
                        allowSnooze = true,
                        countdownSeconds = prediction.recommendedPauseSeconds.coerceIn(5, 10),
                        habitSwapTitle = habitSwapText,
                        badgeLabelOverride = badge,
                        allowStudyPass = isStudyPassEligibleApp,
                        onStudyPass = if (isStudyPassEligibleApp) {
                            {
                                sessionTracker.grantStudyPass(fgPkg, durationMinutes = 15, nowMillis = System.currentTimeMillis())
                                container.headphoneMonitor.releaseMediaPause()
                            }
                        } else null,
                        onExitAction = exitCallback,
                        onSnooze = {
                            sessionTracker.snooze(fgPkg, durationMinutes = 10)
                            container.headphoneMonitor.releaseMediaPause()
                            lifecycleScope.launch(Dispatchers.IO) {
                                container.neuralEngine.trainOnline(
                                    features = neuralFeatures,
                                    didRelapse = true,
                                    strategyUsed = strategyUsed,
                                    strategyRewardPositive = false
                                )
                                container.preferencesRepository.setNeuralWeightsJson(container.neuralEngine.exportToJson())
                                container.neuralFeedbackRepository.record(
                                    com.focusguard.app.data.local.entity.NeuralFeedbackEntity(
                                        packageName = fgPkg,
                                        strategyName = strategyUsed.name,
                                        outcomePositive = false,
                                        hourOfDay = nowHour,
                                        predictedRiskPercent = prediction.relapseRiskPercent
                                    )
                                )
                            }
                        },
                        onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                    )
                }
            }

            MonitorAction.None -> {
                if (detoxActive &&
                    speedBumpShownForPkg != fgPkg &&
                    !container.overlayManager.isDistractionOverlayShowing &&
                    LiveMonitorBridge.coordinator.shouldAllowOverlayTrigger(fgPkg, elapsedMs) &&
                    (settings.preOpenSpeedBumpEnabled || settings.intentionTriggerCheckEnabled || settings.dailyOpenTrafficCapEnabled)
                ) {
                    speedBumpShownForPkg = fgPkg
                    val todayOpens = container.usageHistoryRepository.getTodayAppOpens(fgPkg, currentTrackingDate).coerceAtLeast(1)
                    val dailyOpensCap = (recoveryPlan?.currentDailyOpensCap ?: 12).coerceAtLeast(1)
                    val remainingMin = ((effectiveCapSec - todaySeconds).coerceAtLeast(0L) / 60L).toInt()
                    val nowHour = java.time.LocalTime.now().hour
                    val neuralPred = container.neuralEngine.predict(
                        com.focusguard.app.domain.neural.NeuralFeatures(
                            hourOfDay = nowHour,
                            todayAppMinutes = todaySeconds / 60f,
                            dailyCapMinutes = effectiveCapMinutes.toFloat().coerceAtLeast(1f),
                            todayAppOpens = todayOpens,
                            dailyOpensCap = dailyOpensCap,
                            historicalRelapseRateAtHour = container.neuralEngine.getHistoricalRelapseRate(nowHour),
                            fatigueOrBedtimeProximity = if (bedtimeActive) 1f else if (nowHour >= 22 || nowHour <= 5) 0.7f else 0.15f
                        )
                    )
                    val stageObj = com.focusguard.app.domain.recovery.RecoveryStage.fromLevel(recoveryPlan?.stageLevel ?: 2)
                    val basePause = maxOf(stageObj.speedBumpSeconds, neuralPred.recommendedPauseSeconds).coerceIn(3, 8)
                    val overTrafficCap = settings.dailyOpenTrafficCapEnabled && todayOpens > dailyOpensCap
                    if (settings.preOpenSpeedBumpEnabled || settings.intentionTriggerCheckEnabled || overTrafficCap) {
                        container.overlayManager.showPreOpenSpeedBump(
                            appName = appLimit.appName,
                            visitNumber = todayOpens,
                            dailyOpensCap = dailyOpensCap,
                            remainingMinutes = remainingMin,
                            pauseSeconds = if (overTrafficCap) basePause.coerceAtLeast(7) else basePause,
                            onNevermindClose = {
                                LiveMonitorBridge.beginExit(fgPkg)
                                container.pomodoroTimerManager.recordUrgeDefeated()
                            },
                            onTriggerChosen = { triggerLabel ->
                                lifecycleScope.launch(Dispatchers.IO) {
                                    container.recoveryRepository.logTrigger(fgPkg, triggerLabel)
                                    container.neuralEngine.trainOnline(
                                        features = com.focusguard.app.domain.neural.NeuralFeatures(
                                            hourOfDay = nowHour,
                                            todayAppMinutes = todaySeconds / 60f,
                                            dailyCapMinutes = effectiveCapMinutes.toFloat().coerceAtLeast(1f),
                                            todayAppOpens = todayOpens,
                                            dailyOpensCap = dailyOpensCap,
                                            historicalRelapseRateAtHour = container.neuralEngine.getHistoricalRelapseRate(nowHour),
                                            fatigueOrBedtimeProximity = if (triggerLabel in listOf("Tired", "Late Night", "Stressed")) 0.85f else 0.35f
                                        ),
                                        didRelapse = false
                                    )
                                    container.preferencesRepository.setNeuralWeightsJson(container.neuralEngine.exportToJson())
                                }
                            },
                            onContinue = {}
                        )
                    }
                }
            }
        }

        flushIfDue(now)
    }

    private fun clearActiveDistractionAndAutoDismiss(
        container: com.focusguard.app.core.di.AppContainer,
        now: Long,
        cooldownMinutes: Int
    ) {
        val wasInDistraction = _activeDistractionApp.value != null
        _activeDistractionApp.value = null
        strictBlockedLastPkg = null
        preWarningShownForPkg = null
        speedBumpShownForPkg = null
        if (wasInDistraction || container.overlayManager.isDistractionOverlayShowing) {
            container.overlayManager.dismissDistractionOverlay()
            if (!container.pomodoroTimerManager.state.value.isFocusRunning) {
                container.headphoneMonitor.releaseMediaPause()
            }
        }
        sessionTracker.pruneExpired(now, cooldownMinutes)
        LiveMonitorBridge.update {
            it.copy(activeDistractionPackage = null, activeSessionElapsedSeconds = 0L)
        }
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
                    safeCapPercent = settings.safeVolumeCapPercent,
                    strictVolumeLock = settings.strictVolumeLockEnabled,
                    capSpeaker = settings.applyCapToSpeaker
                )
                val audio = container.headphoneMonitor.refreshState(enforceVolumeRules = settings.autoSafeVolumeEnabled)

                if (!settings.earGuardEnabled || audio.isCallActive) continue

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
        if (now - lastFlushMillis >= 120_000L) {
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
