package com.example.myfirstapp.backend

import retrofit2.http.Body
import retrofit2.http.POST

interface BackendApi {

    @POST("recordings/prepare")
    suspend fun prepareUpload(@Body request: PrepareUploadRequest): PrepareUploadResponse

    @POST("recordings/confirm")
    suspend fun confirmUpload(@Body request: ConfirmUploadRequest): ConfirmUploadResponse
}
