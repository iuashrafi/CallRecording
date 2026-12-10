package com.example.myfirstapp.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val watermark by viewModel.watermark.collectAsStateWithLifecycle()
    val rawCount by viewModel.rawCount.collectAsStateWithLifecycle()
    val workInfos by viewModel.recentWorkInfos.collectAsStateWithLifecycle()
    val profileCounts by viewModel.profileCounts.collectAsStateWithLifecycle()
    val candidateFolders by viewModel.candidateFolders.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DiagCard(title = "Device") {
                DiagRow("Manufacturer", viewModel.deviceManufacturer)
                DiagRow("Model", viewModel.deviceModel)
                DiagRow("API Level", viewModel.apiLevel.toString())
            }

            DiagCard(title = "Known recorder folders (all-time files)") {
                val counts = profileCounts
                if (counts == null) {
                    DiagRow("Scanning", "Loading…")
                } else {
                    counts.forEach { (name, count) -> DiagRow(name, count.toString()) }
                    DiagRow("Total", rawCount.toString())
                }
            }

            DiagCard(title = "Other folders that look like call recordings") {
                val folders = candidateFolders
                when {
                    folders == null -> DiagRow("Scanning", "Loading…")
                    folders.isEmpty() -> Text(
                        "None found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> folders.forEach { f ->
                        DiagRow(f.folder, "${f.count} files (${f.recorderFiles} rec.)")
                    }
                }
            }

            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(viewModel.buildReport())) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Copy report")
            }

            DiagCard(title = "Sync") {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                DiagRow("Installed (scan starts here)", sdf.format(Date(viewModel.installEpochSeconds * 1000L)))
                val watermarkText = if (watermark == 0L) {
                    "Not set (next scan starts at install time)"
                } else {
                    "${sdf.format(Date(watermark * 1000L))} (epoch $watermark)"
                }
                DiagRow("Watermark", watermarkText)
            }

            Button(
                onClick = { viewModel.forceFullRescan() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Text("Rescan since install", color = MaterialTheme.colorScheme.onErrorContainer)
            }

            DiagCard(title = "WorkManager History (last ${workInfos.size})") {
                if (workInfos.isEmpty()) {
                    Text(
                        "No tasks recorded yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    workInfos.forEach { info ->
                        DiagRow(
                            label = info.state.name,
                            value = info.id.toString().take(8) + "…",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(0.55f),
        )
    }
}
