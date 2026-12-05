package com.stockline.fieldsales.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return when (SyncCoordinator.syncNow(applicationContext)) {
            SyncOutcome.SUCCESS, SyncOutcome.NO_SESSION, SyncOutcome.CONFLICTS_FOUND -> Result.success()
            SyncOutcome.SESSION_EXPIRED -> Result.failure()
            SyncOutcome.RETRY_LATER -> Result.retry()
        }
    }
}
