package com.focusguard.app.ui.study

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import com.focusguard.app.data.repository.StudyTaskRepository
import com.focusguard.app.domain.alarm.StudyAlarmScheduler
import com.focusguard.app.domain.timer.PomodoroState
import com.focusguard.app.domain.timer.PomodoroTimerManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudyViewModel(
    private val taskRepository: StudyTaskRepository,
    private val timerManager: PomodoroTimerManager
) : ViewModel() {

    val tasks: StateFlow<List<StudyTaskEntity>> = taskRepository.observeAllTasks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val pomodoroState: StateFlow<PomodoroState> = timerManager.state

    fun selectPreset(focusMinutes: Int, breakMinutes: Int) {
        timerManager.selectPreset(focusMinutes, breakMinutes)
    }

    fun startOrResumeTimer() = timerManager.startOrResume()
    fun pauseTimer() = timerManager.pause()
    fun resetTimer() = timerManager.reset()
    fun skipPhase() = timerManager.skipPhase()

    fun saveTask(
        context: Context,
        title: String,
        subject: String,
        dueAtMillis: Long,
        priority: TaskPriority,
        recurrence: TaskRecurrence
    ) {
        val cleanTitle = title.trim().ifEmpty { "Study Session" }
        viewModelScope.launch {
            val task = StudyTaskEntity(
                title = cleanTitle,
                subject = subject.trim(),
                dueAtMillis = dueAtMillis,
                priority = priority,
                recurrence = recurrence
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
            timerManager: PomodoroTimerManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StudyViewModel(taskRepository, timerManager) as T
            }
        }
    }
}
