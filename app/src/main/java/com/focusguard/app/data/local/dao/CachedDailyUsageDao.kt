package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.CachedDailyUsageEntity

@Dao
interface CachedDailyUsageDao {

    @Query("SELECT * FROM cached_daily_usage WHERE dateKey >= :startDateKey ORDER BY dateKey ASC")
    suspend fun getSince(startDateKey: String): List<CachedDailyUsageEntity>

    @Query("SELECT * FROM cached_daily_usage WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): CachedDailyUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<CachedDailyUsageEntity>)

    @Query("DELETE FROM cached_daily_usage WHERE dateKey < :cutoffDateKey")
    suspend fun pruneOlderThan(cutoffDateKey: String)
}
