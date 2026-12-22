package com.focusguard.app

import com.focusguard.app.domain.recovery.AddictionRecoveryEngine
import com.focusguard.app.domain.recovery.HabitSeverity
import com.focusguard.app.domain.recovery.RecoveryPace
import com.focusguard.app.domain.recovery.RecoveryStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddictionRecoveryEngineTest {

    @Test
    fun computes7DayBaselineAndStartsWeekOneAt90Percent() {
        val baseline = AddictionRecoveryEngine.computeBaseline(
            dailyMinutesLast7Days = listOf(100, 90, 110, 100, 95, 105, 100),
            dailyOpensLast7Days = listOf(20, 22, 18, 20, 20, 20, 20),
            sessionLengthsMinutes = listOf(10, 12, 8, 10),
            hourlyUsageSeconds = mapOf(22 to 5400L, 21 to 3600L, 9 to 600L)
        )
        assertEquals(100, baseline.baselineDailyMinutes)
        assertEquals(20, baseline.baselineDailyOpens)
        assertEquals(10, baseline.baselineAvgSessionMinutes)
        assertEquals(HabitSeverity.HEAVY, baseline.severity)
        assertEquals(listOf(22, 21), baseline.peakHours)

        val week1 = AddictionRecoveryEngine.initialTaperingTargets(baseline)
        assertEquals(90, week1.dailyMinutesCap) // 90% of 100
        assertEquals(18, week1.dailyOpensCap)   // 90% of 20
        assertEquals(1, week1.stageLevel)
        assertFalse(week1.plateaued)
    }

    @Test
    fun stepsDownMinutesAndOpensAfterThreeCleanDaysOrSevenDayCycle() {
        val stepped = AddictionRecoveryEngine.computeNextStepTargets(
            currentDailyMinutesCap = 100,
            currentDailyOpensCap = 20,
            currentSessionLimitMinutes = 12,
            currentStageLevel = 1,
            pace = RecoveryPace.BALANCED,
            consecutiveCleanDays = 3,
            consecutiveMissedDays = 0,
            daysSinceLastStep = 3
        )
        assertEquals(88, stepped.dailyMinutesCap) // floor(100 * 0.88)
        assertEquals(17, stepped.dailyOpensCap)   // floor(20 * 0.88) = 17
        assertEquals(2, stepped.stageLevel)       // progressed Stage 1 -> 2
        assertFalse(stepped.plateaued)
    }

    @Test
    fun plateausWithGentleBufferAfterTwoConsecutiveMissedDays() {
        val held = AddictionRecoveryEngine.computeNextStepTargets(
            currentDailyMinutesCap = 60,
            currentDailyOpensCap = 12,
            currentSessionLimitMinutes = 10,
            currentStageLevel = 2,
            pace = RecoveryPace.FOCUSED,
            consecutiveCleanDays = 0,
            consecutiveMissedDays = 2,
            daysSinceLastStep = 7
        )
        assertTrue(held.plateaued)
        assertTrue(held.dailyMinutesCap >= 60)
        assertTrue(held.dailyOpensCap >= 12)
        assertEquals(2, held.stageLevel) // never punishes stage down or up
    }

    @Test
    fun clampsStageProgressionAndComputesReductionPercent() {
        assertEquals(5, RecoveryStage.fromLevel(99).level)
        assertEquals(1, RecoveryStage.fromLevel(-2).level)
        assertEquals(5, AddictionRecoveryEngine.recommendNextStage(4, 3, reachedTarget = true))
        assertEquals(40, AddictionRecoveryEngine.computeReductionPercent(baseline = 100, current = 60))
        assertEquals(50, AddictionRecoveryEngine.computeReductionPercent(baseline = 20, current = 10))
    }
}
