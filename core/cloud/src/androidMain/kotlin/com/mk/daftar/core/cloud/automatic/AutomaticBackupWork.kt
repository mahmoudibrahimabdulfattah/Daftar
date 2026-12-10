package com.mk.daftar.core.cloud.automatic

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

internal const val AUTOMATIC_BACKUP_WORK = "daftar-automatic-backup"

/**
 * The unique upload job: network-constrained, not while the battery is low, and delayed to the planned time. It sends only
 * what the engine already prepared and holds no vault session. The engine reschedules whatever remains, so the job always
 * reports success and WorkManager's own backoff stays out of the retry policy.
 */
class AutomaticBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val engine = GlobalContext.getOrNull()?.get<AutomaticBackup>() as? AutomaticBackupEngine
        // The engine replans (and so cancels this unique work) once it records the result; finish the upload first.
        withContext(NonCancellable) { engine?.uploadDue() }
        return Result.success()
    }
}

/** Schedules [AutomaticBackupWorker] as the one unique run; a new plan replaces the previous one. */
internal class WorkManagerAutomaticBackupScheduler(private val context: Context) : AutomaticBackupScheduler {
    override fun schedule(delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(AUTOMATIC_BACKUP_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(AUTOMATIC_BACKUP_WORK)
    }
}
