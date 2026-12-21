package com.focusguard.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.data.local.dao.DailyTypeTotal
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.UsageLogType
import com.focusguard.app.domain.timer.PomodoroState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class WeeklyBarDay(
    val dateKey: String,
    val label: String,
    val distractionMinutes: Int,
    val studyMinutes: Int
)

data class HomeDashboardState(
    val healthScore: Int = 92,
    val healthLabel: String = "Thriving",
    val recreationalMinutesToday: Int = 0,
    val dailyBudgetMinutes: Int = 75,
    val studyMinutesToday: Int = 0,
    val screenOnMinutesToday: Int = 0,
    val upcomingTasks: List<StudyTaskEntity> = emptyList(),
    val pinnedNote: StudyNoteEntity? = null,
    val weeklyBars: List<WeeklyBarDay> = emptyList(),
    val peakDistractionHourLabel: String = "No peak recorded yet",
    val pomodoroState: PomodoroState = PomodoroState()
) {
    val budgetFraction: Float
        get() = if (dailyBudgetMinutes > 0) {
            (recreationalMinutesToday.toFloat() / dailyBudgetMinutes.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

private data class TodayUsageSnapshot(
    val distractionSec: Long,
    val studySec: Long,
    val screenSec: Long,
    val budgetMin: Int
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val todayUsageFlow = combine(
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.DISTRACTION),
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.STUDY),
        container.usageLogRepository.observeTotalSecondsToday(UsageLogType.SCREEN_ON),
        container.preferencesRepository.settings
    ) { distraction, study, screen, settings ->
        TodayUsageSnapshot(
            distractionSec = distraction,
            studySec = study,
            screenSec = screen,
            budgetMin = settings.dailyRecreationalBudgetMinutes
        )
    }

    private val contentFlow = combine(
        container.studyTaskRepository.observeUpcomingTasks(3),
        container.studyNoteRepository.observePinnedFocusNote(),
        container.usageLogRepository.observeWeeklyTotals(),
        container.usageLogRepository.observePeakDistractionHour()
    ) { tasks, note, weekly, peak ->
        Quad(tasks, note, weekly, peak)
    }

    val uiState: StateFlow<HomeDashboardState> = combine(
        todayUsageFlow,
        contentFlow,
        container.pomodoroTimerManager.state
    ) { today, content, pomodoro ->
        val recMin = (today.distractionSec / 60L).toInt()
        val studyMin = (today.studySec / 60L).toInt()
        val screenMin = maxOf((today.screenSec / 60L).toInt(), recMin + studyMin)

        val score = computeHealthScore(recMin, today.budgetMin, studyMin)
        val label = when {
            score >= 80 -> "Thriving"
            score >= 55 -> "Balanced"
            else -> "Needs Pause"
        }

        val bars = buildWeeklyBars(content.third)
        val peak = content.fourth
        val peakLabel = if (peak != null && peak.totalSeconds >= 60L) {
            val mins = (peak.totalSeconds / 60L).toInt()
            "${formatHourRange(peak.hourOfDay)} · ${mins}m"
        } else {
            "No peak recorded yet"
        }

        HomeDashboardState(
            healthScore = score,
            healthLabel = label,
            recreationalMinutesToday = recMin,
            dailyBudgetMinutes = today.budgetMin,
            studyMinutesToday = studyMin,
            screenOnMinutesToday = screenMin,
            upcomingTasks = content.first,
            pinnedNote = content.second,
            weeklyBars = bars,
            peakDistractionHourLabel = peakLabel,
            pomodoroState = pomodoro
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeDashboardState()
    )

    fun togglePomodoro() {
        val current = container.pomodoroTimerManager.state.value
        if (current.isRunning) {
            container.pomodoroTimerManager.pause()
        } else {
            container.pomodoroTimerManager.startOrResume()
        }
    }

    private fun computeHealthScore(recMin: Int, budgetMin: Int, studyMin: Int): Int {
        val safeBudget = budgetMin.coerceAtLeast(15)
        val ratio = recMin.toFloat() / safeBudget.toFloat()
        val budgetPenalty = when {
            ratio <= 0.5f -> (ratio * 10f).toInt()
            ratio <= 1.0f -> (5f + (ratio - 0.5f) * 35f).toInt()
            else -> (22f + (recMin - safeBudget) * 0.8f).toInt()
        }
        val studyBonus = (studyMin / 10).coerceAtMost(15)
        return (85 - budgetPenalty + studyBonus).coerceIn(0, 100)
    }

    private fun buildWeeklyBars(totals: List<DailyTypeTotal>): List<WeeklyBarDay> {
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val byDateAndType = totals.associateBy { it.dateKey to it.logType }
        val today = LocalDate.now()
        return (6 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val key = date.format(fmt)
            val distSec = byDateAndType[key to UsageLogType.DISTRACTION]?.totalSeconds ?: 0L
            val studySec = byDateAndType[key to UsageLogType.STUDY]?.totalSeconds ?: 0L
            WeeklyBarDay(
                dateKey = key,
                label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                distractionMinutes = (distSec / 60L).toInt(),
                studyMinutes = (studySec / 60L).toInt()
            )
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

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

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
