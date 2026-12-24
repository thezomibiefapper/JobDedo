package com.example.notify

import android.app.job.JobScheduler
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules the 15-minute minimum WorkManager periodic remote-feed sync and cancels the
 * legacy JobScheduler job (id 7401) left behind by pre-1.1.0 installs.
 *
 * Note: periodic work is inexact under Doze, App Standby, battery savers, and OEM task killers;
 * force-stopping the app blocks work until next launch. Foreground open/refresh is immediate.
 */
object FeedSyncScheduler {
    const val WORK_NAME = "jobdedo-feed-sync-v1"
    const val REPEAT_INTERVAL_MINUTES = 15L
    const val FLEX_INTERVAL_MINUTES = 5L
    private const val LEGACY_JOB_ID = 7401

    fun schedulePeriodicSync(context: Context) {
        runCatching {
            (context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler)?.cancel(LEGACY_JOB_ID)
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<FeedSyncWorker>(
            REPEAT_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
            FLEX_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // KEEP preserves the existing 15m countdown across Activity recreations / rotations.
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
