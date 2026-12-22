package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_recovery_plans")
data class AppRecoveryPlanEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val baselineDailyMinutes: Int = 60,
    val baselineDailyOpens: Int = 15,
    val baselineAvgSessionMinutes: Int = 10,
    val currentDailyMinutesCap: Int = 54,
    val currentDailyOpensCap: Int = 13,
    val currentSessionLimitMinutes: Int = 10,
    val targetDailyMinutes: Int = 25,
    val targetDailyOpens: Int = 8,
    val stageLevel: Int = 1,
    val paceName: String = "BALANCED",
    val severityLabel: String = "Moderate",
    val consecutiveCleanDays: Int = 0,
    val consecutiveMissedDays: Int = 0,
    val lastEvaluatedDateKey: String = "",
    val lastStepDateKey: String = "",
    val peakHoursLabel: String = "",
    val statusNote: String = "Week 1 starts at 90% of your baseline.",
    val isActive: Boolean = true,
    val isPaused: Boolean = false
)
