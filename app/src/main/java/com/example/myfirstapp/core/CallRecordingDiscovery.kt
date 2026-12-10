package com.example.myfirstapp.core

import android.content.Context
import android.provider.MediaStore
import com.example.myfirstapp.data.model.DiscoveredRecording
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallRecordingDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    /** `(DATA LIKE ? OR DATA LIKE ? ...)` over every known recorder folder. */
    @Suppress("DEPRECATION")
    private val pathSelection: String =
        RecorderProfiles.ALL_PATTERNS.joinToString(" OR ", "(", ")") { "${MediaStore.Audio.Media.DATA} LIKE ?" }

    /**
     * Returns call recordings from any known recorder folder added to MediaStore after
     * [watermarkEpochSeconds], sorted by DATE_ADDED ascending so the caller can advance the
     * watermark safely.
     */
    @Suppress("DEPRECATION")
    fun discoverSince(watermarkEpochSeconds: Long): List<DiscoveredRecording> {
        val results = mutableListOf<DiscoveredRecording>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
        )
        val selection = "$pathSelection AND ${MediaStore.Audio.Media.DATE_ADDED} > ?"
        val args = (RecorderProfiles.ALL_PATTERNS + watermarkEpochSeconds.toString()).toTypedArray()

        context.contentResolver.query(
            uri, projection, selection, args, "${MediaStore.Audio.Media.DATE_ADDED} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                val filePath = cursor.getString(dataCol) ?: continue
                val parsed = RecordingNameParser.parse(displayName)

                // Unknown filename format: use the file's modified time (≈ end of call).
                val recordedAt = parsed.recordedAtMillis ?: (cursor.getLong(dateModifiedCol) * 1000L)

                results += DiscoveredRecording(
                    mediaStoreId = cursor.getLong(idCol),
                    displayName = displayName,
                    filePath = filePath,
                    contactName = parsed.contactName,
                    recordedAt = recordedAt,
                    sizeBytes = cursor.getLong(sizeCol),
                    durationMs = cursor.getLong(durationCol),
                    dateAddedEpochSeconds = cursor.getLong(dateAddedCol),
                )
            }
        }

        return results
    }

    /** Raw count of all MediaStore audio files in any known recorder folder. */
    fun countAllMatching(): Int = countPerProfile().values.sum()

    /** All-time count of audio files per recorder profile (profiles with 0 included). */
    @Suppress("DEPRECATION")
    fun countPerProfile(): Map<RecorderProfile, Int> {
        val counts = RecorderProfiles.ALL.associateWith { 0 }.toMutableMap()
        context.contentResolver.query(
            uri, arrayOf(MediaStore.Audio.Media.DATA), pathSelection, RecorderProfiles.ALL_PATTERNS.toTypedArray(), null
        )?.use { cursor ->
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                val profile = RecorderProfiles.profileFor(cursor.getString(dataCol) ?: continue) ?: continue
                counts[profile] = counts.getValue(profile) + 1
            }
        }
        return counts
    }

    data class FolderCount(val folder: String, val count: Int, val recorderFiles: Int)

    /**
     * Audio folders that are NOT a known recorder folder but could hold call recordings: the
     * path mentions "call"/"record", or MediaStore flags files in it as made by a recorder app
     * (IS_RECORDING). Used on new devices to find where their built-in recorder saves.
     */
    @Suppress("DEPRECATION")
    fun findCandidateFolders(limit: Int = 15): List<FolderCount> {
        val counts = mutableMapOf<String, IntArray>() // folder -> [files, IS_RECORDING files]
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.IS_RECORDING),
            null, null, null,
        )?.use { cursor ->
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val recCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_RECORDING)
            while (cursor.moveToNext()) {
                val path = cursor.getString(dataCol) ?: continue
                if (RecorderProfiles.profileFor(path) != null) continue
                val folder = File(path).parent ?: continue
                val isRecording = cursor.getInt(recCol) == 1
                val looksLikeCalls = folder.contains("call", ignoreCase = true) ||
                    folder.contains("record", ignoreCase = true)
                if (!isRecording && !looksLikeCalls) continue
                val c = counts.getOrPut(folder) { IntArray(2) }
                c[0]++
                if (isRecording) c[1]++
            }
        }
        return counts.entries
            .map { (folder, c) -> FolderCount(folder, c[0], c[1]) }
            .sortedByDescending { it.count }
            .take(limit)
    }
}
