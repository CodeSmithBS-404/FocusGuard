package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.AppRecoveryPlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppRecoveryPlanDao {
    @Query("SELECT * FROM app_recovery_plans ORDER BY baselineDailyMinutes DESC")
    fun observeAllPlans(): Flow<List<AppRecoveryPlanEntity>>

    @Query("SELECT * FROM app_recovery_plans")
    suspend fun getAllPlansOnce(): List<AppRecoveryPlanEntity>

    @Query("SELECT * FROM app_recovery_plans WHERE packageName = :packageName LIMIT 1")
    suspend fun getPlan(packageName: String): AppRecoveryPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(plan: AppRecoveryPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(plans: List<AppRecoveryPlanEntity>)

    @Query("DELETE FROM app_recovery_plans WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}
