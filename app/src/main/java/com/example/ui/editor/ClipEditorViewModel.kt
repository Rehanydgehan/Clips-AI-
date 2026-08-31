package com.example.ui.editor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Clip
import com.example.data.ProjectEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ClipEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    
    private val _project = MutableStateFlow<ProjectEntity?>(null)
    val project: StateFlow<ProjectEntity?> = _project.asStateFlow()
    
    private val _clip = MutableStateFlow<Clip?>(null)
    val clip: StateFlow<Clip?> = _clip.asStateFlow()

    fun load(projectId: String, clipId: String) {
        viewModelScope.launch {
            db.projectDao().getProjectById(projectId).collect { p ->
                _project.value = p
                if (p != null) {
                    _clip.value = p.clips.find { it.id == clipId }
                }
            }
        }
    }
    
    fun updateClipTimestamps(startMs: Long, endMs: Long) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        val updatedClip = c.copy(startTimeMs = startMs, endTimeMs = endMs)
        val updatedClips = p.clips.map { if (it.id == c.id) updatedClip else it }
        val updatedProject = p.copy(clips = updatedClips)
        
        viewModelScope.launch {
            db.projectDao().insertProject(updatedProject)
        }
    }
    
    fun addCaption(startMs: Long, endMs: Long, text: String) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        val newCaption = com.example.data.Caption(
            id = java.util.UUID.randomUUID().toString(),
            startTimeMs = startMs,
            endTimeMs = endMs,
            text = text
        )
        val updatedCaptions = c.captions + newCaption
        val updatedClip = c.copy(captions = updatedCaptions)
        val updatedClips = p.clips.map { if (it.id == c.id) updatedClip else it }
        val updatedProject = p.copy(clips = updatedClips)
        
        viewModelScope.launch {
            db.projectDao().insertProject(updatedProject)
        }
    }

    fun deleteCaption(captionId: String) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        val updatedCaptions = c.captions.filter { it.id != captionId }
        val updatedClip = c.copy(captions = updatedCaptions)
        val updatedClips = p.clips.map { if (it.id == c.id) updatedClip else it }
        val updatedProject = p.copy(clips = updatedClips)
        
        viewModelScope.launch {
            db.projectDao().insertProject(updatedProject)
        }
    }

    fun updateCaptionTimestamps(captionId: String, startMs: Long, endMs: Long) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        val updatedCaptions = c.captions.map { if (it.id == captionId) it.copy(startTimeMs = startMs, endTimeMs = endMs) else it }
        val updatedClip = c.copy(captions = updatedCaptions)
        val updatedClips = p.clips.map { if (it.id == c.id) updatedClip else it }
        val updatedProject = p.copy(clips = updatedClips)
        
        viewModelScope.launch {
            db.projectDao().insertProject(updatedProject)
        }
    }

    fun updateCaption(captionId: String, newText: String) {
        val p = _project.value ?: return
        val c = _clip.value ?: return
        
        val updatedCaptions = c.captions.map { if (it.id == captionId) it.copy(text = newText) else it }
        val updatedClip = c.copy(captions = updatedCaptions)
        val updatedClips = p.clips.map { if (it.id == c.id) updatedClip else it }
        val updatedProject = p.copy(clips = updatedClips)
        
        viewModelScope.launch {
            db.projectDao().insertProject(updatedProject)
        }
    }
}
