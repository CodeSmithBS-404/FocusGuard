package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focusguard.app.data.local.entity.UsageLogEntity
import com.focusguard.app.data.local.entity.UsageLogType
import kotlinx.coroutines.flow.Flow

data class DailyTypeTotal(
    val dateKey: String,
    val logType: UsageLogType,
    val totalSeconds: Long
)

data class HourlyTotal(
    val hourOfDay: Int,
    val totalSeconds: Long
)

@Dao
interface UsageLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: UsageLogEntity): Long

    @Query("SELECT * FROM usage_logs WHERE dateKey = :dateKey ORDER BY timestampMillis DESC")
    fun observeLogsForDate(dateKey: String): Flow<List<UsageLogEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(durationSeconds), 0)
        FROM usage_logs
        WHERE dateKey = :dateKey AND logType = :type
        """
    )
    fun observeTotalSecondsForDate(dateKey: String, type: UsageLogType): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(durationSeconds), 0)
        FROM usage_logs
        WHERE dateKey = :dateKey AND packageName = :packageName AND logType = 'DISTRACTION'
        """
    )
    suspend fun getTodayAppDistractionSeconds(dateKey: String, packageName: String): Long

    @Query(
        """
        SELECT dateKey, logType, COALESCE(SUM(durationSeconds), 0) AS totalSeconds
        FROM usage_logs
        WHERE dateKey >= :startDateKey
        GROUP BY dateKey, logType
        ORDER BY dateKey ASC
        """
    )
    fun observeDailyTotalsSince(startDateKey: String): Flow<List<DailyTypeTotal>>

    @Query(
        """
        SELECT hourOfDay, COALESCE(SUM(durationSeconds), 0) AS totalSeconds
        FROM usage_logs
        WHERE dateKey >= :startDateKey AND logType = 'DISTRACTION'
        GROUP BY hourOfDay
        ORDER BY totalSeconds DESC
        LIMIT 1
        """
    )
    fun observePeakDistractionHourSince(startDateKey: String): Flow<HourlyTotal?>

    @Query("DELETE FROM usage_logs WHERE dateKey < :cutoffDateKey")
    suspend fun pruneOlderThan(cutoffDateKey: String)
}
