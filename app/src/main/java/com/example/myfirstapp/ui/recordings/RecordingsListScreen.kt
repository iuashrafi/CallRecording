package com.example.myfirstapp.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myfirstapp.data.db.RecordingEntity
import com.example.myfirstapp.data.db.RecordingStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsListScreen(
    onBack: () -> Unit,
    viewModel: RecordingsViewModel = hiltViewModel(),
) {
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recordings (${recordings.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.syncNow() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync now")
                    }
                },
            )
        },
    ) { padding ->
        if (recordings.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No recordings found", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tap the refresh icon to sync",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(recordings, key = { it.mediaStoreId }) { recording ->
                    RecordingCard(
                        entity = recording,
                        playback = playback.takeIf { it.recordingId == recording.mediaStoreId },
                        onTogglePlay = { viewModel.togglePlay(recording) },
                        onSeek = viewModel::seekTo,
                        onUpload = { viewModel.uploadRecording(recording.mediaStoreId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingCard(
    entity: RecordingEntity,
    playback: PlaybackState?,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onUpload: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = entity.contactName.ifBlank { "Unknown" },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(entity.status)
            }

            Text(
                text = formatEpochMillis(entity.recordedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(formatDuration(entity.durationMs), style = MaterialTheme.typography.bodySmall)
                Text(formatSize(entity.sizeBytes), style = MaterialTheme.typography.bodySmall)
            }

            entity.s3Key?.let { key ->
                Text(
                    text = "S3: $key",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            entity.lastError?.let { error ->
                Text(
                    text = "Error: $error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))

            PlayerControls(playback = playback, onTogglePlay = onTogglePlay, onSeek = onSeek)

            UploadButton(
                status = entity.status,
                onUpload = onUpload,
            )
        }
    }
}

/**
 * Play/Pause button for every card; the card that is currently loaded also gets a seek bar
 * with elapsed / total time. [playback] is null when another (or no) recording is loaded.
 */
@Composable
private fun PlayerControls(
    playback: PlaybackState?,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
) {
    val isPlaying = playback?.isPlaying == true
    FilledTonalButton(onClick = onTogglePlay, modifier = Modifier.fillMaxWidth()) {
        if (!isPlaying) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            when {
                isPlaying -> "Pause"
                playback != null && playback.positionMs > 0 -> "Resume"
                else -> "Play"
            }
        )
    }

    playback?.error?.let { error ->
        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }

    if (playback != null && playback.error == null && playback.durationMs > 0) {
        // While dragging, show the thumb where the finger is; seek once on release.
        var dragPosition by remember { mutableStateOf<Float?>(null) }
        Slider(
            value = dragPosition ?: playback.positionMs.toFloat(),
            onValueChange = { dragPosition = it },
            onValueChangeFinished = {
                dragPosition?.let { onSeek(it.toInt()) }
                dragPosition = null
            },
            valueRange = 0f..playback.durationMs.toFloat(),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = dragPosition?.toLong() ?: playback.positionMs.toLong()
            Text(formatDuration(shown), style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(playback.durationMs.toLong()), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun UploadButton(
    status: RecordingStatus,
    onUpload: () -> Unit,
) {
    when (status) {
        RecordingStatus.UPLOADED -> {
            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Uploaded")
            }
        }
        RecordingStatus.UPLOADING -> {
            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Uploading…")
            }
        }
        RecordingStatus.COPIED, RecordingStatus.READY -> {
            Button(onClick = onUpload, modifier = Modifier.fillMaxWidth()) {
                Text("Send for Analysis")
            }
        }
        RecordingStatus.FAILED -> {
            Button(onClick = onUpload, modifier = Modifier.fillMaxWidth()) {
                Text("Retry Upload")
            }
        }
        RecordingStatus.DISCOVERED -> Unit
    }
}

@Composable
private fun StatusChip(status: RecordingStatus) {
    val label = status.name.lowercase().replaceFirstChar { it.uppercase() }
    val color = when (status) {
        RecordingStatus.COPIED     -> MaterialTheme.colorScheme.primaryContainer
        RecordingStatus.UPLOADING  -> MaterialTheme.colorScheme.tertiaryContainer
        RecordingStatus.UPLOADED   -> MaterialTheme.colorScheme.secondaryContainer
        RecordingStatus.READY      -> MaterialTheme.colorScheme.secondaryContainer
        RecordingStatus.FAILED     -> MaterialTheme.colorScheme.errorContainer
        RecordingStatus.DISCOVERED -> MaterialTheme.colorScheme.surfaceVariant
    }
    AssistChip(
        onClick = {},
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(containerColor = color),
    )
}

private fun formatEpochMillis(millis: Long): String {
    if (millis == 0L) return "Unknown date"
    return SimpleDateFormat("MMM dd, yyyy  HH:mm", Locale.getDefault()).format(Date(millis))
}

private fun formatDuration(ms: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024     -> "%.0f KB".format(bytes / 1_024.0)
    else               -> "$bytes B"
}
