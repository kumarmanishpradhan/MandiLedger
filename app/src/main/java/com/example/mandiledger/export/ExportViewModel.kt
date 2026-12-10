package com.example.mandiledger.export

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExportRangePreset {
    DAY,
    WEEK,
    MONTH,
    CUSTOM
}

data class ExportUiState(
    val startEpochDay: Int = LocalDate.now().toEpochDay().toInt(),
    val endEpochDay: Int = LocalDate.now().toEpochDay().toInt(),
    val preset: ExportRangePreset = ExportRangePreset.DAY,
    val isBusy: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    val restoreComplete: Boolean = false
)

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val exportManager: LedgerExportManager
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    private val _shareUris = MutableSharedFlow<Uri>(extraBufferCapacity = 1)
    val shareUris: SharedFlow<Uri> = _shareUris.asSharedFlow()

    fun selectPreset(preset: ExportRangePreset) {
        val today = LocalDate.now()
        val (start, end) = when (preset) {
            ExportRangePreset.DAY -> today to today
            ExportRangePreset.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            ExportRangePreset.MONTH -> today.withDayOfMonth(1) to today
            ExportRangePreset.CUSTOM -> {
                _uiState.update { it.copy(preset = preset) }
                return
            }
        }
        _uiState.update {
            it.copy(
                startEpochDay = start.toEpochDay().toInt(),
                endEpochDay = end.toEpochDay().toInt(),
                preset = preset,
                error = null
            )
        }
    }

    fun selectCustomRange(startEpochDay: Int, endEpochDay: Int) {
        if (startEpochDay > endEpochDay) {
            _uiState.update { it.copy(error = "Start date must be on or before end date.") }
            return
        }
        _uiState.update {
            it.copy(
                startEpochDay = startEpochDay,
                endEpochDay = endEpochDay,
                preset = ExportRangePreset.CUSTOM,
                error = null
            )
        }
    }

    fun shareCsvArchive() {
        if (_uiState.value.isBusy) return
        launchOperation("Preparing CSV archive…") {
            val range = _uiState.value
            val file = exportManager.createCsvArchive(range.startEpochDay, range.endEpochDay)
            _shareUris.emit(exportManager.shareUri(file))
            "CSV archive is ready to share."
        }
    }

    fun createBackup(destination: Uri) {
        if (_uiState.value.isBusy) return
        launchOperation("Creating database backup…") {
            exportManager.createDatabaseBackup(destination)
            "Database backup saved."
        }
    }

    fun restoreBackup(source: Uri) {
        if (_uiState.value.isBusy) return
        launchOperation("Validating and restoring database…") {
            exportManager.restoreDatabaseBackup(source)
            _uiState.update { it.copy(restoreComplete = true) }
            "Database restored. Restart the app to load the restored records."
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(status = null, error = null) }
    }

    private fun launchOperation(progress: String, action: suspend () -> String) {
        _uiState.update { it.copy(isBusy = true, status = progress, error = null) }
        viewModelScope.launch {
            try {
                val result = action()
                _uiState.update { it.copy(isBusy = false, status = result) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Export or backup operation failed", exception)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        status = null,
                        error = exception.message ?: "The operation could not be completed."
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "ExportViewModel"
    }
}
