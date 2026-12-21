package com.focusguard.app

import com.focusguard.app.domain.rewards.StudyUnlockEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyUnlockEngineTest {

    @Test
    fun computesEarnedBreakMinutesFromFocusRatio() {
        val earned = StudyUnlockEngine.earnedSecondsForStudy(
            studiedSeconds = 25 * 60L,
            ratioFocusMinutes = 25,
            ratioBreakMinutes = 10
        )
        assertEquals(10 * 60L, earned)
    }

    @Test
    fun consumesBalanceClampedAtZeroAndLocksSocial() {
        assertEquals(120L, StudyUnlockEngine.consumeBreakSeconds(300L, 180L))
        assertEquals(0L, StudyUnlockEngine.consumeBreakSeconds(100L, 500L))
        assertTrue(StudyUnlockEngine.isSocialLockedByBalance(studyToUnlockEnabled = true, earnedBalanceSeconds = 0L))
        assertFalse(StudyUnlockEngine.isSocialLockedByBalance(studyToUnlockEnabled = true, earnedBalanceSeconds = 60L))
        assertFalse(StudyUnlockEngine.isSocialLockedByBalance(studyToUnlockEnabled = false, earnedBalanceSeconds = 0L))
    }
}
