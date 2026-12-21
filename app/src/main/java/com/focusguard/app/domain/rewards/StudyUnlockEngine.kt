package com.focusguard.app.domain.rewards

/**
 * Pure-Kotlin Study-to-Unlock (Dopamine Swap) engine.
 * Converts completed study focus time and tasks into earned recreational break balance.
 */
object StudyUnlockEngine {

    fun earnedSecondsForStudy(
        studiedSeconds: Long,
        ratioFocusMinutes: Int,
        ratioBreakMinutes: Int
    ): Long {
        if (studiedSeconds <= 0L) return 0L
        val safeFocus = ratioFocusMinutes.coerceAtLeast(1).toDouble()
        val safeBreak = ratioBreakMinutes.coerceAtLeast(1).toDouble()
        return (studiedSeconds.toDouble() * (safeBreak / safeFocus)).toLong()
    }

    fun earnedSecondsForTaskCompletion(bonusMinutes: Int = 2): Long =
        bonusMinutes.coerceAtLeast(1) * 60L

    fun consumeBreakSeconds(
        currentBalanceSeconds: Long,
        spentSeconds: Long
    ): Long {
        if (spentSeconds <= 0L) return currentBalanceSeconds.coerceAtLeast(0L)
        return (currentBalanceSeconds - spentSeconds).coerceAtLeast(0L)
    }

    fun isSocialLockedByBalance(
        studyToUnlockEnabled: Boolean,
        earnedBalanceSeconds: Long
    ): Boolean = studyToUnlockEnabled && earnedBalanceSeconds <= 0L

    fun formatBalance(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val mins = total / 60L
        val secs = total % 60L
        return if (mins > 0L) "${mins}m ${secs}s" else "${secs}s"
    }
}
