package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.AiChatDao
import com.focusguard.app.data.local.dao.GoalDao
import com.focusguard.app.data.local.dao.HabitDao
import com.focusguard.app.data.local.dao.NeuralFeedbackDao
import com.focusguard.app.data.local.entity.AiChatMessageEntity
import com.focusguard.app.data.local.entity.GoalEntity
import com.focusguard.app.data.local.entity.GoalMilestoneEntity
import com.focusguard.app.data.local.entity.HabitEntity
import com.focusguard.app.data.local.entity.HabitLogEntity
import com.focusguard.app.data.local.entity.NeuralFeedbackEntity
import com.focusguard.app.domain.habits.HabitStrengthMath
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class HabitRepository(private val dao: HabitDao) {
    private val fmt = DateTimeFormatter.ISO_LOCAL_DATE

    fun observeActiveHabits(): Flow<List<HabitEntity>> = dao.observeActiveHabits()

    fun observeLogsLast14Days(): Flow<List<HabitLogEntity>> =
        dao.observeLogsSince(LocalDate.now().minusDays(13).format(fmt))

    suspend fun getActiveHabitsOnce(): List<HabitEntity> = dao.getActiveHabitsOnce()

    suspend fun saveHabit(habit: HabitEntity): Long = dao.upsert(habit)

    suspend fun deleteHabit(habit: HabitEntity) = dao.delete(habit)

    suspend fun isAnchorHabitPendingToday(): Boolean {
        val anchors = dao.getActiveHabitsOnce().filter { it.isAnchorGate }
        if (anchors.isEmpty()) return false
        val todayKey = LocalDate.now().format(fmt)
        val todayLogs = dao.getLogsForDateOnce(todayKey).map { it.habitId }.toSet()
        return anchors.any { it.id !in todayLogs }
    }

    suspend fun getTopPendingStarterHabit(): HabitEntity? {
        val todayKey = LocalDate.now().format(fmt)
        val todayLogs = dao.getLogsForDateOnce(todayKey).map { it.habitId }.toSet()
        return dao.getActiveHabitsOnce()
            .firstOrNull { it.id !in todayLogs }
    }

    suspend fun toggleCompletion(
        habitId: Long,
        dateKey: String = LocalDate.now().format(fmt),
        completionType: String = "FULL"
    ) {
        val habit = dao.getHabitById(habitId) ?: return
        val existing = dao.getLogForDay(habitId, dateKey)
        if (existing != null && existing.completionType == completionType) {
            dao.deleteLogForDay(habitId, dateKey)
        } else {
            if (existing != null) dao.deleteLogForDay(habitId, dateKey)
            dao.insertLog(
                HabitLogEntity(
                    habitId = habitId,
                    dateKey = dateKey,
                    completionType = completionType
                )
            )
        }
        recomputeHabitStats(habit)
    }

    private suspend fun recomputeHabitStats(habit: HabitEntity) {
        val logs = dao.getLogsForHabit(habit.id)
        val weighted = logs.sumOf { if (it.completionType == "STARTER_2MIN") 0.65 else 1.0 }
        val completedSet = logs.map { it.dateKey }.toSet()
        val today = LocalDate.now()
        val orderedDesc = (0L..120L).map { today.minusDays(it).format(fmt) }
        val streak = HabitStrengthMath.computeCurrentStreak(
            completedDateKeysDesc = completedSet,
            todayKey = today.format(fmt),
            yesterdayKey = today.minusDays(1).format(fmt),
            previousDaysOrderedDesc = orderedDesc,
            allowSingleFreeze = true
        )
        dao.update(
            habit.copy(
                currentStreak = streak,
                longestStreak = maxOf(habit.longestStreak, streak),
                formationWeightedCount = weighted
            )
        )
    }
}

class GoalRepository(private val dao: GoalDao) {
    fun observeAllGoals(): Flow<List<GoalEntity>> = dao.observeAllGoals()
    fun observeAllMilestones(): Flow<List<GoalMilestoneEntity>> = dao.observeAllMilestones()

    suspend fun createGoalWithMilestones(
        title: String,
        description: String,
        targetDateKey: String,
        category: String,
        milestones: List<String>
    ): Long {
        val id = dao.upsertGoal(
            GoalEntity(
                title = title.trim(),
                description = description.trim(),
                targetDateKey = targetDateKey,
                category = category
            )
        )
        val items = milestones.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
            .mapIndexed { idx, label ->
                GoalMilestoneEntity(goalId = id, title = label, orderIndex = idx)
            }
        if (items.isNotEmpty()) dao.insertMilestones(items)
        return id
    }

    suspend fun toggleGoalCompleted(goal: GoalEntity) {
        dao.upsertGoal(goal.copy(isCompleted = !goal.isCompleted))
    }

    suspend fun toggleMilestone(milestone: GoalMilestoneEntity) {
        dao.updateMilestone(milestone.copy(isDone = !milestone.isDone))
    }

    suspend fun addMilestone(goalId: Long, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val existing = dao.getMilestonesForGoal(goalId)
        dao.insertMilestone(GoalMilestoneEntity(goalId = goalId, title = clean, orderIndex = existing.size))
    }

    suspend fun deleteGoal(goal: GoalEntity) {
        dao.deleteMilestonesForGoal(goal.id)
        dao.deleteGoal(goal)
    }
}

class NeuralFeedbackRepository(private val dao: NeuralFeedbackDao) {
    fun observeRecent(): Flow<List<NeuralFeedbackEntity>> = dao.observeRecent()
    fun observeCount(): Flow<Int> = dao.observeCount()
    suspend fun record(entry: NeuralFeedbackEntity) = dao.insert(entry)
    suspend fun clearAll() = dao.clearAll()
}

class AiChatRepository(private val dao: AiChatDao) {
    fun observeMessages(): Flow<List<AiChatMessageEntity>> = dao.observeMessages()
    suspend fun addMessage(
        role: String,
        text: String,
        actionsJson: String = "[]"
    ): Long = dao.insert(
        AiChatMessageEntity(role = role, text = text, actionsJson = actionsJson)
    )
    suspend fun markActionTransferred(messageId: Long, existingCsv: String, actionIndex: Int): String {
        val set = existingCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        set.add(actionIndex.toString())
        val updated = set.sorted().joinToString(",")
        dao.updateTransferredCsv(messageId, updated)
        return updated
    }
    suspend fun clearAll() = dao.clearAll()
}
