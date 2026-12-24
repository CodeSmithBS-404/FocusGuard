package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.AppGroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppGroupDao {
    @Query("SELECT * FROM app_groups ORDER BY createdAtMillis ASC")
    fun observeAll(): Flow<List<AppGroupEntity>>

    @Query("SELECT * FROM app_groups WHERE isEnabled = 1 ORDER BY createdAtMillis ASC")
    suspend fun getEnabledOnce(): List<AppGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: AppGroupEntity): Long

    @Query("UPDATE app_groups SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Delete
    suspend fun delete(group: AppGroupEntity)
}
