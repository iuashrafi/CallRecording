package com.example.myfirstapp.ui.diagnostics

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.myfirstapp.core.CallRecordingDiscovery
import com.example.myfirstapp.core.RecorderProfiles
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
    val installEpochSeconds: Long = watermarkStore.installEpochSeconds

    val watermark: StateFlow<Long> = watermarkStore.watermark
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _rawCount = MutableStateFlow(-1)
    val rawCount: StateFlow<Int> = _rawCount

    /** (profile name, all-time file count) for every known recorder folder; null while loading. */
    private val _profileCounts = MutableStateFlow<List<Pair<String, Int>>?>(null)
    val profileCounts: StateFlow<List<Pair<String, Int>>?> = _profileCounts

    /** Unknown audio folders that may hold call recordings; null while loading. */
    private val _candidateFolders = MutableStateFlow<List<CallRecordingDiscovery.FolderCount>?>(null)
    val candidateFolders: StateFlow<List<CallRecordingDiscovery.FolderCount>?> = _candidateFolders

    val recentWorkInfos: StateFlow<List<WorkInfo>> =
        workManager.getWorkInfosByTagLiveData(SyncScheduler.WORKER_TAG)
            .asFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refreshRawCount()
    }

    fun refreshRawCount() {
        viewModelScope.launch(Dispatchers.IO) {
            val perProfile = discovery.countPerProfile()
            _profileCounts.value = RecorderProfiles.ALL.map { it.name to (perProfile[it] ?: 0) }
            _rawCount.value = perProfile.values.sum()
            _candidateFolders.value = discovery.findCandidateFolders()
        }
    }

    /** Plain-text report a tester can paste into chat/email when trying a new device. */
    fun buildReport(): String = buildString {
        appendLine("CallRecording diagnostics")
        appendLine("Device: $deviceManufacturer $deviceModel (API $apiLevel)")
        appendLine("Known recorder folders (all-time files):")
        profileCounts.value?.forEach { (name, count) -> appendLine("  $name: $count") }
        appendLine("Other folders that look like call recordings:")
        val folders = candidateFolders.value.orEmpty()
        if (folders.isEmpty()) appendLine("  none")
        folders.forEach { appendLine("  ${it.folder}: ${it.count} files (${it.recorderFiles} flagged as recordings)") }
    }

    fun forceFullRescan() {
        viewModelScope.launch {
            watermarkStore.clear()
            syncScheduler.enqueueSyncNow()
        }
    }
}
