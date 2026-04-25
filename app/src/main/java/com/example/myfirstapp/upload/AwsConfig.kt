package com.example.myfirstapp.upload

import com.example.myfirstapp.BuildConfig

object AwsConfig {
    val accessKeyId: String     get() = BuildConfig.AWS_ACCESS_KEY_ID
    val secretAccessKey: String get() = BuildConfig.AWS_SECRET_ACCESS_KEY
    val bucketName: String      get() = BuildConfig.AWS_S3_BUCKET_NAME
    val region: String          get() = BuildConfig.AWS_S3_REGION

    val isConfigured: Boolean
        get() = accessKeyId.isNotBlank()
                && secretAccessKey.isNotBlank()
                && bucketName.isNotBlank()
                && region.isNotBlank()
}
