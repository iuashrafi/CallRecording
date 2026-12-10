package com.example.myfirstapp.ui.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.example.myfirstapp.MainActivity
import com.example.myfirstapp.core.ShareImporter
import com.example.myfirstapp.ui.theme.MyFirstAppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receives audio shared from another app (e.g. a call recording shared from the Google Phone
 * app's call details) and imports it. Imports run while this activity is open because the
 * read grant on the shared URIs only lasts for the lifetime of the receiving activity.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject lateinit var importer: ShareImporter

    private val results = mutableStateOf<List<ShareImporter.Result>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyFirstAppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ShareResultScreen(
                        results = results.value,
                        onDone = { finish() },
                        onOpenApp = {
                            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        },
                    )
                }
            }
        }
        if (savedInstanceState == null) {
            val uris = sharedUris(intent)
            lifecycleScope.launch {
                results.value = uris.map { importer.import(it) }
            }
        }
    }

    private fun sharedUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND ->
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }.ifEmpty {
        // Some apps only put the file in ClipData.
        intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty()
    }
}

@Composable
private fun ShareResultScreen(
    results: List<ShareImporter.Result>?,
    onDone: () -> Unit,
    onOpenApp: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (results == null) {
            CircularProgressIndicator()
            Text("Importing recording…", style = MaterialTheme.typography.titleMedium)
            return@Column
        }

        val imported = results.count { it.outcome == ShareImporter.Outcome.IMPORTED }
        val duplicates = results.count { it.outcome == ShareImporter.Outcome.DUPLICATE }
        val title = when {
            results.isEmpty() -> "Nothing to import"
            imported > 0 -> if (imported == 1) "Recording imported" else "$imported recordings imported"
            duplicates == results.size -> "Already imported"
            else -> "Import failed"
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)

        results.forEach { r ->
            val status = when (r.outcome) {
                ShareImporter.Outcome.IMPORTED -> "Imported"
                ShareImporter.Outcome.DUPLICATE -> "Already in the app"
                ShareImporter.Outcome.FAILED -> "Failed: ${r.error}"
            }
            Text("${r.displayName}\n$status", style = MaterialTheme.typography.bodyMedium)
        }

        Button(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) { Text("Open recordings") }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}
