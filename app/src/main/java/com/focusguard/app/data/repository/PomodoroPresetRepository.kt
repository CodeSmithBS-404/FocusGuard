package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.PomodoroPresetDao
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import kotlinx.coroutines.flow.Flow

class PomodoroPresetRepository(private val dao: PomodoroPresetDao) {

    fun observeAllPresets(): Flow<List<PomodoroPresetEntity>> = dao.observeAllPresets()

    suspend fun ensureBuiltInPresets() {
        if (dao.getPresetCount() == 0) {
            dao.insertAllIgnore(builtInPresets())
        }
    }

    suspend fun saveCustomPreset(
        name: String,
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        roundsBeforeLongBreak: Int
    ): Long {
        val cleanName = name.trim().ifEmpty { "${focusMinutes}/${shortBreakMinutes} Custom" }.take(28)
        return dao.insertPreset(
            PomodoroPresetEntity(
                name = cleanName,
                focusMinutes = focusMinutes.coerceIn(1, 180),
                shortBreakMinutes = shortBreakMinutes.coerceIn(1, 60),
                longBreakMinutes = longBreakMinutes.coerceIn(5, 90),
                roundsBeforeLongBreak = roundsBeforeLongBreak.coerceIn(2, 8),
                isBuiltIn = false
            )
        )
    }

    suspend fun deletePreset(preset: PomodoroPresetEntity) {
        if (!preset.isBuiltIn) {
            dao.deletePreset(preset)
        }
    }

    companion object {
        fun builtInPresets(): List<PomodoroPresetEntity> = listOf(
            PomodoroPresetEntity(
                name = "25/5 Classic",
                focusMinutes = 25,
                shortBreakMinutes = 5,
                longBreakMinutes = 15,
                roundsBeforeLongBreak = 4,
                isBuiltIn = true,
                createdAtMillis = 1L
            ),
            PomodoroPresetEntity(
                name = "50/10 Deep",
                focusMinutes = 50,
                shortBreakMinutes = 10,
                longBreakMinutes = 20,
                roundsBeforeLongBreak = 4,
                isBuiltIn = true,
                createdAtMillis = 2L
            ),
            PomodoroPresetEntity(
                name = "15/3 Quick Sprint",
                focusMinutes = 15,
                shortBreakMinutes = 3,
                longBreakMinutes = 10,
                roundsBeforeLongBreak = 4,
                isBuiltIn = true,
                createdAtMillis = 3L
            )
        )
    }
}
