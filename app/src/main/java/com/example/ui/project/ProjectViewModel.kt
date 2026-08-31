package com.example.ui.project

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ViralClipsAiService
import com.example.data.AppDatabase
import com.example.data.Caption
import com.example.data.Clip
import com.example.data.ProjectEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

class ProjectViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    private val aiService = ViralClipsAiService()
    
    private val _project = MutableStateFlow<ProjectEntity?>(null)
    val project: StateFlow<ProjectEntity?> = _project.asStateFlow()
    
    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun loadProject(id: String) {
        viewModelScope.launch {
            db.projectDao().getProjectById(id).collect {
                _project.value = it
            }
        }
    }
    
    fun dismissError() {
        _errorMessage.value = null
    }

    fun analyzeVideo() {
        val currentProject = _project.value ?: return
        viewModelScope.launch {
            try {
                val analyzingProject = currentProject.copy(status = "ANALYZING_VIDEO")
                db.projectDao().insertProject(analyzingProject)
                
                val uri = Uri.parse(currentProject.videoUri)
                
                val contentResolver = getApplication<Application>().contentResolver
                val mimeType = contentResolver.getType(uri) ?: "video/mp4"
                
                _statusMessage.value = "Compressing video for faster AI processing..."
                val videoProcessor = com.example.video.VideoProcessor(getApplication())
                val tempFile = java.io.File(getApplication<Application>().cacheDir, "temp_ai_${System.currentTimeMillis()}.mp4")
                
                // Compress video to 360p before uploading to Gemini
                val compressedFile = videoProcessor.compressForAi(uri, tempFile) { progress ->
                    // Optional progress tracking
                }
                
                val compressedUri = android.net.Uri.fromFile(compressedFile)

                val jsonResponse = aiService.analyzeVideo(getApplication(), compressedUri, "video/mp4") { progress ->
                    _statusMessage.value = progress
                }
                
                // Cleanup temp compressed file
                if (compressedFile.exists()) {
                    compressedFile.delete()
                }
                
                _statusMessage.value = "Parsing AI response..."
                
                // Remove potential markdown code block backticks from the json response
                var cleanJson = jsonResponse.trim()
                if (cleanJson.startsWith("```json")) {
                    cleanJson = cleanJson.removePrefix("```json").removeSuffix("```").trim()
                } else if (cleanJson.startsWith("```")) {
                    cleanJson = cleanJson.removePrefix("```").removeSuffix("```").trim()
                }
                
                val json = Json { ignoreUnknownKeys = true }
                val rootObj = json.parseToJsonElement(cleanJson).jsonObject
                
                val clipsArray = rootObj["clips"]?.jsonArray
                val newClips = mutableListOf<Clip>()
                
                clipsArray?.forEach { element ->
                    val clipObj = element.jsonObject
                    var startMs = ((clipObj["startTime"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 1000).toLong()
                    var endMs = ((clipObj["endTime"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 1000).toLong()
                    
                    if (startMs < 0) startMs = 0
                    if (endMs <= startMs) endMs = startMs + 5000L // Ensure valid duration
                    if (currentProject.durationMs > 0) {
                        if (endMs > currentProject.durationMs) endMs = currentProject.durationMs
                        if (startMs >= currentProject.durationMs) startMs = 0
                    }
                    
                    val title = clipObj["title"]?.jsonPrimitive?.content ?: "Viral Clip"
                    val description = clipObj["description"]?.jsonPrimitive?.content ?: ""
                    var viralScore = clipObj["viralScore"]?.jsonPrimitive?.intOrNull ?: 50
                    if (viralScore < 0) viralScore = 0
                    if (viralScore > 100) viralScore = 100
                    
                    val reason = clipObj["reason"]?.jsonPrimitive?.content ?: ""
                    val hook = clipObj["hook"]?.jsonPrimitive?.content ?: ""
                    
                    val hashtagsArray = clipObj["hashtags"]?.jsonArray
                    val hashtags = hashtagsArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
                    
                    val sampleCaption = Caption(
                        id = UUID.randomUUID().toString(),
                        startTimeMs = startMs,
                        endTimeMs = endMs,
                        text = "Auto-caption for $title"
                    )
                    
                    newClips.add(
                        Clip(
                            id = UUID.randomUUID().toString(),
                            startTimeMs = startMs,
                            endTimeMs = endMs,
                            title = title,
                            description = description,
                            viralScore = viralScore,
                            reason = reason,
                            hook = hook,
                            hashtags = hashtags,
                            captions = listOf(sampleCaption)
                        )
                    )
                }
                
                val completedProject = currentProject.copy(
                    status = "COMPLETED",
                    rawAiAnalysisJson = cleanJson,
                    clips = newClips.sortedByDescending { it.viralScore }
                )
                db.projectDao().insertProject(completedProject)
                
                _statusMessage.value = ""

            } catch (e: Exception) {
                e.printStackTrace()
                _errorMessage.value = "AI Analysis Failed: ${e.message}"
                db.projectDao().insertProject(currentProject.copy(status = "ERROR"))
                _statusMessage.value = ""
            }
        }
    }
}
