package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focusguard.app.data.local.entity.AppLimitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppLimitDao {

    @Query("SELECT * FROM app_limits ORDER BY isDistractionApp DESC, isPreHighlighted DESC, appName ASC")
    fun observeAllAppLimits(): Flow<List<AppLimitEntity>>

    @Query("SELECT * FROM app_limits WHERE isDistractionApp = 1 ORDER BY appName ASC")
    fun observeDistractionApps(): Flow<List<AppLimitEntity>>

    @Query("SELECT * FROM app_limits WHERE isDistractionApp = 1")
    suspend fun getDistractionApps(): List<AppLimitEntity>

    @Query("SELECT * FROM app_limits WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppLimit(packageName: String): AppLimitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppLimit(appLimit: AppLimitEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(apps: List<AppLimitEntity>)

    @Update
    suspend fun updateAppLimit(appLimit: AppLimitEntity)

    @Query("UPDATE app_limits SET isDistractionApp = :enabled WHERE packageName = :packageName")
    suspend fun setDistractionEnabled(packageName: String, enabled: Boolean)
}
