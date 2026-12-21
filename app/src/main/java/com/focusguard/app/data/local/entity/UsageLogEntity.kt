package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class UsageLogType {
    DISTRACTION, STUDY, SCREEN_ON
}

@Entity(
    tableName = "usage_logs",
    indices = [Index(value = ["dateKey"]), Index(value = ["packageName", "dateKey"])]
)
data class UsageLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val dateKey: String,
    val hourOfDay: Int,
    val durationSeconds: Long,
    val logType: UsageLogType,
    val timestampMillis: Long = System.currentTimeMillis()
)
