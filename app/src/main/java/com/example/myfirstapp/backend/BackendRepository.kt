package com.example.myfirstapp.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendRepository @Inject constructor(
    private val api: BackendApi,
    private val okHttpClient: OkHttpClient,
) {
    suspend fun prepareUpload(request: PrepareUploadRequest): PrepareUploadResponse =
        api.prepareUpload(request)

    /**
     * Streams the file directly to S3 using the pre-signed URL returned by the backend.
     * No AWS credentials needed — the URL itself is the auth token.
     */
    suspend fun uploadToS3(presignedUrl: String, filePath: String): Unit = withContext(Dispatchers.IO) {
        val file = File(filePath)
        val requestBody = file.asRequestBody("audio/mp4".toMediaType())
        val request = Request.Builder()
            .url(presignedUrl)
            .put(requestBody)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("S3 upload failed with HTTP ${response.code}: ${response.message}")
            }
        }
    }

    suspend fun confirmUpload(recordingId: String): ConfirmUploadResponse =
        api.confirmUpload(ConfirmUploadRequest(recordingId))
}
