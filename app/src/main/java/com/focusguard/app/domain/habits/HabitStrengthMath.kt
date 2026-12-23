package com.focusguard.app.domain.habits

import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Pure-Kotlin 66-Day Habit Formation Strength (%) & Streak math with weekly Streak Freeze support.
 * - Full completion adds 1.0 credit.
 * - 2-Minute Starter completion adds 0.65 credit (keeps momentum & streak alive!).
 */
object HabitStrengthMath {

    /**
     * Smooth saturating asymptotic curve (based on Lally et al. 66-day habit research):
     * 0 credits -> 0%, 22 credits -> ~63%, 44 credits -> ~86%, 66 credits -> ~95%, 100+ -> 100%.
     */
    fun computeFormationStrengthPercent(weightedCompletions: Double): Int {
        if (weightedCompletions <= 0.0) return 0
        val raw = (1.0 - exp(-weightedCompletions / 22.0)) * 100.0
        return raw.roundToInt().coerceIn(0, 100)
    }

    /**
     * Computes current consecutive-day streak from sorted descending completion dateKeys (YYYY-MM-DD),
     * optionally bridging a single missed day when weekly Streak Freeze is available.
     */
    fun computeCurrentStreak(
        completedDateKeysDesc: Set<String>,
        todayKey: String,
        yesterdayKey: String,
        previousDaysOrderedDesc: List<String>,
        allowSingleFreeze: Boolean = true
    ): Int {
        if (completedDateKeysDesc.isEmpty()) return 0
        val startFromToday = todayKey in completedDateKeysDesc
        val startFromYesterday = yesterdayKey in completedDateKeysDesc
        if (!startFromToday && !startFromYesterday) return 0

        var streak = 0
        var freezeUsed = false
        for (dateKey in previousDaysOrderedDesc) {
            if (dateKey == todayKey && !startFromToday) continue
            if (dateKey in completedDateKeysDesc) {
                streak++
            } else if (allowSingleFreeze && !freezeUsed && streak > 0) {
                freezeUsed = true
            } else {
                break
            }
        }
        return streak
    }

    fun computeGoalProgressPercent(completedMilestones: Int, totalMilestones: Int): Int {
        if (totalMilestones <= 0) return 0
        return ((completedMilestones.toFloat() / totalMilestones.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    }
}
