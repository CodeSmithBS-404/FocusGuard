package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ear_health_summaries")
data class EarHealthSummaryEntity(
    @PrimaryKey
    val dateKey: String,
    val safeSeconds: Long = 0L,
    val cautionSeconds: Long = 0L,
    val dangerSeconds: Long = 0L,
    val highVolumeAlertCount: Int = 0,
    val longestContinuousSeconds: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val totalListeningSeconds: Long
        get() = safeSeconds + cautionSeconds + dangerSeconds
}
