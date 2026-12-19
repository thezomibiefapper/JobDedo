package com.example.notify

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.JobAlertRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remote-only periodic feed sync executed via WorkManager (no FCM, no foreground service,
 * no on-device scraping). Periodic timing is best-effort under Doze/App Standby/OEM limits;
 * foreground open/refresh runs immediately.
 */
class FeedSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repo = JobAlertRepository(applicationContext)
            runCatching { repo.ensureSeeded() }
            repo.runRemoteFeedSync()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FeedSyncWorker", "remote feed sync failed (attempt ${runAttemptCount + 1})")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
