package com.example.myfirstapp.core

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingEntity
import com.example.myfirstapp.data.db.RecordingStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Imports recordings shared into the app (Android share sheet), for phones whose dialer keeps
 * call recordings in private storage, e.g. the Google Phone app on Motorola, OnePlus or Pixel.
 *
 * Shared files have no MediaStore id, so rows get a synthetic NEGATIVE id derived from the
 * file's SHA-256: it never collides with a real (positive) MediaStore id, and the same file
 * always maps to the same id.
 */
@Singleton
class ShareImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recordingDao: RecordingDao,
) {
    enum class Outcome { IMPORTED, DUPLICATE, FAILED }

    data class Result(val displayName: String, val outcome: Outcome, val error: String? = null)

    private val recordingsDir: File
        get() = File(context.filesDir, "recordings").also { it.mkdirs() }

    suspend fun import(uri: Uri): Result = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "shared recording"
        val tmp = File(context.cacheDir, "share_${System.nanoTime()}.tmp")
        try {
            // 1. Copy to a temp file while hashing (the URI grant only lasts while we're open).
            val digest = MessageDigest.getInstance("SHA-256")
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result(displayName, Outcome.FAILED, "Could not open shared file")
            input.use { stream ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = stream.read(buffer)
                        if (n == -1) break
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            if (tmp.length() == 0L) return@withContext Result(displayName, Outcome.FAILED, "Shared file is empty")
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

            // 2. Dedupe against everything already imported or discovered.
            if (recordingDao.getBySha256(sha256) != null) {
                return@withContext Result(displayName, Outcome.DUPLICATE)
            }

            // 3. Move into private storage, keeping the original extension.
            val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 } ?: "m4a"
            val dest = File(recordingsDir, "$sha256.$ext")
            if (!dest.exists() && !tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
            }

            // 4. Insert as COPIED; the time comes from the filename if it has one, else now.
            val parsed = RecordingNameParser.parse(displayName)
            recordingDao.insert(
                RecordingEntity(
                    mediaStoreId = syntheticId(sha256),
                    displayName = displayName,
                    filePath = uri.toString(),
                    contactName = parsed.contactName,
                    recordedAt = parsed.recordedAtMillis ?: System.currentTimeMillis(),
                    sizeBytes = dest.length(),
                    durationMs = readDurationMs(dest),
                    sha256 = sha256,
                    status = RecordingStatus.COPIED,
                    copiedToPrivatePath = dest.absolutePath,
                    lastError = null,
                    s3Key = null,
                    backendRecordingId = null,
                )
            )
            Result(displayName, Outcome.IMPORTED)
        } catch (e: Exception) {
            Result(displayName, Outcome.FAILED, e.message ?: e.javaClass.simpleName)
        } finally {
            tmp.delete()
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (_: Exception) {
        null
    }

    private fun readDurationMs(file: File): Long = try {
        MediaMetadataRetriever().run {
            try {
                setDataSource(file.absolutePath)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                release()
            }
        }
    } catch (_: Exception) {
        0L
    }

    /** Negative, stable id from the first 15 hex chars of the hash (fits in a positive Long). */
    private fun syntheticId(sha256: String): Long = -(sha256.take(15).toLong(16) + 1)
}
