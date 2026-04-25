package com.example.myfirstapp.ui.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myfirstapp.core.SyncScheduler
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingEntity
import com.example.myfirstapp.upload.AwsConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    private val recordingDao: RecordingDao,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    val recordings: StateFlow<List<RecordingEntity>> = recordingDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val awsConfigured: Boolean get() = AwsConfig.isConfigured

    fun syncNow() = syncScheduler.enqueueSyncNow()

    fun uploadRecording(mediaStoreId: Long) = syncScheduler.enqueueUpload(mediaStoreId)
}
