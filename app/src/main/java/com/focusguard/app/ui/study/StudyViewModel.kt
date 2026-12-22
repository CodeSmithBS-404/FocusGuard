package com.focusguard.app.ui.study

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.core.prefs.SoundscapeMode
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import com.focusguard.app.data.repository.PomodoroPresetRepository
import com.focusguard.app.data.repository.StudyTaskRepository
import com.focusguard.app.domain.alarm.StudyAlarmScheduler
import com.focusguard.app.domain.rewards.StudyUnlockEngine
import com.focusguard.app.domain.soundscape.OfflineSoundscapeEngine
import com.focusguard.app.domain.timer.PomodoroState
import com.focusguard.app.domain.timer.PomodoroTimerManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudyViewModel(
    private val taskRepository: StudyTaskRepository,
    private val presetRepository: PomodoroPresetRepository,
    private val timerManager: PomodoroTimerManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val soundscapeEngine: OfflineSoundscapeEngine
) : ViewModel() {

    val tasks: StateFlow<List<StudyTaskEntity>> = taskRepository.observeAllTasks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val presets: StateFlow<List<PomodoroPresetEntity>> = presetRepository.observeAllPresets()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val pomodoroState: StateFlow<PomodoroState> = timerManager.state

    val settings: StateFlow<GuardSettings> = preferencesRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GuardSettings()
    )

    init {
        viewModelScope.launch {
            presetRepository.ensureBuiltInPresets()
        }
    }

    fun applyConfig(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int, rounds: Int) {
        timerManager.applyConfig(focusMinutes, shortBreakMinutes, longBreakMinutes, rounds)
    }

    fun applyPreset(preset: PomodoroPresetEntity) {
        timerManager.applyConfig(
            focusMinutes = preset.focusMinutes,
            shortBreakMinutes = preset.shortBreakMinutes,
            longBreakMinutes = preset.longBreakMinutes,
            roundsBeforeLongBreak = preset.roundsBeforeLongBreak
        )
    }

    fun saveCustomPreset(
        name: String,
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        rounds: Int
    ) {
        viewModelScope.launch {
            presetRepository.saveCustomPreset(name, focusMinutes, shortBreakMinutes, longBreakMinutes, rounds)
        }
    }

    fun deletePreset(preset: PomodoroPresetEntity) {
        viewModelScope.launch {
            presetRepository.deletePreset(preset)
        }
    }

    fun linkTask(task: StudyTaskEntity?) {
        timerManager.linkTask(
            taskId = task?.id,
            title = task?.title,
            completedPomos = task?.completedPomodoros ?: 0,
            targetPomos = task?.targetPomodoros ?: 1
        )
    }

    fun startOrResumeTimer() = timerManager.startOrResume()
    fun pauseTimer() = timerManager.pause()
    fun resetTimer() = timerManager.reset()
    fun skipPhase() = timerManager.skipPhase()
    fun extendFiveMinutes() = timerManager.extendFiveMinutes()

    fun setAutoStartBreaks(enabled: Boolean) = timerManager.setAutoStartBreaks(enabled)
    fun setAutoStartNextFocus(enabled: Boolean) = timerManager.setAutoStartNextFocus(enabled)
    fun setKeepBreaksLocked(enabled: Boolean) = timerManager.setKeepBreaksLocked(enabled)
    fun setAutoDndEnabled(enabled: Boolean) = timerManager.setAutoDndEnabled(enabled)
    fun setDeskAutoEnter(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setPomodoroDeskAutoEnter(enabled) }
    }
    fun setDeskAutoDim(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setPomodoroDeskAutoDim(enabled) }
    }

    fun submitReflection(rating: String) = timerManager.submitReflection(rating)
    fun dismissReflection() = timerManager.dismissReflection()

    fun setSoundscape(mode: SoundscapeMode) {
        soundscapeEngine.setMode(mode)
        viewModelScope.launch {
            preferencesRepository.setSoundscapeMode(mode)
        }
    }

    fun saveTask(
        context: Context,
        title: String,
        subject: String,
        dueAtMillis: Long,
        priority: TaskPriority,
        recurrence: TaskRecurrence,
        targetPomodoros: Int = 1
    ) {
        val cleanTitle = title.trim().ifEmpty { "Study Session" }
        viewModelScope.launch {
            val task = StudyTaskEntity(
                title = cleanTitle,
                subject = subject.trim(),
                dueAtMillis = dueAtMillis,
                priority = priority,
                recurrence = recurrence,
                targetPomodoros = targetPomodoros.coerceIn(1, 20)
            )
            val id = taskRepository.addTask(task)
            StudyAlarmScheduler.scheduleTask(context, task.copy(id = id))
        }
    }

    fun toggleTaskCompleted(context: Context, task: StudyTaskEntity) {
        val newCompleted = !task.isCompleted
        viewModelScope.launch {
            taskRepository.setTaskCompleted(task.id, newCompleted)
            if (newCompleted) {
                StudyAlarmScheduler.cancelTask(context, task.id)
                val prefs = preferencesRepository.settings.first()
                if (prefs.studyToUnlockEnabled) {
                    preferencesRepository.adjustEarnedBreakSeconds(
                        StudyUnlockEngine.earnedSecondsForTaskCompletion(2)
                    )
                }
            } else {
                StudyAlarmScheduler.scheduleTask(context, task.copy(isCompleted = false))
            }
        }
    }

    fun deleteTask(context: Context, task: StudyTaskEntity) {
        viewModelScope.launch {
            StudyAlarmScheduler.cancelTask(context, task.id)
            taskRepository.deleteTask(task)
        }
    }

    companion object {
        fun factory(
            taskRepository: StudyTaskRepository,
            presetRepository: PomodoroPresetRepository,
            timerManager: PomodoroTimerManager,
            preferencesRepository: UserPreferencesRepository,
            soundscapeEngine: OfflineSoundscapeEngine
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StudyViewModel(
                    taskRepository,
                    presetRepository,
                    timerManager,
                    preferencesRepository,
                    soundscapeEngine
                ) as T
            }
        }
    }
}
