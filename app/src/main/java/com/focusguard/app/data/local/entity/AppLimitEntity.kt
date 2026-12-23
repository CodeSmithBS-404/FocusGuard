package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

object AppCloseBehavior {
    const val POPUP = "POPUP"
    const val AUTO_EXIT = "AUTO_EXIT"
    const val STUDY_LOCK_ONLY = "STUDY_LOCK_ONLY"
}

@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isDistractionApp: Boolean = false,
    val softLimitMinutes: Int = 20,
    val hardLimitMinutes: Int = 30,
    val dailyCapMinutes: Int = 90,
    val cooldownMinutes: Int = 5,
    val isPreHighlighted: Boolean = false,
    val reentryCooldownMinutes: Int = 5,
    val closeBehavior: String = AppCloseBehavior.POPUP
)
