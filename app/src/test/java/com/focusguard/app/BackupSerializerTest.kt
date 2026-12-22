package com.focusguard.app

import com.focusguard.app.core.backup.BackupSerializer
import com.focusguard.app.core.backup.FocusGuardBackup
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import com.focusguard.app.data.local.entity.RoutineActionType
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializerTest {

    @Test
    fun roundTripPreservesNotesTasksPresetsRoutinesAndSettings() {
        val original = FocusGuardBackup(
            version = 1,
            exportedAtMillis = 1_700_000_000_000L,
            dailyRecreationalBudgetMinutes = 60,
            dailyStudyGoalMinutes = 90,
            themeAccent = "NORDIC_SLATE",
            surfaceMode = "AMOLED_BLACK",
            overlayBackdropStyle = "FROSTED_PINE",
            notes = listOf(
                StudyNoteEntity(
                    title = "Biology \"Chapter 4\"",
                    content = "Line 1\nLine 2 with \\ backslash",
                    tag = "Bio",
                    isPinnedFocus = true,
                    checklist = listOf(ChecklistItem("c1", "Draw cell diagram", true))
                )
            ),
            tasks = listOf(
                StudyTaskEntity(
                    title = "Solve 10 calculus problems",
                    subject = "Math",
                    dueAtMillis = 1_700_003_600_000L,
                    priority = TaskPriority.HIGH,
                    recurrence = TaskRecurrence.WEEKDAYS,
                    targetPomodoros = 3,
                    completedPomodoros = 1
                )
            ),
            presets = listOf(
                PomodoroPresetEntity(
                    name = "Deep Sprint",
                    focusMinutes = 40,
                    shortBreakMinutes = 8,
                    longBreakMinutes = 20,
                    roundsBeforeLongBreak = 3,
                    isBuiltIn = false
                )
            ),
            routines = listOf(
                ScheduledRoutineEntity(
                    name = "Morning Focus",
                    startHour = 7,
                    startMinute = 0,
                    endHour = 9,
                    endMinute = 30,
                    daysMask = 63,
                    actionType = RoutineActionType.DEEP_GUARD,
                    isEnabled = true
                )
            )
        )

        val json = BackupSerializer.encode(original)
        val decodedResult = BackupSerializer.decode(json)
        assertTrue("Expected decode success, got: ${decodedResult.exceptionOrNull()}", decodedResult.isSuccess)
        val decoded = decodedResult.getOrThrow()

        assertEquals(60, decoded.dailyRecreationalBudgetMinutes)
        assertEquals(90, decoded.dailyStudyGoalMinutes)
        assertEquals("NORDIC_SLATE", decoded.themeAccent)
        assertEquals("AMOLED_BLACK", decoded.surfaceMode)
        assertEquals("FROSTED_PINE", decoded.overlayBackdropStyle)
        assertEquals("Biology \"Chapter 4\"", decoded.notes.single().title)
        assertEquals("Line 1\nLine 2 with \\ backslash", decoded.notes.single().content)
        assertTrue(decoded.notes.single().checklist.single().isChecked)
        assertEquals(3, decoded.tasks.single().targetPomodoros)
        assertEquals(1, decoded.tasks.single().completedPomodoros)
        assertEquals("Deep Sprint", decoded.presets.single().name)
        assertEquals("Morning Focus", decoded.routines.single().name)
    }
}
