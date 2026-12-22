package com.focusguard.app

import com.focusguard.app.domain.timer.PomodoroConfig
import com.focusguard.app.domain.timer.PomodoroEngine
import com.focusguard.app.domain.timer.PomodoroPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {

    @Test
    fun fullCycleTransitionsFocusShortLongBreakAndResetsRound() {
        val cfg = PomodoroConfig(
            focusMinutes = 25,
            shortBreakMinutes = 5,
            longBreakMinutes = 15,
            roundsBeforeLongBreak = 3
        )

        // Focus 1 -> Short Break 1
        val t1 = PomodoroEngine.advancePhase(PomodoroPhase.FOCUS, 1, cfg, autoStartBreaks = true, autoStartNextFocus = false)
        assertEquals(PomodoroPhase.SHORT_BREAK, t1.nextPhase)
        assertEquals(1, t1.nextRound)
        assertEquals(5 * 60, t1.nextDurationSeconds)
        assertTrue(t1.completedFocusRound)
        assertTrue(t1.shouldAutoStart)

        // Short Break 1 -> Focus 2
        val t2 = PomodoroEngine.advancePhase(PomodoroPhase.SHORT_BREAK, 1, cfg, autoStartBreaks = true, autoStartNextFocus = false)
        assertEquals(PomodoroPhase.FOCUS, t2.nextPhase)
        assertEquals(2, t2.nextRound)
        assertEquals(25 * 60, t2.nextDurationSeconds)
        assertFalse(t2.shouldAutoStart)

        // Focus 3 (final round) -> Long Break
        val t3 = PomodoroEngine.advancePhase(PomodoroPhase.FOCUS, 3, cfg, autoStartBreaks = false, autoStartNextFocus = true)
        assertEquals(PomodoroPhase.LONG_BREAK, t3.nextPhase)
        assertEquals(15 * 60, t3.nextDurationSeconds)
        assertTrue(t3.completedFocusRound)

        // Long Break -> Focus 1 (round reset!)
        val t4 = PomodoroEngine.advancePhase(PomodoroPhase.LONG_BREAK, 3, cfg, autoStartBreaks = false, autoStartNextFocus = true)
        assertEquals(PomodoroPhase.FOCUS, t4.nextPhase)
        assertEquals(1, t4.nextRound)
        assertTrue(t4.shouldAutoStart)
    }

    @Test
    fun manualBoundsValidationRejectsInvalidAndZeroInputs() {
        assertNull(PomodoroEngine.parseBoundedInt("", 1, 180))
        assertNull(PomodoroEngine.parseBoundedInt("0", 1, 180))
        assertNull(PomodoroEngine.parseBoundedInt("181", 1, 180))
        assertNull(PomodoroEngine.parseBoundedInt("abc", 1, 180))
        assertEquals(25, PomodoroEngine.parseBoundedInt("25", 1, 180))
        assertEquals(180, PomodoroEngine.parseBoundedInt("180", 1, 180))

        val clamped = PomodoroConfig(
            focusMinutes = 0,
            shortBreakMinutes = 999,
            longBreakMinutes = 2,
            roundsBeforeLongBreak = 12
        ).validated()
        assertEquals(1, clamped.focusMinutes)
        assertEquals(60, clamped.shortBreakMinutes)
        assertEquals(5, clamped.longBreakMinutes)
        assertEquals(8, clamped.roundsBeforeLongBreak)
    }

    @Test
    fun flowExtensionAndElapsedRealtimeCountdownWorkCleanly() {
        val (rem, total) = PomodoroEngine.extendFlow(remainingSeconds = 0, totalPhaseSeconds = 1500)
        assertEquals(300, rem)
        assertEquals(1500, total)

        val (rem2, total2) = PomodoroEngine.extendFlow(remainingSeconds = 1400, totalPhaseSeconds = 1500)
        assertEquals(1700, rem2)
        assertEquals(1700, total2)

        assertEquals(60, PomodoroEngine.computeRemainingSeconds(endElapsedMillis = 160_000L, nowElapsedMillis = 100_000L))
        assertEquals(0, PomodoroEngine.computeRemainingSeconds(endElapsedMillis = 90_000L, nowElapsedMillis = 100_000L))
    }
}
