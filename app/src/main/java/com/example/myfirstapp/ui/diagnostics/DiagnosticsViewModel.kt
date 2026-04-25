package com.example.myfirstapp.ui.diagnostics

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.myfirstapp.core.CallRecordingDiscovery
import com.example.myfirstapp.core.SyncScheduler
import com.example.myfirstapp.core.WatermarkStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val discovery: CallRecordingDiscovery,
    private val watermarkStore: WatermarkStore,
    private val syncScheduler: SyncScheduler,
    workManager: WorkManager,
) : ViewModel() {

    val deviceManufacturer: String = Build.MANUFACTURER
    val deviceModel: String = Build.MODEL
    val apiLevel: Int = Build.VERSION.SDK_INT
    val scannedPath: String = "/storage/emulated/0/Recordings/Call/"

    val watermark: StateFlow<Long> = watermarkStore.watermark
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _rawCount = MutableStateFlow(-1)
    val rawCount: StateFlow<Int> = _rawCount

    val recentWorkInfos: StateFlow<List<WorkInfo>> =
        workManager.getWorkInfosByTagLiveData(SyncScheduler.WORKER_TAG)
            .asFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refreshRawCount()
    }

    fun refreshRawCount() {
        viewModelScope.launch(Dispatchers.IO) {
            _rawCount.value = discovery.countAllMatching()
        }
    }

    fun forceFullRescan() {
        viewModelScope.launch {
            watermarkStore.clear()
            syncScheduler.enqueueSyncNow()
        }
    }
}
