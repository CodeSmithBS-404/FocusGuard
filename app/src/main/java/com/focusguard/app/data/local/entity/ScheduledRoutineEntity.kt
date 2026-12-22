package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RoutineActionType {
    DEEP_GUARD,
    BEDTIME_SHIELD
}

/**
 * Scheduled recurring Focus / Bedtime routine stored in Room DB.
 * daysMask uses bitmask: bit 0 = Mon (1), bit 1 = Tue (2), ..., bit 6 = Sun (64).
 */
@Entity(tableName = "scheduled_routines")
data class ScheduledRoutineEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysMask: Int = 127, // All days default
    val actionType: RoutineActionType = RoutineActionType.DEEP_GUARD,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)
