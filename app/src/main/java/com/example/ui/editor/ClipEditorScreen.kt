package com.example.ui.editor

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.VideoPlayerView

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import com.example.data.Caption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipEditorScreen(
    projectId: String,
    clipId: String,
    onNavigateBack: () -> Unit,
    onNavigateToExport: (String, String) -> Unit,
    viewModel: ClipEditorViewModel = viewModel()
) {
    LaunchedEffect(projectId, clipId) {
        viewModel.load(projectId, clipId)
    }
    
    val project by viewModel.project.collectAsState()
    val clip by viewModel.clip.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Clip") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { onNavigateToExport(projectId, clipId) }) {
                        Icon(Icons.Default.Check, contentDescription = "Export")
                    }
                }
            )
        }
    ) { padding ->
        val p = project ?: return@Scaffold
        val c = clip ?: return@Scaffold
        
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .padding(8.dp)
            ) {
                VideoPlayerView(
                    uri = Uri.parse(p.videoUri),
                    startTimeMs = c.startTimeMs,
                    endTimeMs = c.endTimeMs,
                    captions = c.captions,
                    playWhenReady = true
                )
            }
            
            Column(modifier = Modifier.padding(16.dp)) {
                Text(c.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                
                var localStart by remember(c.startTimeMs) { mutableStateOf(c.startTimeMs / 1000f) }
                var localEnd by remember(c.endTimeMs) { mutableStateOf(c.endTimeMs / 1000f) }
                val maxVideoEnd = if (p.durationMs > 0) p.durationMs / 1000f else 3600f
                
                Text("Start Time (sec): ${"%.1f".format(localStart)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = localStart,
                    onValueChange = { localStart = it },
                    onValueChangeFinished = { viewModel.updateClipTimestamps((localStart * 1000).toLong(), c.endTimeMs) },
                    valueRange = 0f..localEnd.coerceAtLeast(1f)
                )
                
                Text("End Time (sec): ${"%.1f".format(localEnd)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = localEnd,
                    onValueChange = { localEnd = it },
                    onValueChangeFinished = { viewModel.updateClipTimestamps(c.startTimeMs, (localEnd * 1000).toLong()) },
                    valueRange = localStart..maxVideoEnd
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Captions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { 
                        viewModel.addCaption(c.startTimeMs, c.endTimeMs, "New Caption")
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Add")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Caption")
                    }
                }
                
                c.captions.forEach { caption ->
                    CaptionEditorItem(
                        caption = caption,
                        clipStartTimeMs = c.startTimeMs,
                        clipEndTimeMs = c.endTimeMs,
                        onUpdateText = { viewModel.updateCaption(caption.id, it) },
                        onUpdateTimestamps = { s, e -> viewModel.updateCaptionTimestamps(caption.id, s, e) },
                        onDelete = { viewModel.deleteCaption(caption.id) }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { onNavigateToExport(projectId, clipId) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Proceed to Export")
                }
            }
        }
    }
}

@Composable
fun CaptionEditorItem(
    caption: Caption,
    clipStartTimeMs: Long,
    clipEndTimeMs: Long,
    onUpdateText: (String) -> Unit,
    onUpdateTimestamps: (Long, Long) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Caption", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
            
            var text by remember(caption.text) { mutableStateOf(caption.text) }
            OutlinedTextField(
                value = text,
                onValueChange = { 
                    text = it
                    onUpdateText(it)
                },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            var capStart by remember(caption.startTimeMs) { mutableStateOf(caption.startTimeMs / 1000f) }
            var capEnd by remember(caption.endTimeMs) { mutableStateOf(caption.endTimeMs / 1000f) }
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Start: ${"%.1f".format(capStart)}s", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = capStart,
                        onValueChange = { capStart = it },
                        onValueChangeFinished = { onUpdateTimestamps((capStart * 1000).toLong(), caption.endTimeMs) },
                        valueRange = (clipStartTimeMs / 1000f)..(capEnd - 0.1f).coerceAtLeast(clipStartTimeMs / 1000f)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("End: ${"%.1f".format(capEnd)}s", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = capEnd,
                        onValueChange = { capEnd = it },
                        onValueChangeFinished = { onUpdateTimestamps(caption.startTimeMs, (capEnd * 1000).toLong()) },
                        valueRange = (capStart + 0.1f)..(clipEndTimeMs / 1000f)
                    )
                }
            }
        }
    }
}
