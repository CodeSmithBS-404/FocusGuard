package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PomodoroPresetDao {

    @Query("SELECT * FROM pomodoro_presets ORDER BY isBuiltIn DESC, createdAtMillis ASC")
    fun observeAllPresets(): Flow<List<PomodoroPresetEntity>>

    @Query("SELECT COUNT(*) FROM pomodoro_presets")
    suspend fun getPresetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: PomodoroPresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(presets: List<PomodoroPresetEntity>)

    @Delete
    suspend fun deletePreset(preset: PomodoroPresetEntity)
}
