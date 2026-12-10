package com.example.mandiledger.export

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class DatabaseBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParameters: WorkerParameters,
    private val exportManager: LedgerExportManager
) : CoroutineWorker(context, workerParameters) {
    override suspend fun doWork(): Result =
        try {
            exportManager.createExternalDatabaseBackup()
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e(TAG, "Scheduled database backup failed", exception)
            Result.retry()
        }

    companion object {
        const val UNIQUE_WORK_NAME = "nightly_database_backup"
        private const val TAG = "DatabaseBackupWorker"
    }
}
