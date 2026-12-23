package com.focusguard.app.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.prefs.SmartModePreset
import com.focusguard.app.data.local.dao.DailyStudySeconds
import com.focusguard.app.data.local.dao.DailyTypeTotal
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.data.repository.SyncedUsageSnapshot
import com.focusguard.app.domain.ear.EarSafetyEngine
import com.focusguard.app.domain.ear.HealthScoreCalculator
import com.focusguard.app.domain.modes.SmartModeHelper
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import com.focusguard.app.domain.monitor.LiveMonitorSnapshot
import com.focusguard.app.domain.timer.PomodoroState
import com.focusguard.app.service.UsageMonitorService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@androidx.compose.runtime.Immutable
data class WeeklyBarDay(
    val dateKey: String,
    val label: String,
    val distractionMinutes: Int,
    val studyMinutes: Int
)

@androidx.compose.runtime.Immutable
data class HeatmapDay(
    val dateKey: String,
    val studyMinutes: Int
)

@androidx.compose.runtime.Immutable
data class TopAppDisplay(
    val appName: String,
    val minutes: Int
)

@androidx.compose.runtime.Immutable
data class HomeDashboardState(
    val screenHealthScore: Int = 92,
    val earHealthScore: Int = 100,
    val combinedHealthScore: Int = 95,
    val healthLabel: String = "Thriving",
    val recreationalMinutesToday: Int = 0,
    val dailyBudgetMinutes: Int = 90,
    val studyMinutesToday: Int = 0,
    val screenOnMinutesToday: Int = 0,
    val earSafeMinutesWeek: Int = 0,
    val earCautionMinutesWeek: Int = 0,
    val earDangerMinutesWeek: Int = 0,
    val estimatedHoursReclaimed: Float = 0f,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val dailyStudyGoalMinutes: Int = 60,
    val streakFreezeAvailable: Boolean = true,
    val todayTotalScreenSeconds: Long = 0L,
    val todayDeltaVsYesterdaySeconds: Long = 0L,
    val todayUnlockCount: Int = 0,
    val todayAppOpens: Int = 0,
    val totalUrgesDefeated: Int = 0,
    val isServiceRunning: Boolean = false,
    val globalGuardPausedUntilMillis: Long = 0L,
    val studyToUnlockEnabled: Boolean = false,
    val earnedBreakSeconds: Long = 0L,
    val activeSmartMode: SmartModePreset = SmartModePreset.NONE,
    val liveMonitor: LiveMonitorSnapshot = LiveMonitorSnapshot(),
    val syncedEventCount: Int = 0,
    val upcomingTasks: List<StudyTaskEntity> = emptyList(),
    val pinnedNote: StudyNoteEntity? = null,
    val weeklyBars: List<WeeklyBarDay> = emptyList(),
    val heatmap30Days: List<HeatmapDay> = emptyList(),
    val topDistractionApps: List<TopAppDisplay> = emptyList(),
    val peakDistractionHourLabel: String = "No peak recorded yet",
    val pomodoroState: PomodoroState = PomodoroState(),
    val detoxEnabled: Boolean = true,
    val detoxStageLevel: Int = 1,
    val detoxMinutesReductionPct: Int = 0,
    val detoxOpensReductionPct: Int = 0,
    val detoxCleanStreakDays: Int = 0,
    val detoxPlanCount: Int = 0
) {
    val budgetFraction: Float
        get() = if (dailyBudgetMinutes > 0) {
            (recreationalMinutesToday.toFloat() / dailyBudgetMinutes.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

private data class TodaySlice(
    val studySecRoom: Long,
    val distractionSecRoom: Long,
    val screenSecRoom: Long,
    val settings: com.focusguard.app.core.prefs.GuardSettings
)

private data class EarSlice(
    val today: EarHealthSummaryEntity?,
    val week: List<EarHealthSummaryEntity>,
    val urgesTotal: Int,
    val heatmapSessions: List<DailyStudySeconds>
)

private data class ContentSlice(
    val tasks: List<StudyTaskEntity>,
    val note: StudyNoteEntity?,
    val roomMonthly: List<DailyTypeTotal>,
    val synced: SyncedUsageSnapshot
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val todayFlow = combine(
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.STUDY),
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.DISTRACTION),
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.SCREEN_ON),
        container.preferencesRepository.settings
    ) { study, dist, screen, settings ->
        TodaySlice(study, dist, screen, settings)
    }

    private val earFlow = combine(
        container.earHealthRepository.observeToday(),
        container.earHealthRepository.observeLast7Days(),
        container.focusSessionRepository.observeTotalUrgesDefeated(),
        container.focusSessionRepository.observeLast30DaysStudy()
    ) { today, week, urges, heatmap -> EarSlice(today, week, urges, heatmap) }

    private val contentFlow = combine(
        container.studyTaskRepository.observeUpcomingTasks(3),
        container.studyNoteRepository.observePinnedFocusNote(),
        container.usageLogRepository.observeLast30DaysTotals(),
        container.usageHistoryRepository.snapshot
    ) { tasks, note, roomMonthly, synced ->
        ContentSlice(tasks, note, roomMonthly, synced)
    }

    private val liveFlow = combine(
        container.pomodoroTimerManager.state,
        LiveMonitorBridge.state,
        UsageMonitorService.isRunning
    ) { pomo, live, running -> Triple(pomo, live, running) }

    val uiState: StateFlow<HomeDashboardState> = combine(
        todayFlow,
        earFlow,
        contentFlow,
        liveFlow,
        container.recoveryRepository.observeAllPlans()
    ) { today, ear, content, (pomodoro, live, serviceRunning), recoveryPlans ->
        val settings = today.settings
        val history = content.synced.history

        val recSec = maxOf(history.todayDistractionSeconds, today.distractionSecRoom)
        val screenSec = maxOf(history.todayTotalScreenSeconds, today.screenSecRoom, recSec + today.studySecRoom)
        val recMin = (recSec / 60L).toInt()
        val studyMin = (today.studySecRoom / 60L).toInt()
        val screenMin = (screenSec / 60L).toInt()

        val screenScore = HealthScoreCalculator.computeScreenHealthScore(
            trackedDistractionMinutes = recMin,
            dailyBudgetMinutes = settings.dailyRecreationalBudgetMinutes,
            studyMinutesToday = studyMin
        )
        val earToday = ear.today
        val earScore = if (earToday != null && earToday.totalListeningSeconds > 0L) {
            HealthScoreCalculator.computeEarHealthScore(
                safeSeconds = earToday.safeSeconds,
                cautionSeconds = earToday.cautionSeconds,
                dangerSeconds = earToday.dangerSeconds,
                dailyBudgetMinutes = settings.dailyEarBudgetMinutes
            )
        } else {
            100
        }
        val combined = ((screenScore * 0.65f) + (earScore * 0.35f)).toInt().coerceIn(HealthScoreCalculator.MIN_SCORE_FLOOR, 100)
        val label = when {
            combined >= 78 -> "On Track"
            combined >= 50 -> "Balanced"
            else -> "Take a Break"
        }

        val bars = buildWeeklyBars(content.roomMonthly, content.synced)
        val heatmap = build30DayHeatmap(content.roomMonthly, ear.heatmapSessions)
        val weeklyBudgetTotal = settings.dailyRecreationalBudgetMinutes * 7
        val weeklyDistTotal = bars.sumOf { it.distractionMinutes }
        val reclaimedHours = ((weeklyBudgetTotal - weeklyDistTotal).coerceAtLeast(0)) / 60f

        val peakHourLabel = if (history.peakDistractionHour != null && history.peakDistractionHourSeconds >= 60L) {
            "${formatHourRange(history.peakDistractionHour)} · ${(history.peakDistractionHourSeconds / 60L).toInt()}m"
        } else {
            "No peak recorded yet"
        }

        val topApps = history.weeklyTopDistractionApps.map { entry ->
            TopAppDisplay(
                appName = content.synced.appLabels[entry.packageName]
                    ?: entry.packageName.substringAfterLast('.'),
                minutes = (entry.durationSeconds / 60L).toInt()
            )
        }

        val safeWeekMin = (ear.week.sumOf { it.safeSeconds } / 60L).toInt()
        val cautionWeekMin = (ear.week.sumOf { it.cautionSeconds } / 60L).toInt()
        val dangerWeekMin = (ear.week.sumOf { it.dangerSeconds } / 60L).toInt()
        val urgesTotal = maxOf(settings.totalUrgesDefeated, ear.urgesTotal)

        val weekFields = java.time.temporal.WeekFields.ISO
        val nowDate = LocalDate.now()
        val currentWeekKey = "${nowDate.get(weekFields.weekBasedYear())}-W${nowDate.get(weekFields.weekOfWeekBasedYear())}"
        val act = content.synced.todayActivity

        val activePlans = recoveryPlans.filter { it.isActive }
        val detoxStage = activePlans.maxOfOrNull { it.stageLevel }?.coerceIn(1, 5) ?: 1
        val detoxTotalBaseMin = activePlans.sumOf { it.baselineDailyMinutes }
        val detoxTotalCapMin = activePlans.sumOf { it.currentDailyMinutesCap }
        val detoxTotalBaseOpens = activePlans.sumOf { it.baselineDailyOpens }
        val detoxTotalCapOpens = activePlans.sumOf { it.currentDailyOpensCap }
        val detoxMinDrop = com.focusguard.app.domain.recovery.AddictionRecoveryEngine.computeReductionPercent(
            detoxTotalBaseMin, detoxTotalCapMin
        ).coerceAtLeast(0)
        val detoxOpensDrop = com.focusguard.app.domain.recovery.AddictionRecoveryEngine.computeReductionPercent(
            detoxTotalBaseOpens, detoxTotalCapOpens
        ).coerceAtLeast(0)
        val detoxStreak = activePlans.maxOfOrNull { it.consecutiveCleanDays } ?: 0

        HomeDashboardState(
            screenHealthScore = screenScore,
            earHealthScore = earScore,
            combinedHealthScore = combined,
            healthLabel = label,
            recreationalMinutesToday = recMin,
            dailyBudgetMinutes = settings.dailyRecreationalBudgetMinutes,
            studyMinutesToday = studyMin,
            screenOnMinutesToday = screenMin,
            earSafeMinutesWeek = safeWeekMin,
            earCautionMinutesWeek = cautionWeekMin,
            earDangerMinutesWeek = dangerWeekMin,
            estimatedHoursReclaimed = reclaimedHours,
            currentStreakDays = settings.currentStudyStreakDays,
            longestStreakDays = settings.longestStudyStreakDays,
            dailyStudyGoalMinutes = settings.dailyStudyGoalMinutes,
            streakFreezeAvailable = settings.streakFreezeUsedWeekKey != currentWeekKey,
            todayTotalScreenSeconds = act.totalScreenSecondsToday,
            todayDeltaVsYesterdaySeconds = act.deltaVsYesterdaySeconds,
            todayUnlockCount = act.unlockCount,
            todayAppOpens = act.totalAppOpens,
            totalUrgesDefeated = urgesTotal,
            isServiceRunning = serviceRunning,
            globalGuardPausedUntilMillis = settings.globalGuardPausedUntilMillis,
            studyToUnlockEnabled = settings.studyToUnlockEnabled,
            earnedBreakSeconds = settings.earnedBreakSeconds,
            activeSmartMode = settings.activeSmartMode,
            liveMonitor = live,
            syncedEventCount = history.syncedEventCount,
            upcomingTasks = content.tasks,
            pinnedNote = content.note,
            weeklyBars = bars,
            heatmap30Days = heatmap,
            topDistractionApps = topApps,
            peakDistractionHourLabel = peakHourLabel,
            pomodoroState = pomodoro,
            detoxEnabled = settings.adaptiveDetoxEnabled && !settings.detoxTaperingPaused,
            detoxStageLevel = detoxStage,
            detoxMinutesReductionPct = detoxMinDrop,
            detoxOpensReductionPct = detoxOpensDrop,
            detoxCleanStreakDays = detoxStreak,
            detoxPlanCount = activePlans.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeDashboardState()
    )

    fun refreshHistory() {
        viewModelScope.launch {
            container.usageHistoryRepository.syncFromSystem()
        }
    }

    fun applySmartMode(context: Context, preset: SmartModePreset) {
        viewModelScope.launch {
            val next = if (uiState.value.activeSmartMode == preset) SmartModePreset.NONE else preset
            SmartModeHelper.applyPreset(context, container, next)
        }
    }

    fun togglePomodoro() {
        val current = container.pomodoroTimerManager.state.value
        if (current.isRunning) {
            container.pomodoroTimerManager.pause()
        } else {
            container.pomodoroTimerManager.startOrResume()
        }
    }

    fun startQuickFocus(focusMinutes: Int) {
        val shortBreak = if (focusMinutes >= 50) 10 else 5
        container.pomodoroTimerManager.selectPreset(focusMinutes, shortBreak)
        container.pomodoroTimerManager.startOrResume()
    }

    fun togglePauseGuard30m() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val paused = uiState.value.globalGuardPausedUntilMillis > now
            val next = if (paused) 0L else now + 30 * 60_000L
            container.preferencesRepository.setGlobalGuardPausedUntil(next)
        }
    }

    private fun buildWeeklyBars(
        roomTotals: List<DailyTypeTotal>,
        synced: SyncedUsageSnapshot
    ): List<WeeklyBarDay> {
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val byDateAndType = roomTotals.associateBy { it.dateKey to it.logType }
        val systemByDate = synced.history.weeklyDailyBuckets.associateBy { it.dateKey }
        val today = LocalDate.now()
        return (6 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val key = date.format(fmt)
            val distSec = maxOf(
                systemByDate[key]?.distractionSeconds ?: 0L,
                byDateAndType[key to UsageLogType.DISTRACTION]?.totalSeconds ?: 0L
            )
            val studySec = byDateAndType[key to UsageLogType.STUDY]?.totalSeconds ?: 0L
            WeeklyBarDay(
                dateKey = key,
                label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                distractionMinutes = (distSec / 60L).toInt(),
                studyMinutes = (studySec / 60L).toInt()
            )
        }
    }

    private fun build30DayHeatmap(
        roomTotals: List<DailyTypeTotal>,
        sessionTotals: List<DailyStudySeconds>
    ): List<HeatmapDay> {
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val logStudy = roomTotals.filter { it.logType == UsageLogType.STUDY }
            .associate { it.dateKey to it.totalSeconds }
        val sessStudy = sessionTotals.associate { it.dateKey to it.totalSeconds }
        val today = LocalDate.now()
        return (29 downTo 0).map { daysAgo ->
            val key = today.minusDays(daysAgo.toLong()).format(fmt)
            val sec = maxOf(logStudy[key] ?: 0L, sessStudy[key] ?: 0L)
            HeatmapDay(dateKey = key, studyMinutes = (sec / 60L).toInt())
        }
    }

    private fun formatHourRange(hour: Int): String {
        fun fmt(h: Int): String {
            val norm = ((h % 24) + 24) % 24
            val suffix = if (norm < 12) "AM" else "PM"
            val h12 = when {
                norm == 0 -> 12
                norm > 12 -> norm - 12
                else -> norm
            }
            return "$h12 $suffix"
        }
        return "${fmt(hour)} – ${fmt(hour + 1)}"
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(container) as T
                }
            }
    }
}
