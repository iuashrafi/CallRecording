package com.example.myfirstapp.backend

import com.google.gson.annotations.SerializedName

data class PrepareUploadRequest(
    @SerializedName("sha256")       val sha256: String,
    @SerializedName("displayName")  val displayName: String,
    @SerializedName("contactName")  val contactName: String,
    @SerializedName("recordedAt")   val recordedAt: Long,
    @SerializedName("durationMs")   val durationMs: Long,
    @SerializedName("sizeBytes")    val sizeBytes: Long,
    @SerializedName("deviceId")     val deviceId: String,
)

data class PrepareUploadResponse(
    @SerializedName("recordingId")          val recordingId: String,
    @SerializedName("uploadUrl")            val uploadUrl: String,
    @SerializedName("uploadUrlExpiresAt")   val uploadUrlExpiresAt: String,
)

data class ConfirmUploadRequest(
    @SerializedName("recordingId") val recordingId: String,
)

data class ConfirmUploadResponse(
    @SerializedName("status")         val status: String,
    @SerializedName("analysisStatus") val analysisStatus: String,
)
