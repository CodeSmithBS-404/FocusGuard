package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_groups")
data class AppGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    /** Comma-separated Android package names belonging to this shared budget group. */
    val memberPackagesCsv: String,
    val dailyBudgetMinutes: Int = 45,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun memberPackages(): Set<String> = memberPackagesCsv
        .split(',')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .toSet()
}
