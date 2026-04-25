package com.example.myfirstapp.core

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val recordingsDir: File
        get() = File(context.filesDir, "recordings").also { it.mkdirs() }

    fun computeSha256(filePath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        File(filePath).inputStream().use { stream ->
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (stream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Copies [sourcePath] into app-private storage as [sha256].m4a.
     * Returns the absolute path of the copied file.
     * Skips the copy if the destination already exists (idempotent).
     */
    fun copyToPrivateStorage(sourcePath: String, sha256: String): String {
        val dest = File(recordingsDir, "$sha256.m4a")
        if (!dest.exists()) {
            File(sourcePath).inputStream().use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return dest.absolutePath
    }
}
