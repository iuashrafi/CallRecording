package com.example.myfirstapp.data.model

data class DiscoveredRecording(
    val mediaStoreId: Long,
    val displayName: String,
    val filePath: String,
    val contactName: String,
    val recordedAt: Long,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedEpochSeconds: Long,
)
