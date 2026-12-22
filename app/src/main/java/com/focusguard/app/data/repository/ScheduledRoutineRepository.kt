package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.ScheduledRoutineDao
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
import kotlinx.coroutines.flow.Flow

class ScheduledRoutineRepository(private val dao: ScheduledRoutineDao) {
    fun observeAllRoutines(): Flow<List<ScheduledRoutineEntity>> = dao.observeAllRoutines()
    suspend fun getEnabledRoutines(): List<ScheduledRoutineEntity> = dao.getEnabledRoutines()
    suspend fun getAllRoutinesOnce(): List<ScheduledRoutineEntity> = dao.getAllRoutinesOnce()
    suspend fun saveRoutine(routine: ScheduledRoutineEntity): Long = dao.insertRoutine(routine)
    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)
    suspend fun deleteRoutine(routine: ScheduledRoutineEntity) = dao.deleteRoutine(routine)
}
