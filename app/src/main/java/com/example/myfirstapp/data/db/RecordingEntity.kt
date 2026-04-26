package com.example.myfirstapp.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "recordings",
    indices = [
        Index(value = ["sha256"], unique = true),
        Index(value = ["status"]),
    ],
)
data class RecordingEntity(
    @PrimaryKey val mediaStoreId: Long,
    val displayName: String,
    val filePath: String,
    val contactName: String,
    val recordedAt: Long,
    val sizeBytes: Long,
    val durationMs: Long,
    val sha256: String,
    val status: RecordingStatus,
    val copiedToPrivatePath: String?,
    val lastError: String?,
    val s3Key: String?,
    val backendRecordingId: String?,
)
