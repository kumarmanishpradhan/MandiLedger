package com.example.mandiledger.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.R
import com.example.mandiledger.export.LedgerExportManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupSettingsUiState(
    val lastBackupTimestamp: Long? = null,
    val isBusy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val restoreComplete: Boolean = false
)

@HiltViewModel
class BackupSettingsViewModel @Inject constructor(
    private val exportManager: LedgerExportManager,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        BackupSettingsUiState(lastBackupTimestamp = exportManager.lastBackupTimestamp())
    )
    val uiState: StateFlow<BackupSettingsUiState> = _uiState.asStateFlow()

    fun refreshLastBackup() {
        _uiState.update { it.copy(lastBackupTimestamp = exportManager.lastBackupTimestamp()) }
    }

    fun backupNow() {
        runOperation("Creating database backup…") {
            val backup = exportManager.createExternalDatabaseBackup()
            _uiState.update {
                it.copy(lastBackupTimestamp = exportManager.lastBackupTimestamp())
            }
            context.getString(R.string.backup_saved, backup.name)
        }
    }

    fun restoreFromFile(source: Uri) {
        runOperation("Validating and restoring database…") {
            exportManager.restoreDatabaseBackup(source)
            _uiState.update { it.copy(restoreComplete = true) }
            context.getString(R.string.database_restored_restart)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    private fun runOperation(progress: String, action: suspend () -> String) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, message = progress, error = null) }
        viewModelScope.launch {
            try {
                val message = action()
                _uiState.update { it.copy(isBusy = false, message = message) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Settings backup operation failed", exception)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = null,
                        error = exception.message ?: context.getString(R.string.backup_operation_failed)
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "BackupSettings"
    }
}
