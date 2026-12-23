package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val identityStatement: String = "",
    val category: String = "Study",
    val iconKey: String = "check",
    val twoMinStarter: String,
    val cueStatement: String = "",
    val timeOfDay: String = "Morning", // Morning, Study/Work, Evening, Anytime
    val reminderHour: Int? = null,
    val reminderMinute: Int? = null,
    val frequencyType: String = "DAILY", // DAILY, WEEKDAYS, TIMES_PER_WEEK
    val daysMask: Int = 127,
    val targetPerWeek: Int = 7,
    val isAnchorGate: Boolean = false, // Require before unlocking social apps each morning
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val formationWeightedCount: Double = 0.0,
    val isArchived: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "habit_logs")
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val habitId: Long,
    val dateKey: String,
    val completionType: String = "FULL", // STARTER_2MIN, FULL
    val completedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val description: String = "",
    val targetDateKey: String = "",
    val category: String = "Study",
    val linkedHabitId: Long? = null,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "goal_milestones")
data class GoalMilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long,
    val title: String,
    val isDone: Boolean = false,
    val orderIndex: Int = 0
)

@Entity(tableName = "neural_feedback")
data class NeuralFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val strategyName: String,
    val outcomePositive: Boolean,
    val cueLabel: String = "",
    val hourOfDay: Int = 0,
    val predictedRiskPercent: Int = 0,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_chat_messages")
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val role: String, // "user" or "assistant"
    val text: String,
    val actionsJson: String = "[]",
    val transferredIdsCsv: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)
