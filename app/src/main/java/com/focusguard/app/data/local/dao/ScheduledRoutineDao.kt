package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledRoutineDao {

    @Query("SELECT * FROM scheduled_routines ORDER BY startHour ASC, startMinute ASC")
    fun observeAllRoutines(): Flow<List<ScheduledRoutineEntity>>

    @Query("SELECT * FROM scheduled_routines WHERE isEnabled = 1")
    suspend fun getEnabledRoutines(): List<ScheduledRoutineEntity>

    @Query("SELECT * FROM scheduled_routines")
    suspend fun getAllRoutinesOnce(): List<ScheduledRoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: ScheduledRoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: ScheduledRoutineEntity)

    @Query("UPDATE scheduled_routines SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Delete
    suspend fun deleteRoutine(routine: ScheduledRoutineEntity)
}
