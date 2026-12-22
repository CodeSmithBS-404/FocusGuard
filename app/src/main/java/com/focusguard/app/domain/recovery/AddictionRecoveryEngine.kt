package com.focusguard.app.domain.recovery

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class RecoveryPace(val label: String, val weeklyReductionFraction: Float) {
    GENTLE("Gentle (-8%/wk)", 0.08f),
    BALANCED("Balanced (-12%/wk)", 0.12f),
    FOCUSED("Focused (-18%/wk)", 0.18f)
}

enum class HabitSeverity(val label: String) {
    HEALTHY("Healthy"),
    MILD("Mild"),
    MODERATE("Moderate"),
    HEAVY("Heavy")
}

enum class RecoveryStage(
    val level: Int,
    val title: String,
    val summary: String,
    val speedBumpSeconds: Int,
    val enforceOpenTrafficCap: Boolean,
    val requireIntentionCheck: Boolean,
    val autoExitOnLimit: Boolean
) {
    AWARENESS(
        level = 1,
        title = "Awareness",
        summary = "Soft nudges · 90% baseline cap · 4s mindful pause",
        speedBumpSeconds = 0,
        enforceOpenTrafficCap = false,
        requireIntentionCheck = false,
        autoExitOnLimit = false
    ),
    SPEED_BUMPS(
        level = 2,
        title = "Speed Bumps",
        summary = "3s pre-open pause · tighter continuous sessions",
        speedBumpSeconds = 3,
        enforceOpenTrafficCap = false,
        requireIntentionCheck = false,
        autoExitOnLimit = false
    ),
    TRAFFIC_CONTROL(
        level = 3,
        title = "Traffic Control",
        summary = "Daily open-count cap · 5m bounce lock · media pause",
        speedBumpSeconds = 4,
        enforceOpenTrafficCap = true,
        requireIntentionCheck = false,
        autoExitOnLimit = false
    ),
    DEEP_REWIRING(
        level = 4,
        title = "Deep Rewiring",
        summary = "6s intention check · Study-to-Unlock · auto exit",
        speedBumpSeconds = 6,
        enforceOpenTrafficCap = true,
        requireIntentionCheck = true,
        autoExitOnLimit = true
    ),
    HEALTHY_MASTERY(
        level = 5,
        title = "Healthy Mastery",
        summary = "Balanced maintenance (≤25–30m/day) · calm check-ins",
        speedBumpSeconds = 3,
        enforceOpenTrafficCap = true,
        requireIntentionCheck = false,
        autoExitOnLimit = false
    );

    companion object {
        fun fromLevel(level: Int): RecoveryStage =
            entries.firstOrNull { it.level == level.coerceIn(1, 5) } ?: AWARENESS
    }
}

data class HabitBaseline(
    val baselineDailyMinutes: Int,
    val baselineDailyOpens: Int,
    val baselineAvgSessionMinutes: Int,
    val peakHours: List<Int>,
    val severity: HabitSeverity
)

data class TaperingTarget(
    val dailyMinutesCap: Int,
    val dailyOpensCap: Int,
    val sessionLimitMinutes: Int,
    val stageLevel: Int,
    val plateaued: Boolean = false,
    val statusNote: String = ""
)

/**
 * Pure-Kotlin Adaptive Screen Addiction Recovery & Gradual Tapering Engine.
 * - Starts achievable at 90% of real 7-day baseline (no shock cliff).
 * - Steps down minutes, session length, and daily open traffic every 7 days
 *   OR after 3 consecutive clean days under both minute & open caps.
 * - Relapse-safe plateauing (holds steady or softens +5%) after 2 consecutive missed days.
 */
object AddictionRecoveryEngine {

    const val DEFAULT_HEALTHY_MINUTES_TARGET = 25
    const val DEFAULT_HEALTHY_OPENS_TARGET = 8
    const val MIN_DAILY_MINUTES_CAP = 10
    const val MIN_DAILY_OPENS_CAP = 4
    const val MIN_SESSION_LIMIT_MINUTES = 5

    fun classifySeverity(dailyMinutes: Int, dailyOpens: Int): HabitSeverity = when {
        dailyMinutes >= 90 || dailyOpens >= 25 -> HabitSeverity.HEAVY
        dailyMinutes >= 45 || dailyOpens >= 15 -> HabitSeverity.MODERATE
        dailyMinutes >= 25 || dailyOpens >= 9 -> HabitSeverity.MILD
        else -> HabitSeverity.HEALTHY
    }

    fun computeBaseline(
        dailyMinutesLast7Days: List<Int>,
        dailyOpensLast7Days: List<Int>,
        sessionLengthsMinutes: List<Int> = emptyList(),
        hourlyUsageSeconds: Map<Int, Long> = emptyMap()
    ): HabitBaseline {
        val activeMinDays = dailyMinutesLast7Days.filter { it >= 0 }.ifEmpty { listOf(30) }
        val activeOpenDays = dailyOpensLast7Days.filter { it >= 0 }.ifEmpty { listOf(10) }

        val avgMins = (activeMinDays.sum().toFloat() / activeMinDays.size).roundToInt().coerceAtLeast(1)
        val avgOpens = (activeOpenDays.sum().toFloat() / activeOpenDays.size).roundToInt().coerceAtLeast(1)
        val avgSess = if (sessionLengthsMinutes.isNotEmpty()) {
            (sessionLengthsMinutes.sum().toFloat() / sessionLengthsMinutes.size).roundToInt().coerceAtLeast(1)
        } else {
            (avgMins.toFloat() / avgOpens.coerceAtLeast(1)).roundToInt().coerceIn(3, 45)
        }

        val peakHours = hourlyUsageSeconds.entries
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key }

        return HabitBaseline(
            baselineDailyMinutes = avgMins,
            baselineDailyOpens = avgOpens,
            baselineAvgSessionMinutes = avgSess,
            peakHours = peakHours,
            severity = classifySeverity(avgMins, avgOpens)
        )
    }

    /**
     * Week 1 starts achievable at 90% of the user's real baseline (never below healthy targets).
     */
    fun initialTaperingTargets(
        baseline: HabitBaseline,
        targetMinutes: Int = DEFAULT_HEALTHY_MINUTES_TARGET,
        targetOpens: Int = DEFAULT_HEALTHY_OPENS_TARGET
    ): TaperingTarget {
        val safeTargetMin = targetMinutes.coerceIn(MIN_DAILY_MINUTES_CAP, 120)
        val safeTargetOpens = targetOpens.coerceIn(MIN_DAILY_OPENS_CAP, 40)

        val week1Mins = if (baseline.baselineDailyMinutes <= safeTargetMin) {
            baseline.baselineDailyMinutes.coerceAtLeast(safeTargetMin)
        } else {
            floor(baseline.baselineDailyMinutes * 0.90f).toInt().coerceAtLeast(safeTargetMin)
        }
        val week1Opens = if (baseline.baselineDailyOpens <= safeTargetOpens) {
            baseline.baselineDailyOpens.coerceAtLeast(safeTargetOpens)
        } else {
            floor(baseline.baselineDailyOpens * 0.90f).toInt().coerceAtLeast(safeTargetOpens)
        }
        val week1Sess = (baseline.baselineAvgSessionMinutes.coerceIn(MIN_SESSION_LIMIT_MINUTES, 20))
            .coerceAtMost(week1Mins)

        return TaperingTarget(
            dailyMinutesCap = week1Mins,
            dailyOpensCap = week1Opens,
            sessionLimitMinutes = week1Sess,
            stageLevel = 1,
            plateaued = false,
            statusNote = "Week 1 starts at 90% of your baseline for a smooth win."
        )
    }

    /**
     * Calculates next step-down or relapse-safe plateau based on recent adherence.
     */
    fun computeNextStepTargets(
        currentDailyMinutesCap: Int,
        currentDailyOpensCap: Int,
        currentSessionLimitMinutes: Int,
        currentStageLevel: Int,
        pace: RecoveryPace,
        consecutiveCleanDays: Int,
        consecutiveMissedDays: Int,
        daysSinceLastStep: Int,
        targetMinutes: Int = DEFAULT_HEALTHY_MINUTES_TARGET,
        targetOpens: Int = DEFAULT_HEALTHY_OPENS_TARGET,
        softenOnRelapse: Boolean = true
    ): TaperingTarget {
        val safeTargetMin = targetMinutes.coerceIn(MIN_DAILY_MINUTES_CAP, 120)
        val safeTargetOpens = targetOpens.coerceIn(MIN_DAILY_OPENS_CAP, 40)
        val safeStage = currentStageLevel.coerceIn(1, 5)

        // Relapse-safe plateauing after 2 consecutive missed days (zero shame, gentle buffer)
        if (consecutiveMissedDays >= 2) {
            val nextMins = if (softenOnRelapse) {
                ceil(currentDailyMinutesCap * 1.05f).toInt().coerceAtLeast(currentDailyMinutesCap + 1)
            } else {
                currentDailyMinutesCap
            }
            val nextOpens = if (softenOnRelapse) {
                ceil(currentDailyOpensCap * 1.05f).toInt().coerceAtLeast(currentDailyOpensCap + 1)
            } else {
                currentDailyOpensCap
            }
            return TaperingTarget(
                dailyMinutesCap = nextMins.coerceAtMost(360),
                dailyOpensCap = nextOpens.coerceAtMost(100),
                sessionLimitMinutes = currentSessionLimitMinutes.coerceAtLeast(MIN_SESSION_LIMIT_MINUTES),
                stageLevel = safeStage,
                plateaued = true,
                statusNote = "Holding steady with a gentle buffer while your rhythm resets."
            )
        }

        // Step down after 7-day cycle OR 3 consecutive clean days under both caps
        val shouldStepDown = consecutiveCleanDays >= 3 || (daysSinceLastStep >= 7 && consecutiveMissedDays == 0)
        if (!shouldStepDown) {
            return TaperingTarget(
                dailyMinutesCap = currentDailyMinutesCap,
                dailyOpensCap = currentDailyOpensCap,
                sessionLimitMinutes = currentSessionLimitMinutes,
                stageLevel = safeStage,
                plateaued = false,
                statusNote = "Stay under ${currentDailyMinutesCap}m & $currentDailyOpensCap opens to unlock the next step."
            )
        }

        val factor = 1f - pace.weeklyReductionFraction
        val steppedMins = floor(currentDailyMinutesCap * factor).toInt()
            .coerceAtMost(if (currentDailyMinutesCap > safeTargetMin) currentDailyMinutesCap - 1 else safeTargetMin)
            .coerceAtLeast(safeTargetMin)
        val steppedOpens = floor(currentDailyOpensCap * factor).toInt()
            .coerceAtMost(if (currentDailyOpensCap > safeTargetOpens) currentDailyOpensCap - 1 else safeTargetOpens)
            .coerceAtLeast(safeTargetOpens)
        val steppedSess = floor(currentSessionLimitMinutes * 0.92f).toInt()
            .coerceAtLeast(MIN_SESSION_LIMIT_MINUTES)
            .coerceAtMost(steppedMins)

        val nextStage = recommendNextStage(
            currentStageLevel = safeStage,
            consecutiveCleanDays = consecutiveCleanDays,
            reachedTarget = steppedMins <= safeTargetMin && steppedOpens <= safeTargetOpens
        )

        val note = if (nextStage == 5) {
            "Healthy target reached! Maintaining calm balance."
        } else {
            "Stepped down to ${steppedMins}m & $steppedOpens opens · Stage $nextStage."
        }

        return TaperingTarget(
            dailyMinutesCap = steppedMins,
            dailyOpensCap = steppedOpens,
            sessionLimitMinutes = steppedSess,
            stageLevel = nextStage,
            plateaued = false,
            statusNote = note
        )
    }

    fun recommendNextStage(
        currentStageLevel: Int,
        consecutiveCleanDays: Int,
        reachedTarget: Boolean
    ): Int {
        val current = currentStageLevel.coerceIn(1, 5)
        if (reachedTarget) return 5
        return if (consecutiveCleanDays >= 3 && current < 4) {
            (current + 1).coerceIn(1, 5)
        } else {
            current
        }
    }

    fun computeReductionPercent(baseline: Int, current: Int): Int {
        if (baseline <= 0) return 0
        val diff = baseline - current
        return ((diff.toFloat() / baseline.toFloat()) * 100f).roundToInt().coerceIn(-100, 100)
    }

    fun predictNextWeekLimits(
        currentDailyMinutesCap: Int,
        currentDailyOpensCap: Int,
        pace: RecoveryPace,
        targetMinutes: Int = DEFAULT_HEALTHY_MINUTES_TARGET,
        targetOpens: Int = DEFAULT_HEALTHY_OPENS_TARGET
    ): Pair<Int, Int> {
        val factor = 1f - pace.weeklyReductionFraction
        val nextMins = floor(currentDailyMinutesCap * factor).toInt().coerceAtLeast(targetMinutes)
        val nextOpens = floor(currentDailyOpensCap * factor).toInt().coerceAtLeast(targetOpens)
        return nextMins to nextOpens
    }
}
