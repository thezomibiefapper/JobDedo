package com.example.notify

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.JobAlertRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Battery-friendly, $0/month periodic background feed sync using Android's built-in
 * JobScheduler (no paid push server, no foreground service permission required, Play Store compliant).
 */
class BackgroundFeedSyncService : JobService() {
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val repo = JobAlertRepository(applicationContext)
        runningJob = CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                repo.ensureSeeded()
                repo.runLiveFeedScan()
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 7401
        private const val SYNC_INTERVAL_MS = 60L * 60L * 1000L // Every 1 hour when online
        private const val SYNC_FLEX_MS = 15L * 60L * 1000L

        fun schedulePeriodicSync(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null && existing.intervalMillis == SYNC_INTERVAL_MS) return
            if (existing != null) {
                runCatching { scheduler.cancel(JOB_ID) }
            }
            val component = ComponentName(context, BackgroundFeedSyncService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(SYNC_INTERVAL_MS, SYNC_FLEX_MS)
                .setRequiresBatteryNotLow(true)
                .build()
            runCatching { scheduler.schedule(info) }
        }
    }
}
