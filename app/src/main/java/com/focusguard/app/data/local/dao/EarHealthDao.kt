package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EarHealthDao {

    @Query("SELECT * FROM ear_health_summaries WHERE dateKey = :dateKey LIMIT 1")
    fun observeForDate(dateKey: String): Flow<EarHealthSummaryEntity?>

    @Query("SELECT * FROM ear_health_summaries WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getForDate(dateKey: String): EarHealthSummaryEntity?

    @Query("SELECT * FROM ear_health_summaries WHERE dateKey >= :startDateKey ORDER BY dateKey ASC")
    fun observeSince(startDateKey: String): Flow<List<EarHealthSummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: EarHealthSummaryEntity)

    @Query("DELETE FROM ear_health_summaries WHERE dateKey < :cutoffDateKey")
    suspend fun pruneOlderThan(cutoffDateKey: String)
}
