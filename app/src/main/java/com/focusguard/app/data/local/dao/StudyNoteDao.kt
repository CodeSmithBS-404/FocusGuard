package com.focusguard.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.focusguard.app.data.local.entity.StudyNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyNoteDao {

    @Query("SELECT * FROM study_notes ORDER BY isPinnedFocus DESC, updatedAtMillis DESC")
    fun observeAllNotes(): Flow<List<StudyNoteEntity>>

    @Query("SELECT * FROM study_notes WHERE isPinnedFocus = 1 LIMIT 1")
    fun observePinnedFocusNote(): Flow<StudyNoteEntity?>

    @Query("SELECT * FROM study_notes WHERE isPinnedFocus = 1 LIMIT 1")
    suspend fun getPinnedFocusNote(): StudyNoteEntity?

    @Query(
        """
        SELECT * FROM study_notes
        WHERE title LIKE '%' || :query || '%'
           OR content LIKE '%' || :query || '%'
           OR tag LIKE '%' || :query || '%'
        ORDER BY isPinnedFocus DESC, updatedAtMillis DESC
        """
    )
    fun searchNotes(query: String): Flow<List<StudyNoteEntity>>

    @Query("SELECT * FROM study_notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Long): StudyNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: StudyNoteEntity): Long

    @Update
    suspend fun updateNote(note: StudyNoteEntity)

    @Query("UPDATE study_notes SET isPinnedFocus = 0 WHERE isPinnedFocus = 1")
    suspend fun clearAllPinnedFocus()

    @Query("UPDATE study_notes SET isPinnedFocus = :pinned, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setPinnedFocus(id: Long, pinned: Boolean, updatedAt: Long)

    @Transaction
    suspend fun pinSingleFocusNote(id: Long) {
        clearAllPinnedFocus()
        setPinnedFocus(id = id, pinned = true, updatedAt = System.currentTimeMillis())
    }

    @Delete
    suspend fun deleteNote(note: StudyNoteEntity)
}
