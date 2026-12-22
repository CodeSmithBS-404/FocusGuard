package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.focusguard.app.data.local.entity.CravingTriggerEntity
import kotlinx.coroutines.flow.Flow

data class TriggerCount(
    val triggerLabel: String,
    val totalCount: Int
)

@Dao
interface CravingTriggerDao {
    @Insert
    suspend fun insert(trigger: CravingTriggerEntity)

    @Query(
        """
        SELECT triggerLabel, COUNT(*) as totalCount
        FROM craving_triggers
        WHERE dateKey >= :sinceDateKey
        GROUP BY triggerLabel
        ORDER BY totalCount DESC
        """
    )
    fun observeTopTriggersSince(sinceDateKey: String): Flow<List<TriggerCount>>

    @Query("SELECT COUNT(*) FROM craving_triggers WHERE dateKey >= :sinceDateKey")
    fun observeTotalTriggersSince(sinceDateKey: String): Flow<Int>

    @Query("DELETE FROM craving_triggers WHERE dateKey < :cutoffDateKey")
    suspend fun pruneOlderThan(cutoffDateKey: String)
}
