package com.example.mandiledger.events

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.EventDao
import com.example.mandiledger.core.db.EventEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EventsUiState(
    val events: List<EventEntity> = emptyList(),
    val error: String? = null,
    val isSaving: Boolean = false,
    val saveSucceeded: Boolean = false
)

@HiltViewModel
class EventsViewModel @Inject constructor(
    private val eventDao: EventDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(EventsUiState())
    val uiState: StateFlow<EventsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            eventDao.observeAll()
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    Log.e(TAG, "Failed to load events", exception)
                    _uiState.update {
                        it.copy(error = exception.message ?: "Could not load events.")
                    }
                }
                .collect { events ->
                    _uiState.update { it.copy(events = events, error = null) }
                }
        }
    }

    fun save(event: EventEntity) {
        if (_uiState.value.isSaving) return
        if (event.name.isBlank()) {
            _uiState.update { it.copy(error = "Enter an event name.") }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, saveSucceeded = false) }
        viewModelScope.launch {
            try {
                eventDao.save(
                    event.copy(
                        name = event.name.trim(),
                        impactNote = event.impactNote?.trim()?.ifEmpty { null }
                    )
                )
                _uiState.update { it.copy(isSaving = false, saveSucceeded = true) }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to save event", exception)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = exception.message ?: "Could not save this event."
                    )
                }
            }
        }
    }

    fun delete(eventId: Long) {
        viewModelScope.launch {
            try {
                eventDao.delete(eventId)
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to delete event", exception)
                _uiState.update {
                    it.copy(error = exception.message ?: "Could not delete this event.")
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    fun consumeSaveSuccess() {
        _uiState.update { it.copy(saveSucceeded = false) }
    }

    private companion object {
        const val TAG = "EventsViewModel"
    }
}
