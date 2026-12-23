package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focusguard.app.data.local.entity.AiChatMessageEntity
import com.focusguard.app.data.local.entity.GoalEntity
import com.focusguard.app.data.local.entity.GoalMilestoneEntity
import com.focusguard.app.data.local.entity.HabitEntity
import com.focusguard.app.data.local.entity.HabitLogEntity
import com.focusguard.app.data.local.entity.NeuralFeedbackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY timeOfDay ASC, createdAtMillis ASC")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE isArchived = 0")
    suspend fun getActiveHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id LIMIT 1")
    suspend fun getHabitById(id: Long): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Delete
    suspend fun delete(habit: HabitEntity)

    @Query("SELECT * FROM habit_logs WHERE dateKey >= :sinceDateKey ORDER BY dateKey DESC")
    fun observeLogsSince(sinceDateKey: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND dateKey = :dateKey LIMIT 1")
    suspend fun getLogForDay(habitId: Long, dateKey: String): HabitLogEntity?

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId ORDER BY dateKey DESC")
    suspend fun getLogsForHabit(habitId: Long): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE dateKey = :dateKey")
    suspend fun getLogsForDateOnce(dateKey: String): List<HabitLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HabitLogEntity): Long

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND dateKey = :dateKey")
    suspend fun deleteLogForDay(habitId: Long, dateKey: String)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY isCompleted ASC, createdAtMillis DESC")
    fun observeAllGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goal_milestones ORDER BY orderIndex ASC, id ASC")
    fun observeAllMilestones(): Flow<List<GoalMilestoneEntity>>

    @Query("SELECT * FROM goal_milestones WHERE goalId = :goalId ORDER BY orderIndex ASC, id ASC")
    suspend fun getMilestonesForGoal(goalId: Long): List<GoalMilestoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: GoalEntity): Long

    @Delete
    suspend fun deleteGoal(goal: GoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestone(milestone: GoalMilestoneEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestones(milestones: List<GoalMilestoneEntity>)

    @Update
    suspend fun updateMilestone(milestone: GoalMilestoneEntity)

    @Delete
    suspend fun deleteMilestone(milestone: GoalMilestoneEntity)

    @Query("DELETE FROM goal_milestones WHERE goalId = :goalId")
    suspend fun deleteMilestonesForGoal(goalId: Long)
}

@Dao
interface NeuralFeedbackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: NeuralFeedbackEntity): Long

    @Query("SELECT * FROM neural_feedback ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecent(): Flow<List<NeuralFeedbackEntity>>

    @Query("SELECT COUNT(*) FROM neural_feedback")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM neural_feedback")
    suspend fun clearAll()
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages ORDER BY timestampMillis ASC, id ASC")
    fun observeMessages(): Flow<List<AiChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(msg: AiChatMessageEntity): Long

    @Query("UPDATE ai_chat_messages SET transferredIdsCsv = :csv WHERE id = :id")
    suspend fun updateTransferredCsv(id: Long, csv: String)

    @Query("DELETE FROM ai_chat_messages")
    suspend fun clearAll()
}
