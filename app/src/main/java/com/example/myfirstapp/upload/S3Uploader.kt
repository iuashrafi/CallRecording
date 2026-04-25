package com.example.myfirstapp.upload

import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.s3.AmazonS3Client
import com.amazonaws.services.s3.model.ObjectMetadata
import com.amazonaws.services.s3.model.PutObjectRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class S3Uploader @Inject constructor() {

    /**
     * Uploads [localFilePath] to S3 at [s3Key] and returns the S3 URI on success.
     * Runs entirely on [Dispatchers.IO].
     */
    suspend fun upload(localFilePath: String, s3Key: String): String = withContext(Dispatchers.IO) {
        check(AwsConfig.isConfigured) {
            "AWS credentials are not configured. Fill in local.properties."
        }

        val file = File(localFilePath)
        val credentials = BasicAWSCredentials(AwsConfig.accessKeyId, AwsConfig.secretAccessKey)
        val client = AmazonS3Client(credentials, Region.getRegion(Regions.fromName(AwsConfig.region)))

        val metadata = ObjectMetadata().apply {
            contentType = "audio/mp4"
            contentLength = file.length()
        }

        client.putObject(PutObjectRequest(AwsConfig.bucketName, s3Key, file.inputStream(), metadata))

        "s3://${AwsConfig.bucketName}/$s3Key"
    }
}
