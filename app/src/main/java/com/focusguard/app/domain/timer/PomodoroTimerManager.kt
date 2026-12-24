package com.focusguard.app.domain.timer

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import com.focusguard.app.core.ear.HeadphoneMonitor
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.data.repository.FocusSessionRepository
import com.focusguard.app.data.repository.StudyTaskRepository
import com.focusguard.app.data.repository.UsageLogRepository
import com.focusguard.app.domain.rewards.StudyUnlockEngine
import com.focusguard.app.overlay.OverlayManager
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.widget.FocusGuardWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class PomodoroState(
    val phase: PomodoroPhase = PomodoroPhase.IDLE,
    val isRunning: Boolean = false,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val roundsBeforeLongBreak: Int = 4,
    val currentRound: Int = 1,
    val remainingSeconds: Int = 25 * 60,
    val totalPhaseSeconds: Int = 25 * 60,
    val endElapsedRealtimeMillis: Long = 0L,
    val completedSessions: Int = 0,
    val linkedTaskId: Long? = null,
    val linkedTaskTitle: String? = null,
    val linkedTaskCompletedPomodoros: Int = 0,
    val linkedTaskTargetPomodoros: Int = 1,
    val sessionUrgesDefeated: Int = 0,
    val pendingReflectionSessionId: Long? = null,
    val lastSessionMinutes: Int = 0,
    val lastSessionUrges: Int = 0,
    val autoStartBreaks: Boolean = false,
    val autoStartNextFocus: Boolean = false,
    val keepBreaksLocked: Boolean = false,
    val autoDndEnabled: Boolean = false
) {
    val isStrictLockActive: Boolean
        get() = isRunning && (phase == PomodoroPhase.FOCUS || (keepBreaksLocked && (phase == PomodoroPhase.SHORT_BREAK || phase == PomodoroPhase.LONG_BREAK)))

    val isFocusRunning: Boolean
        get() = phase == PomodoroPhase.FOCUS && isRunning

    val isBreakPhase: Boolean
        get() = phase == PomodoroPhase.SHORT_BREAK || phase == PomodoroPhase.LONG_BREAK

    val phaseLabel: String
        get() = PomodoroEngine.phasePillLabel(phase, currentRound, roundsBeforeLongBreak)

    val progress: Float
        get() = if (totalPhaseSeconds > 0) {
            (1f - (remainingSeconds.toFloat() / totalPhaseSeconds.toFloat())).coerceIn(0f, 1f)
        } else 0f

    val formattedTime: String
        get() {
            val mins = (remainingSeconds / 60).coerceAtLeast(0)
            val secs = (remainingSeconds % 60).coerceAtLeast(0)
            return "%02d:%02d".format(mins, secs)
        }
}

class PomodoroTimerManager(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val usageLogRepository: UsageLogRepository,
    private val studyTaskRepository: StudyTaskRepository,
    private val focusSessionRepository: FocusSessionRepository,
    private val headphoneMonitor: HeadphoneMonitor,
    private val overlayManager: OverlayManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null
    private var elapsedFocusSeconds: Long = 0L
    private var previousDndFilter: Int? = null

    private val _state = MutableStateFlow(PomodoroState())
    val state: StateFlow<PomodoroState> = _state.asStateFlow()

    init {
        scope.launch {
            val settings = preferencesRepository.settings.first()
            val cfg = PomodoroConfig(
                focusMinutes = settings.pomodoroFocusMinutes,
                shortBreakMinutes = settings.pomodoroShortBreakMinutes,
                longBreakMinutes = settings.pomodoroLongBreakMinutes,
                roundsBeforeLongBreak = settings.pomodoroRoundsBeforeLongBreak
            ).validated()
            _state.update {
                if (it.phase == PomodoroPhase.IDLE && !it.isRunning) {
                    it.copy(
                        focusMinutes = cfg.focusMinutes,
                        shortBreakMinutes = cfg.shortBreakMinutes,
                        longBreakMinutes = cfg.longBreakMinutes,
                        roundsBeforeLongBreak = cfg.roundsBeforeLongBreak,
                        remainingSeconds = cfg.focusMinutes * 60,
                        totalPhaseSeconds = cfg.focusMinutes * 60,
                        autoStartBreaks = settings.pomodoroAutoStartBreaks,
                        autoStartNextFocus = settings.pomodoroAutoStartNextFocus,
                        keepBreaksLocked = settings.pomodoroKeepBreaksLocked,
                        autoDndEnabled = settings.pomodoroAutoDndEnabled
                    )
                } else {
                    it.copy(
                        autoStartBreaks = settings.pomodoroAutoStartBreaks,
                        autoStartNextFocus = settings.pomodoroAutoStartNextFocus,
                        keepBreaksLocked = settings.pomodoroKeepBreaksLocked,
                        autoDndEnabled = settings.pomodoroAutoDndEnabled
                    )
                }
            }
        }
    }

    fun applyConfig(
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        roundsBeforeLongBreak: Int
    ) {
        val cfg = PomodoroConfig(
            focusMinutes = focusMinutes,
            shortBreakMinutes = shortBreakMinutes,
            longBreakMinutes = longBreakMinutes,
            roundsBeforeLongBreak = roundsBeforeLongBreak
        ).validated()

        scope.launch {
            preferencesRepository.setPomodoroConfig(
                focusMinutes = cfg.focusMinutes,
                shortBreakMinutes = cfg.shortBreakMinutes,
                longBreakMinutes = cfg.longBreakMinutes,
                roundsBeforeLongBreak = cfg.roundsBeforeLongBreak
            )
        }

        val current = _state.value
        if (current.isRunning) {
            _state.update {
                it.copy(
                    focusMinutes = cfg.focusMinutes,
                    shortBreakMinutes = cfg.shortBreakMinutes,
                    longBreakMinutes = cfg.longBreakMinutes,
                    roundsBeforeLongBreak = cfg.roundsBeforeLongBreak
                )
            }
            return
        }
        val durationSec = PomodoroEngine.durationSecondsFor(current.phase, cfg)
        _state.update {
            it.copy(
                focusMinutes = cfg.focusMinutes,
                shortBreakMinutes = cfg.shortBreakMinutes,
                longBreakMinutes = cfg.longBreakMinutes,
                roundsBeforeLongBreak = cfg.roundsBeforeLongBreak,
                currentRound = it.currentRound.coerceIn(1, cfg.roundsBeforeLongBreak),
                remainingSeconds = durationSec,
                totalPhaseSeconds = durationSec
            )
        }
    }

    fun selectPreset(focusMinutes: Int, breakMinutes: Int) {
        applyConfig(
            focusMinutes = focusMinutes,
            shortBreakMinutes = breakMinutes,
            longBreakMinutes = (breakMinutes * 3).coerceIn(5, 90),
            roundsBeforeLongBreak = _state.value.roundsBeforeLongBreak
        )
    }

    fun linkTask(taskId: Long?, title: String?, completedPomos: Int = 0, targetPomos: Int = 1) {
        _state.update {
            it.copy(
                linkedTaskId = taskId,
                linkedTaskTitle = title,
                linkedTaskCompletedPomodoros = completedPomos,
                linkedTaskTargetPomodoros = targetPomos.coerceAtLeast(1)
            )
        }
    }

    fun setAutoStartBreaks(enabled: Boolean) {
        _state.update { it.copy(autoStartBreaks = enabled) }
        scope.launch { preferencesRepository.setPomodoroAutoStartBreaks(enabled) }
    }

    fun setAutoStartNextFocus(enabled: Boolean) {
        _state.update { it.copy(autoStartNextFocus = enabled) }
        scope.launch { preferencesRepository.setPomodoroAutoStartNextFocus(enabled) }
    }

    fun setKeepBreaksLocked(enabled: Boolean) {
        _state.update { it.copy(keepBreaksLocked = enabled) }
        scope.launch { preferencesRepository.setPomodoroKeepBreaksLocked(enabled) }
    }

    fun setAutoDndEnabled(enabled: Boolean) {
        _state.update { it.copy(autoDndEnabled = enabled) }
        scope.launch { preferencesRepository.setPomodoroAutoDndEnabled(enabled) }
        if (!enabled) restoreDndIfNeeded()
    }

    fun submitReflection(rating: String) {
        val sessionId = _state.value.pendingReflectionSessionId ?: return
        _state.update { it.copy(pendingReflectionSessionId = null) }
        scope.launch(Dispatchers.IO) {
            focusSessionRepository.setSessionQuality(sessionId, rating)
        }
    }

    fun dismissReflection() {
        _state.update { it.copy(pendingReflectionSessionId = null) }
    }

    fun recordUrgeDefeated() {
        val current = _state.value
        if (current.isFocusRunning) {
            _state.update { it.copy(sessionUrgesDefeated = it.sessionUrgesDefeated + 1) }
            scope.launch(Dispatchers.IO) {
                preferencesRepository.incrementTotalUrgesDefeated()
            }
        }
    }

    fun startOrResume() {
        val current = _state.value
        if (current.isRunning) return

        val nextPhase = if (current.phase == PomodoroPhase.IDLE) PomodoroPhase.FOCUS else current.phase
        val total = if (current.phase == PomodoroPhase.IDLE) current.focusMinutes * 60 else current.totalPhaseSeconds.coerceAtLeast(1)
        val remaining = if (current.phase == PomodoroPhase.IDLE) total else current.remainingSeconds.coerceAtLeast(1)
        val endElapsed = SystemClock.elapsedRealtime() + remaining * 1000L

        _state.update {
            it.copy(
                phase = nextPhase,
                isRunning = true,
                totalPhaseSeconds = total,
                remainingSeconds = remaining,
                endElapsedRealtimeMillis = endElapsed,
                pendingReflectionSessionId = if (nextPhase == PomodoroPhase.FOCUS) null else it.pendingReflectionSessionId
            )
        }

        // Ensure ForegroundService stays alive for zero-drift background countdown
        UsageMonitorService.start(context)
        applyPhaseSideEffects(nextPhase, remaining)
        postOngoingNotification()
        startTicker()
    }

    fun pause() {
        val current = _state.value
        val remaining = if (current.isRunning && current.endElapsedRealtimeMillis > 0L) {
            PomodoroEngine.computeRemainingSeconds(current.endElapsedRealtimeMillis, SystemClock.elapsedRealtime())
        } else {
            current.remainingSeconds
        }
        tickerJob?.cancel()
        _state.update {
            it.copy(
                isRunning = false,
                remainingSeconds = remaining.coerceAtLeast(1),
                endElapsedRealtimeMillis = 0L
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
        headphoneMonitor.releaseMediaPause()
        restoreDndIfNeeded()
        postOngoingNotification()
    }

    fun extendFiveMinutes() {
        val current = _state.value
        val baseRemaining = if (current.isRunning && current.endElapsedRealtimeMillis > 0L) {
            PomodoroEngine.computeRemainingSeconds(current.endElapsedRealtimeMillis, SystemClock.elapsedRealtime())
        } else {
            current.remainingSeconds
        }
        val (newRemaining, newTotal) = PomodoroEngine.extendFlow(baseRemaining, current.totalPhaseSeconds)
        val newEnd = if (current.isRunning) {
            SystemClock.elapsedRealtime() + newRemaining * 1000L
        } else {
            0L
        }
        _state.update {
            it.copy(
                remainingSeconds = newRemaining,
                totalPhaseSeconds = newTotal,
                endElapsedRealtimeMillis = newEnd
            )
        }
        if (current.isRunning && current.phase == PomodoroPhase.FOCUS) {
            scope.launch {
                preferencesRepository.setStrictStudyLock(
                    active = true,
                    endsAtMillis = System.currentTimeMillis() + newRemaining * 1000L
                )
            }
        }
        postOngoingNotification()
    }

    fun reset() {
        tickerJob?.cancel()
        flushPartialFocusLog(completedSession = false)
        val current = _state.value
        _state.update {
            it.copy(
                phase = PomodoroPhase.IDLE,
                isRunning = false,
                currentRound = 1,
                remainingSeconds = current.focusMinutes * 60,
                totalPhaseSeconds = current.focusMinutes * 60,
                endElapsedRealtimeMillis = 0L,
                sessionUrgesDefeated = 0
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
        headphoneMonitor.releaseMediaPause()
        restoreDndIfNeeded()
        NotificationHelper.cancelPomodoroOngoingNotification(context)
    }

    fun skipPhase() {
        tickerJob?.cancel()
        val current = _state.value
        val cfg = currentConfig(current)
        if (current.phase == PomodoroPhase.FOCUS) {
            flushPartialFocusLog(completedSession = false)
        }
        val transition = PomodoroEngine.advancePhase(
            currentPhase = if (current.phase == PomodoroPhase.IDLE) PomodoroPhase.FOCUS else current.phase,
            currentRound = current.currentRound,
            config = cfg,
            autoStartBreaks = false,
            autoStartNextFocus = false
        )
        _state.update {
            it.copy(
                phase = transition.nextPhase,
                currentRound = transition.nextRound,
                isRunning = false,
                remainingSeconds = transition.nextDurationSeconds,
                totalPhaseSeconds = transition.nextDurationSeconds,
                endElapsedRealtimeMillis = 0L
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
        headphoneMonitor.releaseMediaPause()
        restoreDndIfNeeded()
        postOngoingNotification()
    }

    /**
     * Called by UsageMonitorService on periodic ticks so countdown stays accurate even if
     * background CPU sleeps briefly. Uses SystemClock.elapsedRealtime() end-timestamp.
     */
    fun syncFromClock() {
        val current = _state.value
        if (!current.isRunning || current.endElapsedRealtimeMillis <= 0L) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val rem = PomodoroEngine.computeRemainingSeconds(current.endElapsedRealtimeMillis, nowElapsed)
        if (rem <= 0) {
            completeCurrentPhase()
        } else if (rem != current.remainingSeconds) {
            val delta = (current.remainingSeconds - rem).coerceAtLeast(0).toLong()
            if (current.phase == PomodoroPhase.FOCUS) {
                elapsedFocusSeconds += delta
            }
            _state.update { it.copy(remainingSeconds = rem) }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val current = _state.value
                if (!current.isRunning) break
                val nowElapsed = SystemClock.elapsedRealtime()
                val rem = PomodoroEngine.computeRemainingSeconds(current.endElapsedRealtimeMillis, nowElapsed)
                val prevRem = current.remainingSeconds
                val delta = (prevRem - rem).coerceAtLeast(0).toLong()
                if (current.phase == PomodoroPhase.FOCUS && delta > 0L) {
                    elapsedFocusSeconds += delta
                }
                if (rem <= 0) {
                    completeCurrentPhase()
                    break
                } else {
                    _state.update { it.copy(remainingSeconds = rem) }
                }
            }
        }
    }

    private fun completeCurrentPhase() {
        tickerJob?.cancel()
        val current = _state.value
        val cfg = currentConfig(current)
        val transition = PomodoroEngine.advancePhase(
            currentPhase = current.phase,
            currentRound = current.currentRound,
            config = cfg,
            autoStartBreaks = current.autoStartBreaks,
            autoStartNextFocus = current.autoStartNextFocus
        )

        if (transition.completedFocusRound) {
            val urges = current.sessionUrgesDefeated
            val minsCompleted = ((elapsedFocusSeconds / 60L).toInt()).coerceAtLeast(current.focusMinutes)
            flushPartialFocusLog(completedSession = true, urgesDefeated = urges)
            val nextNextMins = (transition.nextDurationSeconds / 60).coerceAtLeast(1)
            val breakTitle = if (transition.nextPhase == PomodoroPhase.LONG_BREAK) {
                "Round complete! Long break time"
            } else {
                "Focus session complete!"
            }
            val breakMsg = "Take a ${nextNextMins}-minute recharge break away from scrolling."
            NotificationHelper.showPomodoroCompleteNotification(
                context = context,
                completedFocus = true,
                nextMinutes = nextNextMins
            )
            overlayManager.showPomodoroCompleteBanner(breakTitle, breakMsg)

            _state.update {
                it.copy(
                    phase = transition.nextPhase,
                    currentRound = transition.nextRound,
                    isRunning = transition.shouldAutoStart,
                    remainingSeconds = transition.nextDurationSeconds,
                    totalPhaseSeconds = transition.nextDurationSeconds,
                    endElapsedRealtimeMillis = if (transition.shouldAutoStart) {
                        SystemClock.elapsedRealtime() + transition.nextDurationSeconds * 1000L
                    } else 0L,
                    completedSessions = it.completedSessions + 1,
                    linkedTaskCompletedPomodoros = if (it.linkedTaskId != null) {
                        it.linkedTaskCompletedPomodoros + 1
                    } else it.linkedTaskCompletedPomodoros,
                    sessionUrgesDefeated = 0,
                    lastSessionMinutes = minsCompleted,
                    lastSessionUrges = urges
                )
            }
        } else {
            val nextMins = (transition.nextDurationSeconds / 60).coerceAtLeast(1)
            NotificationHelper.showPomodoroCompleteNotification(
                context = context,
                completedFocus = false,
                nextMinutes = nextMins
            )
            overlayManager.showPomodoroCompleteBanner(
                "Break is over",
                "Ready for Focus ${transition.nextRound}/${cfg.roundsBeforeLongBreak} (${nextMins}m)?"
            )
            _state.update {
                it.copy(
                    phase = transition.nextPhase,
                    currentRound = transition.nextRound,
                    isRunning = transition.shouldAutoStart,
                    remainingSeconds = transition.nextDurationSeconds,
                    totalPhaseSeconds = transition.nextDurationSeconds,
                    endElapsedRealtimeMillis = if (transition.shouldAutoStart) {
                        SystemClock.elapsedRealtime() + transition.nextDurationSeconds * 1000L
                    } else 0L
                )
            }
        }

        if (transition.shouldAutoStart) {
            applyPhaseSideEffects(transition.nextPhase, transition.nextDurationSeconds)
            postOngoingNotification()
            startTicker()
        } else {
            val keepLocked = _state.value.keepBreaksLocked &&
                (transition.nextPhase == PomodoroPhase.SHORT_BREAK || transition.nextPhase == PomodoroPhase.LONG_BREAK)
            scope.launch {
                preferencesRepository.setStrictStudyLock(active = keepLocked)
            }
            if (!keepLocked) headphoneMonitor.releaseMediaPause()
            restoreDndIfNeeded()
            postOngoingNotification()
        }
    }

    private fun applyPhaseSideEffects(phase: PomodoroPhase, remainingSeconds: Int) {
        val current = _state.value
        val shouldLock = phase == PomodoroPhase.FOCUS ||
            (current.keepBreaksLocked && (phase == PomodoroPhase.SHORT_BREAK || phase == PomodoroPhase.LONG_BREAK))

        scope.launch {
            preferencesRepository.setStrictStudyLock(
                active = shouldLock,
                endsAtMillis = if (shouldLock) System.currentTimeMillis() + remainingSeconds * 1000L else 0L
            )
            val settings = preferencesRepository.settings.first()
            if (phase == PomodoroPhase.FOCUS) {
                if (settings.autoPauseMediaEnabled) {
                    headphoneMonitor.pauseMediaSafely()
                }
                if (settings.pomodoroAutoDndEnabled) {
                    enableFocusDndIfPermitted()
                }
            } else {
                if (!current.keepBreaksLocked) {
                    headphoneMonitor.releaseMediaPause()
                }
                restoreDndIfNeeded()
            }
        }
    }

    private fun enableFocusDndIfPermitted() {
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            if (previousDndFilter == null) {
                previousDndFilter = nm.currentInterruptionFilter
            }
            // INTERRUPTION_FILTER_PRIORITY lets incoming calls ring safely while silencing app noise
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
    }

    private fun restoreDndIfNeeded() {
        val prev = previousDndFilter ?: return
        previousDndFilter = null
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            nm.setInterruptionFilter(prev)
        }
    }

    private fun postOngoingNotification() {
        val current = _state.value
        if (current.phase == PomodoroPhase.IDLE) {
            NotificationHelper.cancelPomodoroOngoingNotification(context)
            return
        }
        val subtitle = current.linkedTaskTitle?.takeIf { it.isNotBlank() }?.let { "Focusing on: $it" }
            ?: if (current.isStrictLockActive) "Strict Study Lock active" else "Tap to open full-screen clock"
        val endEpochMillis = if (current.isRunning) {
            System.currentTimeMillis() + current.remainingSeconds.coerceAtLeast(0) * 1000L
        } else 0L
        NotificationHelper.updatePomodoroOngoingNotification(
            context = context,
            phaseTitle = current.phaseLabel,
            timeFormatted = current.formattedTime,
            subtitle = subtitle,
            isRunning = current.isRunning,
            endEpochMillis = endEpochMillis
        )
    }

    private fun currentConfig(state: PomodoroState) = PomodoroConfig(
        focusMinutes = state.focusMinutes,
        shortBreakMinutes = state.shortBreakMinutes,
        longBreakMinutes = state.longBreakMinutes,
        roundsBeforeLongBreak = state.roundsBeforeLongBreak
    )

    private fun flushPartialFocusLog(completedSession: Boolean = false, urgesDefeated: Int = 0) {
        val logged = elapsedFocusSeconds
        elapsedFocusSeconds = 0L
        val taskId = _state.value.linkedTaskId
        if (logged >= 15L || completedSession) {
            val safeDuration = maxOf(logged, if (completedSession) 60L else 0L)
            scope.launch(Dispatchers.IO) {
                usageLogRepository.recordUsage(
                    packageName = context.packageName,
                    durationSeconds = safeDuration,
                    logType = UsageLogType.STUDY
                )
                if (completedSession) {
                    val sessionId = focusSessionRepository.recordCompletedSession(
                        durationSeconds = safeDuration,
                        urgesDefeated = urgesDefeated,
                        linkedTaskId = taskId
                    )
                    _state.update { it.copy(pendingReflectionSessionId = sessionId) }
                    if (taskId != null && taskId > 0L) {
                        studyTaskRepository.incrementCompletedPomodoros(taskId)
                    }
                }
                val settings = preferencesRepository.settings.first()
                if (settings.studyToUnlockEnabled) {
                    val earned = StudyUnlockEngine.earnedSecondsForStudy(
                        studiedSeconds = safeDuration,
                        ratioFocusMinutes = settings.studyEarnFocusMinutes,
                        ratioBreakMinutes = settings.studyEarnBreakMinutes
                    )
                    preferencesRepository.adjustEarnedBreakSeconds(earned)
                }
                if (completedSession || safeDuration >= 300L) {
                    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
                    val nowDate = LocalDate.now()
                    val today = nowDate.format(fmt)
                    val yesterday = nowDate.minusDays(1).format(fmt)
                    val twoDaysAgo = nowDate.minusDays(2).format(fmt)
                    val weekFields = java.time.temporal.WeekFields.ISO
                    val weekKey = "${nowDate.get(weekFields.weekBasedYear())}-W${nowDate.get(weekFields.weekOfWeekBasedYear())}"
                    preferencesRepository.recordStudyStreak(today, yesterday, twoDaysAgo, weekKey)
                    val app = context.applicationContext as? com.focusguard.app.FocusGuardApplication
                    if (app != null) {
                        val nowHour = java.time.LocalTime.now().hour
                        app.container.neuralEngine.trainOnline(
                            features = com.focusguard.app.domain.neural.NeuralFeatures(
                                hourOfDay = nowHour,
                                isWeekend = nowDate.dayOfWeek == java.time.DayOfWeek.SATURDAY ||
                                    nowDate.dayOfWeek == java.time.DayOfWeek.SUNDAY,
                                studyMinutesToday = (safeDuration / 60f).coerceAtLeast(5f),
                                historicalRelapseRateAtHour = app.container.neuralEngine.getHistoricalRelapseRate(nowHour)
                            ),
                            didRelapse = false,
                            strategyUsed = com.focusguard.app.domain.neural.InterventionStrategy.PINNED_NOTE_RECALL,
                            strategyRewardPositive = true
                        )
                        preferencesRepository.setNeuralWeightsJson(app.container.neuralEngine.exportToJson())
                    }
                }
                FocusGuardWidgetProvider.refreshAll(context)
            }
        }
    }
}
