package com.example.ui.export

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Clip
import com.example.data.ProjectEntity
import com.example.video.VideoProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

class ExportViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    private val videoProcessor = VideoProcessor(application)
    
    private val _project = MutableStateFlow<ProjectEntity?>(null)
    private val _clip = MutableStateFlow<Clip?>(null)
    
    private val _exportStatus = MutableStateFlow("IDLE")
    val exportStatus = _exportStatus.asStateFlow()
    
    private val _exportProgress = MutableStateFlow(0f)
    val exportProgress = _exportProgress.asStateFlow()
    
    private val _exportedUri = MutableStateFlow<Uri?>(null)
    val exportedUri = _exportedUri.asStateFlow()

    fun load(projectId: String, clipId: String) {
        viewModelScope.launch {
            val p = db.projectDao().getProjectByIdSync(projectId)
            if (p != null) {
                _project.value = p
                _clip.value = p.clips.find { it.id == clipId }
            }
        }
    }
    
    fun exportClip(aspectRatio: String, burnCaptions: Boolean) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        _exportStatus.value = "EXPORTING"
        
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val cacheDir = context.cacheDir
                val tempOutputFile = File(cacheDir, "temp_export_${System.currentTimeMillis()}.mp4")
                
                val captionsToBurn = if (burnCaptions) {
                    c.captions.mapNotNull { caption -> 
                        val adjustedStart = caption.startTimeMs - c.startTimeMs
                        val adjustedEnd = caption.endTimeMs - c.startTimeMs
                        
                        // If the caption ends before the clip starts, or starts after the clip ends, skip it
                        if (adjustedEnd <= 0 || adjustedStart >= (c.endTimeMs - c.startTimeMs)) {
                            null
                        } else {
                            caption.copy(
                                startTimeMs = maxOf(0L, adjustedStart),
                                endTimeMs = minOf(c.endTimeMs - c.startTimeMs, adjustedEnd)
                            )
                        }
                    }
                } else null

                val resultFile = videoProcessor.processVideo(
                    inputUri = Uri.parse(p.videoUri),
                    outputFile = tempOutputFile,
                    startTimeMs = c.startTimeMs,
                    endTimeMs = c.endTimeMs,
                    captions = captionsToBurn,
                    aspectRatio = aspectRatio,
                    onProgress = {
                        _exportProgress.value = it / 100f
                    }
                )
                
                if (!resultFile.exists() || resultFile.length() == 0L) {
                    _exportStatus.value = "ERROR: Failed to generate video."
                    return@launch
                }
                
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "ViralClip_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ViralClipsAI")
                }
                
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { outStream ->
                        FileInputStream(resultFile).use { inStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                    _exportedUri.value = uri
                    _exportStatus.value = "SUCCESS"
                } else {
                    _exportStatus.value = "ERROR: MediaStore returned null URI"
                }
                
                resultFile.delete()
                
            } catch (e: Exception) {
                e.printStackTrace()
                _exportStatus.value = "ERROR: ${e.message}"
            }
        }
    }
}
