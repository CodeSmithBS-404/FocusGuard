package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.AppRecoveryPlanDao
import com.focusguard.app.data.local.dao.CravingTriggerDao
import com.focusguard.app.data.local.dao.TriggerCount
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.data.local.entity.AppRecoveryPlanEntity
import com.focusguard.app.data.local.entity.CravingTriggerEntity
import com.focusguard.app.domain.recovery.AddictionRecoveryEngine
import com.focusguard.app.domain.recovery.RecoveryPace
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class RecoveryRepository(
    private val planDao: AppRecoveryPlanDao,
    private val triggerDao: CravingTriggerDao
) {
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun observeAllPlans(): Flow<List<AppRecoveryPlanEntity>> = planDao.observeAllPlans()

    fun observeTopTriggersLast14Days(): Flow<List<TriggerCount>> =
        triggerDao.observeTopTriggersSince(LocalDate.now().minusDays(13).format(dateFormatter))

    suspend fun getPlan(packageName: String): AppRecoveryPlanEntity? = planDao.getPlan(packageName)

    suspend fun getAllPlansOnce(): List<AppRecoveryPlanEntity> = planDao.getAllPlansOnce()

    suspend fun upsertPlan(plan: AppRecoveryPlanEntity) = planDao.upsert(plan)

    suspend fun logTrigger(packageName: String, triggerLabel: String) {
        val nowDate = LocalDate.now()
        triggerDao.insert(
            CravingTriggerEntity(
                packageName = packageName,
                triggerLabel = triggerLabel,
                dateKey = nowDate.format(dateFormatter),
                hourOfDay = LocalTime.now().hour
            )
        )
        triggerDao.pruneOlderThan(nowDate.minusDays(30).format(dateFormatter))
    }

    /**
     * Initializes an achievable 90%-of-baseline tapering plan for tracked distraction apps
     * that don't yet have a recovery plan, using real 7-day history when available.
     */
    suspend fun ensurePlansFromHistory(
        distractionApps: List<AppLimitEntity>,
        weeklyAppMinutes: Map<String, List<Int>>,
        todayAppOpens: Map<String, Int>,
        pace: RecoveryPace = RecoveryPace.BALANCED
    ) {
        val existing = planDao.getAllPlansOnce().associateBy { it.packageName }
        val todayKey = LocalDate.now().format(dateFormatter)
        val toSave = mutableListOf<AppRecoveryPlanEntity>()

        distractionApps.forEach { app ->
            if (app.packageName !in existing) {
                val dailyMins = weeklyAppMinutes[app.packageName]
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf(app.dailyCapMinutes.coerceAtLeast(30))
                val approxOpens = listOf((todayAppOpens[app.packageName] ?: 12).coerceAtLeast(6))
                val baseline = AddictionRecoveryEngine.computeBaseline(
                    dailyMinutesLast7Days = dailyMins,
                    dailyOpensLast7Days = approxOpens
                )
                val initial = AddictionRecoveryEngine.initialTaperingTargets(baseline)
                toSave.add(
                    AppRecoveryPlanEntity(
                        packageName = app.packageName,
                        appName = app.appName,
                        baselineDailyMinutes = baseline.baselineDailyMinutes,
                        baselineDailyOpens = baseline.baselineDailyOpens,
                        baselineAvgSessionMinutes = baseline.baselineAvgSessionMinutes,
                        currentDailyMinutesCap = initial.dailyMinutesCap,
                        currentDailyOpensCap = initial.dailyOpensCap,
                        currentSessionLimitMinutes = initial.sessionLimitMinutes,
                        stageLevel = initial.stageLevel,
                        paceName = pace.name,
                        severityLabel = baseline.severity.label,
                        lastEvaluatedDateKey = todayKey,
                        lastStepDateKey = todayKey,
                        statusNote = initial.statusNote
                    )
                )
            }
        }
        if (toSave.isNotEmpty()) {
            planDao.upsertAll(toSave)
        }
    }

    /**
     * Evaluates yesterday's adherence and performs automatic gradual step-down OR relapse-safe plateau.
     */
    suspend fun evaluateDailyRollover(
        yesterdayDateKey: String,
        yesterdayMinutesByApp: Map<String, Int>,
        yesterdayOpensByApp: Map<String, Int>
    ) {
        val plans = planDao.getAllPlansOnce()
        val today = LocalDate.now()
        val todayKey = today.format(dateFormatter)
        val updates = mutableListOf<AppRecoveryPlanEntity>()

        plans.forEach { plan ->
            if (!plan.isActive || plan.isPaused || plan.lastEvaluatedDateKey == yesterdayDateKey) return@forEach
            val usedMin = yesterdayMinutesByApp[plan.packageName] ?: 0
            val usedOpens = yesterdayOpensByApp[plan.packageName] ?: 0
            val underTarget = usedMin <= plan.currentDailyMinutesCap && usedOpens <= plan.currentDailyOpensCap

            val cleanDays = if (underTarget) plan.consecutiveCleanDays + 1 else 0
            val missedDays = if (!underTarget) plan.consecutiveMissedDays + 1 else 0
            val lastStep = runCatching { LocalDate.parse(plan.lastStepDateKey, dateFormatter) }.getOrNull() ?: today
            val daysSinceStep = ChronoUnit.DAYS.between(lastStep, today).toInt().coerceAtLeast(0)
            val pace = runCatching { RecoveryPace.valueOf(plan.paceName) }.getOrDefault(RecoveryPace.BALANCED)

            val stepped = AddictionRecoveryEngine.computeNextStepTargets(
                currentDailyMinutesCap = plan.currentDailyMinutesCap,
                currentDailyOpensCap = plan.currentDailyOpensCap,
                currentSessionLimitMinutes = plan.currentSessionLimitMinutes,
                currentStageLevel = plan.stageLevel,
                pace = pace,
                consecutiveCleanDays = cleanDays,
                consecutiveMissedDays = missedDays,
                daysSinceLastStep = daysSinceStep,
                targetMinutes = plan.targetDailyMinutes,
                targetOpens = plan.targetDailyOpens
            )
            val didChangeCap = stepped.dailyMinutesCap != plan.currentDailyMinutesCap ||
                stepped.dailyOpensCap != plan.currentDailyOpensCap

            updates.add(
                plan.copy(
                    currentDailyMinutesCap = stepped.dailyMinutesCap,
                    currentDailyOpensCap = stepped.dailyOpensCap,
                    currentSessionLimitMinutes = stepped.sessionLimitMinutes,
                    stageLevel = stepped.stageLevel,
                    consecutiveCleanDays = if (didChangeCap && !stepped.plateaued) 0 else cleanDays,
                    consecutiveMissedDays = if (stepped.plateaued) 0 else missedDays,
                    lastEvaluatedDateKey = yesterdayDateKey,
                    lastStepDateKey = if (didChangeCap) todayKey else plan.lastStepDateKey,
                    statusNote = stepped.statusNote
                )
            )
        }
        if (updates.isNotEmpty()) {
            planDao.upsertAll(updates)
        }
    }

    suspend fun updateAllPace(pace: RecoveryPace) {
        val plans = planDao.getAllPlansOnce()
        if (plans.isNotEmpty()) {
            planDao.upsertAll(plans.map { it.copy(paceName = pace.name) })
        }
    }

    suspend fun setPausedForAll(paused: Boolean) {
        val plans = planDao.getAllPlansOnce()
        if (plans.isNotEmpty()) {
            planDao.upsertAll(plans.map { it.copy(isPaused = paused) })
        }
    }

    suspend fun setActiveForAll(active: Boolean) {
        val plans = planDao.getAllPlansOnce()
        if (plans.isNotEmpty()) {
            planDao.upsertAll(plans.map { it.copy(isActive = active, isPaused = !active) })
        }
    }

    suspend fun recalculatePlansFromHistory(
        distractionApps: List<AppLimitEntity>,
        weeklyAppMinutes: Map<String, List<Int>>,
        todayAppOpens: Map<String, Int>,
        pace: RecoveryPace = RecoveryPace.BALANCED,
        isActive: Boolean = true
    ) {
        if (distractionApps.isEmpty()) return
        val existing = planDao.getAllPlansOnce().associateBy { it.packageName }
        val todayKey = LocalDate.now().format(dateFormatter)
        val toSave = distractionApps.map { app ->
            val dailyMins = weeklyAppMinutes[app.packageName]
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(app.dailyCapMinutes.coerceAtLeast(30))
            val approxOpens = listOf((todayAppOpens[app.packageName] ?: 12).coerceAtLeast(6))
            val baseline = AddictionRecoveryEngine.computeBaseline(
                dailyMinutesLast7Days = dailyMins,
                dailyOpensLast7Days = approxOpens
            )
            val initial = AddictionRecoveryEngine.initialTaperingTargets(baseline)
            val prev = existing[app.packageName]
            AppRecoveryPlanEntity(
                packageName = app.packageName,
                appName = app.appName,
                baselineDailyMinutes = baseline.baselineDailyMinutes,
                baselineDailyOpens = baseline.baselineDailyOpens,
                baselineAvgSessionMinutes = baseline.baselineAvgSessionMinutes,
                currentDailyMinutesCap = initial.dailyMinutesCap,
                currentDailyOpensCap = initial.dailyOpensCap,
                currentSessionLimitMinutes = initial.sessionLimitMinutes,
                targetDailyMinutes = prev?.targetDailyMinutes ?: AddictionRecoveryEngine.DEFAULT_HEALTHY_MINUTES_TARGET,
                targetDailyOpens = prev?.targetDailyOpens ?: AddictionRecoveryEngine.DEFAULT_HEALTHY_OPENS_TARGET,
                stageLevel = prev?.stageLevel ?: initial.stageLevel,
                paceName = pace.name,
                severityLabel = baseline.severity.label,
                consecutiveCleanDays = prev?.consecutiveCleanDays ?: 0,
                consecutiveMissedDays = 0,
                lastEvaluatedDateKey = todayKey,
                lastStepDateKey = todayKey,
                peakHoursLabel = prev?.peakHoursLabel.orEmpty(),
                statusNote = "Baseline recalculated from real 7-day history.",
                isActive = isActive,
                isPaused = !isActive
            )
        }
        planDao.upsertAll(toSave)
    }

    suspend fun setManualStageForAll(stageLevel: Int) {
        val safeStage = stageLevel.coerceIn(1, 5)
        val plans = planDao.getAllPlansOnce()
        if (plans.isNotEmpty()) {
            planDao.upsertAll(plans.map { it.copy(stageLevel = safeStage) })
        }
    }
}
