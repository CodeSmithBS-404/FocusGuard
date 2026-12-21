package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.StudyNoteDao
import com.focusguard.app.data.local.entity.StudyNoteEntity
import kotlinx.coroutines.flow.Flow

class StudyNoteRepository(private val dao: StudyNoteDao) {
    fun observeAllNotes(): Flow<List<StudyNoteEntity>> = dao.observeAllNotes()
    fun observePinnedFocusNote(): Flow<StudyNoteEntity?> = dao.observePinnedFocusNote()
    fun searchNotes(query: String): Flow<List<StudyNoteEntity>> =
        if (query.isBlank()) dao.observeAllNotes() else dao.searchNotes(query.trim())

    suspend fun getPinnedFocusNote(): StudyNoteEntity? = dao.getPinnedFocusNote()
    suspend fun getNoteById(id: Long): StudyNoteEntity? = dao.getNoteById(id)
    suspend fun saveNote(note: StudyNoteEntity): Long {
        val updated = note.copy(updatedAtMillis = System.currentTimeMillis())
        return if (updated.id == 0L) {
            dao.insertNote(updated)
        } else {
            dao.updateNote(updated)
            updated.id
        }
    }

    suspend fun togglePinFocus(note: StudyNoteEntity) {
        if (note.isPinnedFocus) {
            dao.setPinnedFocus(note.id, pinned = false, updatedAt = System.currentTimeMillis())
        } else {
            dao.pinSingleFocusNote(note.id)
        }
    }

    suspend fun deleteNote(note: StudyNoteEntity) = dao.deleteNote(note)
}
