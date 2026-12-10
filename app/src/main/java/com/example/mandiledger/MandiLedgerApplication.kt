package com.example.mandiledger

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.mandiledger.export.DatabaseBackupWorker
import com.example.mandiledger.settings.AppPreferencesRepository
import dagger.hilt.android.HiltAndroidApp
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class MandiLedgerApplication : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var appPreferencesRepository: AppPreferencesRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        appPreferencesRepository.applySavedLanguage()
        WorkManager.initialize(this, workManagerConfiguration)
        val now = LocalDateTime.now()
        var firstRun = now.toLocalDate().atTime(BACKUP_HOUR, 0)
        if (!firstRun.isAfter(now)) firstRun = firstRun.plusDays(1)
        val initialDelay = Duration.between(now, firstRun).toMillis()
        val request = PeriodicWorkRequestBuilder<DatabaseBackupWorker>(
            1,
            TimeUnit.DAYS
        )
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            DatabaseBackupWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private companion object {
        const val BACKUP_HOUR = 2
    }
}
