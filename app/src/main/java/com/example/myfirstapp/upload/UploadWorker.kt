package com.example.myfirstapp.upload

import android.content.Context
import android.provider.Settings
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.myfirstapp.backend.BackendRepository
import com.example.myfirstapp.backend.PrepareUploadRequest
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val recordingDao: RecordingDao,
    private val backendRepository: BackendRepository,
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_MEDIA_STORE_ID = "media_store_id"
        const val KEY_S3_URI = "s3_uri"

        fun inputDataFor(mediaStoreId: Long) = workDataOf(KEY_MEDIA_STORE_ID to mediaStoreId)
    }

    override suspend fun doWork(): Result {
        val mediaStoreId = inputData.getLong(KEY_MEDIA_STORE_ID, -1L)
        if (mediaStoreId == -1L) return Result.failure()

        val entity = recordingDao.getByMediaStoreId(mediaStoreId)
            ?: return Result.failure(workDataOf("error" to "Recording not found in DB"))

        val filePath = entity.copiedToPrivatePath
            ?: return Result.failure(workDataOf("error" to "File not yet copied to private storage"))

        recordingDao.updateStatus(mediaStoreId, RecordingStatus.UPLOADING)

        return try {
            val deviceId = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID,
            ) ?: "unknown"

            // Step 1 — ask backend to create a DB record and return a pre-signed S3 URL
            val prepareResponse = backendRepository.prepareUpload(
                PrepareUploadRequest(
                    sha256 = entity.sha256,
                    displayName = entity.displayName,
                    contactName = entity.contactName,
                    recordedAt = entity.recordedAt,
                    durationMs = entity.durationMs,
                    sizeBytes = entity.sizeBytes,
                    deviceId = deviceId,
                )
            )

            // Step 2 — stream the file directly to S3 (backend never touches the bytes)
            backendRepository.uploadToS3(prepareResponse.uploadUrl, filePath)

            // Step 3 — tell the backend the upload is complete so it can queue analysis
            backendRepository.confirmUpload(prepareResponse.recordingId)

            recordingDao.markUploaded(
                id = mediaStoreId,
                s3Key = "recordings/${entity.sha256}.m4a",
                backendRecordingId = prepareResponse.recordingId,
            )

            Result.success(workDataOf(KEY_S3_URI to "recordings/${entity.sha256}.m4a"))
        } catch (e: Exception) {
            recordingDao.updateStatus(mediaStoreId, RecordingStatus.FAILED, e.message)
            // Retry — WorkManager will back off exponentially
            Result.retry()
        }
    }
}
