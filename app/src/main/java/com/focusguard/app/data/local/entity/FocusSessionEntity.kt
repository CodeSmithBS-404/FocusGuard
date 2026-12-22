package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateKey: String,
    val durationSeconds: Long,
    val qualityRating: String = "", // DEEP, GOOD, DISTRACTED, or empty
    val urgesDefeated: Int = 0,
    val linkedTaskId: Long? = null,
    val completedAtMillis: Long = System.currentTimeMillis()
)
