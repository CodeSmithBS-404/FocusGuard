package com.focusguard.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.repository.StudyNoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotesUiState(
    val searchQuery: String = "",
    val selectedTag: String? = null,
    val availableTags: List<String> = emptyList(),
    val notes: List<StudyNoteEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(
    private val noteRepository: StudyNoteRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedTag = MutableStateFlow<String?>(null)

    private val allNotesFlow = noteRepository.observeAllNotes()
    private val searchedNotesFlow = searchQuery.flatMapLatest { query ->
        noteRepository.searchNotes(query)
    }

    val uiState: StateFlow<NotesUiState> = combine(
        searchQuery,
        selectedTag,
        allNotesFlow,
        searchedNotesFlow
    ) { query, tag, allNotes, matched ->
        val tags = allNotes.map { it.tag.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        val filtered = if (tag == null) {
            matched
        } else {
            matched.filter { it.tag.equals(tag, ignoreCase = true) }
        }
        NotesUiState(
            searchQuery = query,
            selectedTag = tag,
            availableTags = tags,
            notes = filtered
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState()
    )

    fun onSearchChange(query: String) {
        searchQuery.value = query
    }

    fun onTagSelected(tag: String?) {
        selectedTag.value = if (selectedTag.value == tag) null else tag
    }

    fun togglePinFocus(note: StudyNoteEntity) {
        viewModelScope.launch {
            noteRepository.togglePinFocus(note)
        }
    }

    fun toggleChecklistItem(note: StudyNoteEntity, itemId: String) {
        val updatedChecklist = note.checklist.map { item ->
            if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
        }
        viewModelScope.launch {
            noteRepository.saveNote(note.copy(checklist = updatedChecklist))
        }
    }

    fun saveNote(
        existing: StudyNoteEntity?,
        title: String,
        content: String,
        tag: String,
        checklist: List<ChecklistItem>,
        pinAsFocus: Boolean
    ) {
        val trimmedTitle = title.trim().ifEmpty { "Untitled Note" }
        val cleanItems = checklist.filter { it.text.isNotBlank() }
        viewModelScope.launch {
            val entity = if (existing == null) {
                StudyNoteEntity(
                    title = trimmedTitle,
                    content = content.trim(),
                    tag = tag.trim(),
                    checklist = cleanItems,
                    isPinnedFocus = false
                )
            } else {
                existing.copy(
                    title = trimmedTitle,
                    content = content.trim(),
                    tag = tag.trim(),
                    checklist = cleanItems
                )
            }
            val savedId = noteRepository.saveNote(entity)
            val shouldTogglePin = when {
                existing == null && pinAsFocus -> true
                existing != null && existing.isPinnedFocus != pinAsFocus -> true
                else -> false
            }
            if (shouldTogglePin) {
                val persisted = noteRepository.getNoteById(savedId) ?: entity.copy(id = savedId)
                noteRepository.togglePinFocus(persisted)
            }
        }
    }

    fun deleteNote(note: StudyNoteEntity) {
        viewModelScope.launch {
            noteRepository.deleteNote(note)
        }
    }

    companion object {
        fun factory(noteRepository: StudyNoteRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NotesViewModel(noteRepository) as T
                }
            }
    }
}
