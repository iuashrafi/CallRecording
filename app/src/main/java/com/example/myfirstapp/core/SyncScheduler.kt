package com.example.myfirstapp.core

import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.example.myfirstapp.upload.UploadWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncScheduler @Inject constructor(
    private val workManager: WorkManager,
) {
    companion object {
        const val PERIODIC_WORK_NAME = "discovery_periodic"
        const val ONE_TIME_WORK_NAME = "discovery_one_time"
        const val WORKER_TAG = "discovery"
        const val UPLOAD_WORK_TAG = "upload"
        private const val UPLOAD_WORK_NAME_PREFIX = "upload_"
    }

    fun enqueuePeriodicWork() {
        val request = PeriodicWorkRequestBuilder<DiscoveryWorker>(15, TimeUnit.MINUTES)
            .addTag(WORKER_TAG)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueSyncNow() {
        val request = OneTimeWorkRequestBuilder<DiscoveryWorker>()
            .addTag(WORKER_TAG)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun enqueueUpload(mediaStoreId: Long) {
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .addTag(UPLOAD_WORK_TAG)
            .setInputData(UploadWorker.inputDataFor(mediaStoreId))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .build()
        // KEEP: ignore a second tap if upload already queued/running for this recording
        workManager.enqueueUniqueWork(
            "$UPLOAD_WORK_NAME_PREFIX$mediaStoreId",
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}
