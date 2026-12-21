package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isDistractionApp: Boolean = false,
    val softLimitMinutes: Int = 10,
    val hardLimitMinutes: Int = 15,
    val dailyCapMinutes: Int = 30,
    val cooldownMinutes: Int = 3,
    val isPreHighlighted: Boolean = false
)
