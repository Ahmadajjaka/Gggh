package com.example.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.repository.BackupFrequency
import com.example.data.repository.UserPreferencesRepository
import java.util.concurrent.TimeUnit

class SqliteBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val prefs = prefsRepo.getBackupAndCloudPrefs()
        if (!prefs.autoBackupEnabled || prefs.safBackupTreeUri.isNullOrBlank()) {
            return Result.success()
        }
        val outcome = SqliteSafBackupManager.createConsistentDbBackupToSaf(
            context = applicationContext,
            treeUriString = prefs.safBackupTreeUri,
            retentionCount = prefs.autoBackupRetentionCount,
            prefsRepo = prefsRepo
        )
        return if (outcome.success) Result.success() else Result.retry()
    }
}

object SqliteBackupScheduler {
    private const val UNIQUE_WORK_NAME = "mamo_sqlite_saf_periodic_backup"

    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        frequency: BackupFrequency,
        intervalHours: Int
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val effectiveHours = when (frequency) {
            BackupFrequency.DAILY -> 24L
            BackupFrequency.WEEKLY -> 168L
            BackupFrequency.CUSTOM_HOURS -> intervalHours.toLong().coerceIn(1L, 168L)
        }

        val request = PeriodicWorkRequestBuilder<SqliteBackupWorker>(
            effectiveHours,
            TimeUnit.HOURS
        ).build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
