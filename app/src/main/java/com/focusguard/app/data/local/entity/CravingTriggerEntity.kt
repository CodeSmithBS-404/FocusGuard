package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "craving_triggers")
data class CravingTriggerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val triggerLabel: String, // Bored, Stressed, Procrastinating, Habit, Quick Task
    val dateKey: String,
    val hourOfDay: Int,
    val timestampMillis: Long = System.currentTimeMillis()
)
