package com.example.myfirstapp.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.asFlow
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.myfirstapp.core.SyncScheduler
import com.example.myfirstapp.core.WatermarkStore
import com.example.myfirstapp.data.db.RecordingDao
import com.example.myfirstapp.data.db.RecordingStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val recordingDao: RecordingDao,
    private val syncScheduler: SyncScheduler,
    private val watermarkStore: WatermarkStore,
    workManager: WorkManager,
) : ViewModel() {

    val totalCount: StateFlow<Int> = recordingDao.countAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val discoveredCount: StateFlow<Int> = recordingDao.countByStatus(RecordingStatus.DISCOVERED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val copiedCount: StateFlow<Int> = recordingDao.countByStatus(RecordingStatus.COPIED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val failedCount: StateFlow<Int> = recordingDao.countByStatus(RecordingStatus.FAILED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val lastSyncEpochSeconds: StateFlow<Long> = watermarkStore.watermark
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val workState: StateFlow<WorkInfo.State?> =
        workManager.getWorkInfosForUniqueWorkLiveData(SyncScheduler.ONE_TIME_WORK_NAME)
            .asFlow()
            .map { infos -> infos.firstOrNull()?.state }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun syncNow() = syncScheduler.enqueueSyncNow()
}
