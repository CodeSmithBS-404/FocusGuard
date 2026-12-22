package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.StudyTaskDao
import com.focusguard.app.data.local.entity.StudyTaskEntity
import kotlinx.coroutines.flow.Flow

class StudyTaskRepository(private val dao: StudyTaskDao) {
    fun observeAllTasks(): Flow<List<StudyTaskEntity>> = dao.observeAllTasks()
    fun observeUpcomingTasks(limit: Int = 3): Flow<List<StudyTaskEntity>> = dao.observeUpcomingTasks(limit)
    suspend fun getNextUpcomingTask(): StudyTaskEntity? = dao.getNextUpcomingTask()
    suspend fun getTaskById(id: Long): StudyTaskEntity? = dao.getTaskById(id)
    suspend fun addTask(task: StudyTaskEntity): Long = dao.insertTask(task)
    suspend fun updateTask(task: StudyTaskEntity) = dao.updateTask(task)
    suspend fun setTaskCompleted(id: Long, completed: Boolean) = dao.setTaskCompleted(id, completed)
    suspend fun incrementCompletedPomodoros(id: Long) = dao.incrementCompletedPomodoros(id)
    suspend fun deleteTask(task: StudyTaskEntity) = dao.deleteTask(task)
}
