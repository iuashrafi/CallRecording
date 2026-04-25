package com.example.myfirstapp.upload

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val recordingDao: RecordingDao,
    private val s3Uploader: S3Uploader,
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_MEDIA_STORE_ID = "media_store_id"
        const val KEY_S3_URI = "s3_uri"

        fun inputDataFor(mediaStoreId: Long) = workDataOf(KEY_MEDIA_STORE_ID to mediaStoreId)
    }

    override suspend fun doWork(): Result {
        val mediaStoreId = inputData.getLong(KEY_MEDIA_STORE_ID, -1L)
        if (mediaStoreId == -1L) return Result.failure()

        val entity = recordingDao.getByMediaStoreId(mediaStoreId) ?: return Result.failure()
        val filePath = entity.copiedToPrivatePath
            ?: return Result.failure(workDataOf("error" to "File not yet copied to private storage"))

        recordingDao.updateStatus(mediaStoreId, RecordingStatus.UPLOADING)

        return try {
            val s3Key = "recordings/${entity.sha256}.m4a"
            val s3Uri = s3Uploader.upload(filePath, s3Key)
            recordingDao.markUploaded(mediaStoreId, s3Key)
            Result.success(workDataOf(KEY_S3_URI to s3Uri))
        } catch (e: Exception) {
            recordingDao.updateStatus(mediaStoreId, RecordingStatus.FAILED, e.message)
            Result.failure(workDataOf("error" to e.message))
        }
    }
}
