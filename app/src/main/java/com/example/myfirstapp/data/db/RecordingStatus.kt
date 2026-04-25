package com.example.myfirstapp.data.db

/**
 * State machine: DISCOVERED → COPIED → READY → UPLOADED (future)
 * FAILED is a terminal state for the current attempt; the row can be reprocessed
 * by a future UploadWorker that checks lastError and retries.
 */
enum class RecordingStatus {
    DISCOVERED,
    COPIED,
    READY,
    FAILED,
}
