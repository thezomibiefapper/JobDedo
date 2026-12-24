package com.example.data

import com.example.notify.FeedSyncScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FeedSyncPolicyTest {

    @Test
    fun workManagerIntervalIsFifteenMinutesWithFiveMinuteFlex() {
        assertEquals(15L, FeedSyncScheduler.REPEAT_INTERVAL_MINUTES)
        assertEquals(5L, FeedSyncScheduler.FLEX_INTERVAL_MINUTES)
    }

    @Test
    fun remoteTimestampStaleThresholdIsFortyFiveMinutes() {
        val now = Instant.parse("2026-12-24T14:45:00Z")
        assertFalse(JobAlertRepository.isRemoteTimestampStale("2026-12-24T14:15:00Z", now))
        assertFalse(JobAlertRepository.isRemoteTimestampStale("2026-12-24T14:00:00Z", now))
        assertTrue(JobAlertRepository.isRemoteTimestampStale("2026-12-24T13:59:00Z", now))
        assertTrue(JobAlertRepository.isRemoteTimestampStale(null, now))
        assertTrue(JobAlertRepository.isRemoteTimestampStale("", now))
        assertTrue(JobAlertRepository.isRemoteTimestampStale("not-a-timestamp", now))
    }

    @Test
    fun freshRemoteDefersDirectScanUntilSixtyMinutes() {
        val min = 60L * 1000L
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 15L * min
            )
        )
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 59L * min
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 60L * min
            )
        )
    }

    @Test
    fun staleRemoteTriggersDirectFallbackEveryFifteenMinutes() {
        val min = 60L * 1000L
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = true,
                forceDirect = false,
                directAgeMs = 14L * min
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = true,
                forceDirect = false,
                directAgeMs = 15L * min
            )
        )
    }

    @Test
    fun unreachableRemoteTriggersDirectFallbackAfterTenMinutes() {
        val min = 60L * 1000L
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = false,
                remoteStale = true,
                forceDirect = false,
                directAgeMs = 9L * min
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = false,
                remoteStale = true,
                forceDirect = false,
                directAgeMs = 10L * min
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = false,
                remoteStale = true,
                forceDirect = false,
                directAgeMs = Long.MAX_VALUE
            )
        )
    }

    @Test
    fun directFirstRunsEveryFiveMinutesInForegroundAndFifteenInBackground() {
        val min = 60L * 1000L
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 4L * min,
                directFirst = true,
                foregroundPulse = true
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 5L * min,
                directFirst = true,
                foregroundPulse = true
            )
        )
        assertFalse(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 14L * min,
                directFirst = true,
                foregroundPulse = false
            )
        )
        assertTrue(
            JobAlertRepository.shouldRunDirectScan(
                allowDirectFallback = true,
                remoteAvailable = true,
                remoteStale = false,
                forceDirect = false,
                directAgeMs = 15L * min,
                directFirst = true,
                foregroundPulse = false
            )
        )
    }
}
