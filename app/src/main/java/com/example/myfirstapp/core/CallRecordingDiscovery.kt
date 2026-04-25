package com.example.myfirstapp.core

import android.content.Context
import android.provider.MediaStore
import com.example.myfirstapp.data.model.DiscoveredRecording
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallRecordingDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private val FILENAME_REGEX = Regex("""^Call recording (.+)_(\d{6})_(\d{6})\.m4a$""")
        private val DATE_FORMAT = SimpleDateFormat("yyyyMMdd HHmmss", Locale.US)
        private const val CALL_PATH_FILTER = "%Recordings/Call%"
        private const val DISPLAY_NAME_FILTER = "Call recording%"
    }

    /**
     * Returns all matching recordings added to MediaStore after [watermarkEpochSeconds].
     * Results are sorted by DATE_ADDED ascending so the caller can advance the watermark safely.
     */
    @Suppress("DEPRECATION")
    fun discoverSince(watermarkEpochSeconds: Long): List<DiscoveredRecording> {
        val results = mutableListOf<DiscoveredRecording>()

        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = buildString {
            append("${MediaStore.Audio.Media.DATA} LIKE ? AND ")
            append("${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ? AND ")
            append("${MediaStore.Audio.Media.DATE_ADDED} > ?")
        }
        val args = arrayOf(CALL_PATH_FILTER, DISPLAY_NAME_FILTER, watermarkEpochSeconds.toString())

        context.contentResolver.query(
            uri, projection, selection, args, "${MediaStore.Audio.Media.DATE_ADDED} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                val match = FILENAME_REGEX.find(displayName) ?: continue
                val contactName = match.groupValues[1]
                val yymmdd = match.groupValues[2]
                val hhmmss = match.groupValues[3]

                val recordedAt = try {
                    DATE_FORMAT.parse("20$yymmdd $hhmmss")?.time ?: continue
                } catch (_: Exception) {
                    continue
                }

                val filePath = cursor.getString(dataCol) ?: continue

                results += DiscoveredRecording(
                    mediaStoreId = cursor.getLong(idCol),
                    displayName = displayName,
                    filePath = filePath,
                    contactName = contactName,
                    recordedAt = recordedAt,
                    sizeBytes = cursor.getLong(sizeCol),
                    durationMs = cursor.getLong(durationCol),
                    dateAddedEpochSeconds = cursor.getLong(dateAddedCol),
                )
            }
        }

        return results
    }

    /** Raw count of all MediaStore entries matching the Samsung call-recording pattern. */
    @Suppress("DEPRECATION")
    fun countAllMatching(): Int {
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val selection = "${MediaStore.Audio.Media.DATA} LIKE ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
        val args = arrayOf(CALL_PATH_FILTER, DISPLAY_NAME_FILTER)

        return context.contentResolver.query(
            uri, arrayOf(MediaStore.Audio.Media._ID), selection, args, null
        )?.use { it.count } ?: 0
    }
}
