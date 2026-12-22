package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Immutable cached daily usage summary for completed past days (yesterday through 6 days ago).
 * Prevents repeatedly re-parsing 20,000+ raw UsageEvents every time the user opens the app.
 */
@Entity(tableName = "cached_daily_usage")
data class CachedDailyUsageEntity(
    @PrimaryKey
    val dateKey: String,
    val totalScreenSeconds: Long = 0L,
    val distractionSeconds: Long = 0L,
    val perAppDistractionJson: String = "{}",
    val hourlyDistractionJson: String = "{}",
    val hourlyTotalJson: String = "{}",
    val cachedAtMillis: Long = System.currentTimeMillis()
)
