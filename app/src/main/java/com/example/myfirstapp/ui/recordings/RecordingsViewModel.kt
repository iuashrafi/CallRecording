package com.example.myfirstapp.ui.recordings

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myfirstapp.core.SyncScheduler
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** What the player is doing; [recordingId] is the row's mediaStoreId (negative for shared imports). */
data class PlaybackState(
    val recordingId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val error: String? = null,
)

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    private val recordingDao: RecordingDao,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    val recordings: StateFlow<List<RecordingEntity>> = recordingDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _playback = MutableStateFlow(PlaybackState())
    val playback: StateFlow<PlaybackState> = _playback.asStateFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    fun syncNow() = syncScheduler.enqueueSyncNow()

    fun uploadRecording(mediaStoreId: Long) = syncScheduler.enqueueUpload(mediaStoreId)

    /** Play/pause toggle: resumes or pauses the current recording, or starts a different one. */
    fun togglePlay(entity: RecordingEntity) {
        val current = _playback.value
        val p = player
        if (p != null && current.recordingId == entity.mediaStoreId) {
            if (p.isPlaying) {
                p.pause()
                progressJob?.cancel()
                _playback.value = current.copy(isPlaying = false, positionMs = p.currentPosition)
            } else {
                p.start()
                _playback.value = current.copy(isPlaying = true)
                startProgressUpdates()
            }
            return
        }
        start(entity)
    }

    fun seekTo(positionMs: Int) {
        val p = player ?: return
        p.seekTo(positionMs)
        _playback.value = _playback.value.copy(positionMs = positionMs)
    }

    fun stop() {
        releasePlayer()
        _playback.value = PlaybackState()
    }

    private fun start(entity: RecordingEntity) {
        releasePlayer()
        // Prefer the app's private copy; fall back to the original file for discovered rows.
        val path = listOfNotNull(entity.copiedToPrivatePath, entity.filePath)
            .firstOrNull { File(it).canRead() }
        if (path == null) {
            _playback.value = PlaybackState(recordingId = entity.mediaStoreId, error = "Audio file not found")
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(path)
                setOnCompletionListener {
                    progressJob?.cancel()
                    it.seekTo(0)
                    _playback.value = _playback.value.copy(isPlaying = false, positionMs = 0)
                }
                prepare() // local file: fast enough to prepare synchronously
                start()
            }
            player = mp
            _playback.value = PlaybackState(
                recordingId = entity.mediaStoreId,
                isPlaying = true,
                durationMs = mp.duration.coerceAtLeast(0),
            )
            startProgressUpdates()
        } catch (e: Exception) {
            releasePlayer()
            _playback.value = PlaybackState(
                recordingId = entity.mediaStoreId,
                error = "Can't play this file: ${e.message ?: e.javaClass.simpleName}",
            )
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val p = player ?: break
                if (!p.isPlaying) break
                _playback.value = _playback.value.copy(positionMs = p.currentPosition)
                delay(250)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        player?.release()
        player = null
    }

    override fun onCleared() {
        releasePlayer()
    }
}
