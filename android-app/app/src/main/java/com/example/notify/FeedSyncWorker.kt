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
 * Hybrid periodic feed sync executed internally via WorkManager (no FCM, no Play Store updates,
 * no foreground service). Pulls the latest read-only remote feed when reachable and falls back to
 * direct on-device official portal / RSS fetching when remote is stale (>=45m) or unreachable, or
 * every 60m. Periodic timing is best-effort under Doze/App Standby/OEM limits; foreground open
 * triggers an immediate check.
 */
class FeedSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repo = JobAlertRepository(applicationContext)
            repo.ensureSeeded()
            repo.runRemoteFeedSync()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FeedSyncWorker", "feed sync failed (attempt ${runAttemptCount + 1})")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
