package com.focusguard.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

data class ChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

@Entity(tableName = "study_notes")
data class StudyNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val content: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val tag: String = "",
    val isPinnedFocus: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
