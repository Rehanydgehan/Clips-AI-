package com.example.ui.home

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ProjectEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import android.content.Intent

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    
    val projects: StateFlow<List<ProjectEntity>> = db.projectDao().getAllProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        
    fun createProjectFromVideo(uri: Uri, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val contentResolver = getApplication<Application>().contentResolver
            
            try {
                contentResolver.takePersistableUriPermission(
                    uri, 
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Ignore if not permitted
            }
            
            var filename = "Unknown Video"
            var fileSize = 0L
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) filename = cursor.getString(nameIndex)
                    
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex != -1) fileSize = cursor.getLong(sizeIndex)
                }
            }
            
            var durationMs = 0L
            var resolution = ""
            try {
                val retriever = android.media.MediaMetadataRetriever()
                retriever.setDataSource(getApplication(), uri)
                durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                val rotation = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (width != null && height != null) {
                    resolution = if (rotation == 90 || rotation == 270) {
                        "${height}x${width}"
                    } else {
                        "${width}x${height}"
                    }
                }
                retriever.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            val projectId = UUID.randomUUID().toString()
            val project = ProjectEntity(
                id = projectId,
                title = filename,
                videoUri = uri.toString(),
                filename = filename,
                durationMs = durationMs,
                fileSize = fileSize,
                resolution = resolution,
                createdAt = System.currentTimeMillis(),
                status = "IDLE"
            )
            
            db.projectDao().insertProject(project)
            onCreated(projectId)
        }
    }
    
    fun deleteProject(id: String) {
        viewModelScope.launch {
            db.projectDao().deleteProjectById(id)
        }
    }
}
