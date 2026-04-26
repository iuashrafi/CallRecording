package com.example.myfirstapp.core

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingEntity
import com.example.myfirstapp.data.db.RecordingStatus
import com.example.myfirstapp.data.model.DiscoveredRecording
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class DiscoveryWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val discovery: CallRecordingDiscovery,
    private val watermarkStore: WatermarkStore,
    private val fileManager: FileManager,
    private val recordingDao: RecordingDao,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val watermark = watermarkStore.getCurrent()
            val discovered = discovery.discoverSince(watermark)
            var maxDateAdded = watermark

            for (recording in discovered) {
                processRecording(recording)
                maxDateAdded = maxOf(maxDateAdded, recording.dateAddedEpochSeconds)
            }

            if (maxDateAdded > watermark) {
                watermarkStore.save(maxDateAdded)
            }

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private suspend fun processRecording(recording: DiscoveredRecording) {
        val sha256 = try {
            fileManager.computeSha256(recording.filePath)
        } catch (e: Exception) {
            recordingDao.insert(recording.toEntity(status = RecordingStatus.FAILED, lastError = e.message))
            return
        }

        // Dedupe by sha256 — another device or a prior run may have already stored this file.
        if (recordingDao.getBySha256(sha256) != null) return

        val privatePath = try {
            fileManager.copyToPrivateStorage(recording.filePath, sha256)
        } catch (e: Exception) {
            recordingDao.insert(
                recording.toEntity(sha256 = sha256, status = RecordingStatus.FAILED, lastError = e.message)
            )
            return
        }

        recordingDao.insert(
            recording.toEntity(
                sha256 = sha256,
                status = RecordingStatus.COPIED,
                copiedToPrivatePath = privatePath,
            )
        )
    }
}

private fun DiscoveredRecording.toEntity(
    sha256: String = "",
    status: RecordingStatus = RecordingStatus.DISCOVERED,
    copiedToPrivatePath: String? = null,
    lastError: String? = null,
): RecordingEntity = RecordingEntity(
    mediaStoreId = mediaStoreId,
    displayName = displayName,
    filePath = filePath,
    contactName = contactName,
    recordedAt = recordedAt,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
    sha256 = sha256,
    status = status,
    copiedToPrivatePath = copiedToPrivatePath,
    lastError = lastError,
    s3Key = null,
    backendRecordingId = null,
)
