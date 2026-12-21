package com.focusguard.app.domain.timer

import android.content.Context
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.data.repository.UsageLogRepository
import com.focusguard.app.domain.rewards.StudyUnlockEngine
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
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class PomodoroPhase {
    IDLE, FOCUS, BREAK
}

data class PomodoroState(
    val phase: PomodoroPhase = PomodoroPhase.IDLE,
    val isRunning: Boolean = false,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val remainingSeconds: Int = 25 * 60,
    val totalPhaseSeconds: Int = 25 * 60,
    val completedSessions: Int = 0
) {
    val isStrictLockActive: Boolean
        get() = phase == PomodoroPhase.FOCUS && isRunning

    val progress: Float
        get() = if (totalPhaseSeconds > 0) {
            1f - (remainingSeconds.toFloat() / totalPhaseSeconds.toFloat())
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
    private val usageLogRepository: UsageLogRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null
    private var elapsedFocusSeconds: Long = 0L

    private val _state = MutableStateFlow(PomodoroState())
    val state: StateFlow<PomodoroState> = _state.asStateFlow()

    fun selectPreset(focusMinutes: Int, breakMinutes: Int) {
        val safeFocus = focusMinutes.coerceIn(5, 120)
        val safeBreak = breakMinutes.coerceIn(1, 30)
        if (_state.value.isRunning) return
        _state.update {
            it.copy(
                phase = PomodoroPhase.IDLE,
                focusMinutes = safeFocus,
                breakMinutes = safeBreak,
                remainingSeconds = safeFocus * 60,
                totalPhaseSeconds = safeFocus * 60
            )
        }
    }

    fun startOrResume() {
        val current = _state.value
        if (current.isRunning) return

        val nextPhase = if (current.phase == PomodoroPhase.IDLE) PomodoroPhase.FOCUS else current.phase
        val total = if (current.phase == PomodoroPhase.IDLE) current.focusMinutes * 60 else current.totalPhaseSeconds
        val remaining = if (current.phase == PomodoroPhase.IDLE) total else current.remainingSeconds.coerceAtLeast(1)

        _state.update {
            it.copy(
                phase = nextPhase,
                isRunning = true,
                totalPhaseSeconds = total,
                remainingSeconds = remaining
            )
        }

        if (nextPhase == PomodoroPhase.FOCUS) {
            scope.launch {
                preferencesRepository.setStrictStudyLock(
                    active = true,
                    endsAtMillis = System.currentTimeMillis() + remaining * 1000L
                )
            }
        }

        startTicker()
    }

    fun pause() {
        tickerJob?.cancel()
        _state.update { it.copy(isRunning = false) }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
    }

    fun reset() {
        tickerJob?.cancel()
        flushPartialFocusLog()
        val current = _state.value
        _state.update {
            it.copy(
                phase = PomodoroPhase.IDLE,
                isRunning = false,
                remainingSeconds = current.focusMinutes * 60,
                totalPhaseSeconds = current.focusMinutes * 60
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
    }

    fun skipPhase() {
        tickerJob?.cancel()
        val current = _state.value
        if (current.phase == PomodoroPhase.FOCUS) {
            flushPartialFocusLog()
            transitionToBreak()
        } else {
            transitionToFocusReady()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                delay(1_000L)
                val current = _state.value
                if (!current.isRunning) break

                if (current.phase == PomodoroPhase.FOCUS) {
                    elapsedFocusSeconds += 1L
                }

                if (current.remainingSeconds <= 1) {
                    if (current.phase == PomodoroPhase.FOCUS) {
                        flushPartialFocusLog(completedSession = true)
                        _state.update { it.copy(completedSessions = it.completedSessions + 1) }
                        NotificationHelper.showPomodoroCompleteNotification(
                            context = context,
                            completedFocus = true,
                            nextMinutes = current.breakMinutes
                        )
                        transitionToBreak()
                    } else {
                        NotificationHelper.showPomodoroCompleteNotification(
                            context = context,
                            completedFocus = false,
                            nextMinutes = current.focusMinutes
                        )
                        transitionToFocusReady()
                    }
                    break
                } else {
                    _state.update { it.copy(remainingSeconds = it.remainingSeconds - 1) }
                }
            }
        }
    }

    private fun transitionToBreak() {
        val breakSec = _state.value.breakMinutes * 60
        _state.update {
            it.copy(
                phase = PomodoroPhase.BREAK,
                isRunning = false,
                remainingSeconds = breakSec,
                totalPhaseSeconds = breakSec
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
    }

    private fun transitionToFocusReady() {
        val focusSec = _state.value.focusMinutes * 60
        _state.update {
            it.copy(
                phase = PomodoroPhase.IDLE,
                isRunning = false,
                remainingSeconds = focusSec,
                totalPhaseSeconds = focusSec
            )
        }
        scope.launch {
            preferencesRepository.setStrictStudyLock(active = false)
        }
    }

    private fun flushPartialFocusLog(completedSession: Boolean = false) {
        val logged = elapsedFocusSeconds
        elapsedFocusSeconds = 0L
        if (logged >= 15L) {
            scope.launch(Dispatchers.IO) {
                usageLogRepository.recordUsage(
                    packageName = context.packageName,
                    durationSeconds = logged,
                    logType = UsageLogType.STUDY
                )
                val settings = preferencesRepository.settings.first()
                if (settings.studyToUnlockEnabled) {
                    val earned = StudyUnlockEngine.earnedSecondsForStudy(
                        studiedSeconds = logged,
                        ratioFocusMinutes = settings.studyEarnFocusMinutes,
                        ratioBreakMinutes = settings.studyEarnBreakMinutes
                    )
                    preferencesRepository.adjustEarnedBreakSeconds(earned)
                }
                if (completedSession || logged >= 300L) {
                    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
                    val today = LocalDate.now().format(fmt)
                    val yesterday = LocalDate.now().minusDays(1).format(fmt)
                    preferencesRepository.recordStudyStreak(today, yesterday)
                }
                FocusGuardWidgetProvider.refreshAll(context)
            }
        }
    }
}
