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

        fun schedulePeriodicSync(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val component = ComponentName(context, BackgroundFeedSyncService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(6L * 60L * 60L * 1000L) // Every 6 hours when online
                .setRequiresBatteryNotLow(true)
                .build()
            runCatching { scheduler.schedule(info) }
        }
    }
}
