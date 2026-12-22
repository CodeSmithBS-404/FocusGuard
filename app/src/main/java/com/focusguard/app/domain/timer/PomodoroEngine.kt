package com.focusguard.app.domain.timer

enum class PomodoroPhase {
    IDLE,
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK
}

data class PomodoroConfig(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val roundsBeforeLongBreak: Int = 4
) {
    fun validated(): PomodoroConfig = PomodoroConfig(
        focusMinutes = focusMinutes.coerceIn(MIN_FOCUS_MIN, MAX_FOCUS_MIN),
        shortBreakMinutes = shortBreakMinutes.coerceIn(MIN_SHORT_BREAK_MIN, MAX_SHORT_BREAK_MIN),
        longBreakMinutes = longBreakMinutes.coerceIn(MIN_LONG_BREAK_MIN, MAX_LONG_BREAK_MIN),
        roundsBeforeLongBreak = roundsBeforeLongBreak.coerceIn(MIN_ROUNDS, MAX_ROUNDS)
    )

    companion object {
        const val MIN_FOCUS_MIN = 1
        const val MAX_FOCUS_MIN = 180
        const val MIN_SHORT_BREAK_MIN = 1
        const val MAX_SHORT_BREAK_MIN = 60
        const val MIN_LONG_BREAK_MIN = 5
        const val MAX_LONG_BREAK_MIN = 90
        const val MIN_ROUNDS = 2
        const val MAX_ROUNDS = 8
        const val FLOW_EXTENSION_SECONDS = 5 * 60
    }
}

data class PomodoroTransition(
    val nextPhase: PomodoroPhase,
    val nextRound: Int,
    val nextDurationSeconds: Int,
    val completedFocusRound: Boolean,
    val shouldAutoStart: Boolean
)

/**
 * Pure-Kotlin Pomodoro Technique state machine (zero Android dependencies, 100% unit-testable).
 * Supports Focus -> Short Break -> Focus -> ... -> Long Break cycles, strict manual bounds,
 * elapsedRealtime drift-free countdown math, and +5 min Flow Extension.
 */
object PomodoroEngine {

    fun parseBoundedInt(raw: String, min: Int, max: Int): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parsed = trimmed.toIntOrNull() ?: return null
        return if (parsed in min..max) parsed else null
    }

    fun computeRemainingSeconds(endElapsedMillis: Long, nowElapsedMillis: Long): Int {
        val remainingMillis = (endElapsedMillis - nowElapsedMillis).coerceAtLeast(0L)
        return ((remainingMillis + 999L) / 1000L).toInt()
    }

    fun durationSecondsFor(phase: PomodoroPhase, config: PomodoroConfig): Int {
        val safe = config.validated()
        return when (phase) {
            PomodoroPhase.IDLE, PomodoroPhase.FOCUS -> safe.focusMinutes * 60
            PomodoroPhase.SHORT_BREAK -> safe.shortBreakMinutes * 60
            PomodoroPhase.LONG_BREAK -> safe.longBreakMinutes * 60
        }
    }

    fun extendFlow(
        remainingSeconds: Int,
        totalPhaseSeconds: Int,
        extraSeconds: Int = PomodoroConfig.FLOW_EXTENSION_SECONDS
    ): Pair<Int, Int> {
        val safeExtra = extraSeconds.coerceAtLeast(60)
        val newRemaining = remainingSeconds.coerceAtLeast(0) + safeExtra
        val newTotal = maxOf(totalPhaseSeconds, newRemaining)
        return newRemaining to newTotal
    }

    fun advancePhase(
        currentPhase: PomodoroPhase,
        currentRound: Int,
        config: PomodoroConfig,
        autoStartBreaks: Boolean,
        autoStartNextFocus: Boolean
    ): PomodoroTransition {
        val safe = config.validated()
        val boundedRound = currentRound.coerceIn(1, safe.roundsBeforeLongBreak)

        return when (currentPhase) {
            PomodoroPhase.IDLE -> PomodoroTransition(
                nextPhase = PomodoroPhase.FOCUS,
                nextRound = 1,
                nextDurationSeconds = safe.focusMinutes * 60,
                completedFocusRound = false,
                shouldAutoStart = true
            )

            PomodoroPhase.FOCUS -> {
                val isLongBreakDue = boundedRound >= safe.roundsBeforeLongBreak
                val nextPhase = if (isLongBreakDue) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
                PomodoroTransition(
                    nextPhase = nextPhase,
                    nextRound = boundedRound,
                    nextDurationSeconds = durationSecondsFor(nextPhase, safe),
                    completedFocusRound = true,
                    shouldAutoStart = autoStartBreaks
                )
            }

            PomodoroPhase.SHORT_BREAK -> {
                val nextRound = (boundedRound + 1).coerceAtMost(safe.roundsBeforeLongBreak)
                PomodoroTransition(
                    nextPhase = PomodoroPhase.FOCUS,
                    nextRound = nextRound,
                    nextDurationSeconds = safe.focusMinutes * 60,
                    completedFocusRound = false,
                    shouldAutoStart = autoStartNextFocus
                )
            }

            PomodoroPhase.LONG_BREAK -> {
                PomodoroTransition(
                    nextPhase = PomodoroPhase.FOCUS,
                    nextRound = 1,
                    nextDurationSeconds = safe.focusMinutes * 60,
                    completedFocusRound = false,
                    shouldAutoStart = autoStartNextFocus
                )
            }
        }
    }

    fun phasePillLabel(phase: PomodoroPhase, currentRound: Int, totalRounds: Int): String = when (phase) {
        PomodoroPhase.IDLE -> "Ready · $currentRound/$totalRounds"
        PomodoroPhase.FOCUS -> "Focus $currentRound/$totalRounds"
        PomodoroPhase.SHORT_BREAK -> "Short Break"
        PomodoroPhase.LONG_BREAK -> "Long Break"
    }
}
