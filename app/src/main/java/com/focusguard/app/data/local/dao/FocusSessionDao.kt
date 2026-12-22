package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

data class DailyStudySeconds(
    val dateKey: String,
    val totalSeconds: Long
)

@Dao
interface FocusSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: FocusSessionEntity): Long

    @Query("UPDATE focus_sessions SET qualityRating = :rating WHERE id = :id")
    suspend fun updateQualityRating(id: Long, rating: String)

    @Query("SELECT COALESCE(SUM(urgesDefeated), 0) FROM focus_sessions")
    fun observeTotalUrgesDefeated(): Flow<Int>

    @Query("SELECT COALESCE(SUM(urgesDefeated), 0) FROM focus_sessions WHERE dateKey = :dateKey")
    fun observeTodayUrgesDefeated(dateKey: String): Flow<Int>

    @Query(
        """
        SELECT dateKey, COALESCE(SUM(durationSeconds), 0) AS totalSeconds
        FROM focus_sessions
        WHERE dateKey >= :startDateKey
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    fun observeDailyStudySince(startDateKey: String): Flow<List<DailyStudySeconds>>

    @Query("SELECT * FROM focus_sessions ORDER BY completedAtMillis DESC LIMIT 10")
    fun observeRecentSessions(): Flow<List<FocusSessionEntity>>
}
