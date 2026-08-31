package com.example.ui.export

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    projectId: String,
    clipId: String,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    viewModel: ExportViewModel = viewModel()
) {
    LaunchedEffect(projectId, clipId) {
        viewModel.load(projectId, clipId)
    }

    val exportStatus by viewModel.exportStatus.collectAsState()
    val exportedUri by viewModel.exportedUri.collectAsState()
    val context = LocalContext.current
    
    var selectedAspectRatio by remember { mutableStateOf("Original") }
    var burnCaptions by remember { mutableStateOf(true) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Export Video") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            
            if (exportStatus == "IDLE" || exportStatus.startsWith("ERROR")) {
                Text("Select Aspect Ratio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Original", "9:16", "16:9", "1:1").forEach { ratio ->
                        FilterChip(
                            selected = selectedAspectRatio == ratio,
                            onClick = { selectedAspectRatio = ratio },
                            label = { Text(ratio) }
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = burnCaptions, onCheckedChange = { burnCaptions = it })
                    Text("Burn Auto Captions into Video")
                }
                
                if (exportStatus.startsWith("ERROR")) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(exportStatus, color = MaterialTheme.colorScheme.error)
                }
                
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = { viewModel.exportClip(selectedAspectRatio, burnCaptions) },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Text("Export MP4 to Gallery")
                }
            } else if (exportStatus == "EXPORTING") {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text("Trimming and processing video...", style = MaterialTheme.typography.bodyLarge)
                Text("Please do not close the app.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (exportStatus == "SUCCESS") {
                Text("Export Successful!", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text("Video saved to Movies/ViralClipsAI")
                
                Spacer(modifier = Modifier.height(32.dp))
                
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, exportedUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Video"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Video")
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onNavigateHome, modifier = Modifier.fillMaxWidth()) {
                    Text("Return to Home")
                }
            }
        }
    }
}
