package com.example.video

import android.content.Context
import android.net.Uri
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.data.Caption
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import android.graphics.Color
import androidx.media3.common.Effect
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation

class VideoProcessor(private val context: Context) {

    suspend fun compressForAi(
        inputUri: Uri,
        outputFile: File,
        onProgress: (Int) -> Unit
    ): File = suspendCancellableCoroutine { continuation ->
        val mediaItem = MediaItem.Builder().setUri(inputUri).build()

        // Downscale to 360p to make AI upload and processing extremely fast
        val effectsList = mutableListOf<Effect>(
            Presentation.createForHeight(360)
        )

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), ImmutableList.copyOf(effectsList)))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    continuation.resume(outputFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    continuation.resumeWithException(exportException)
                }
            })
            .build()
            
        transformer.start(editedMediaItem, outputFile.absolutePath)
        
        continuation.invokeOnCancellation {
            transformer.cancel()
        }
    }

    suspend fun processVideo(
        inputUri: Uri,
        outputFile: File,
        startTimeMs: Long,
        endTimeMs: Long,
        captions: List<Caption>?,
        aspectRatio: String, // "Original", "9:16", "16:9", "1:1"
        onProgress: (Int) -> Unit
    ): File = suspendCancellableCoroutine { continuation ->
        
        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startTimeMs)
            .setEndPositionMs(endTimeMs)
            .build()
            
        val mediaItem = MediaItem.Builder()
            .setUri(inputUri)
            .setClippingConfiguration(clippingConfig)
            .build()

        val effectsList = mutableListOf<Effect>()
        
        // Cap export resolution to 720p for much faster processing speeds on mobile hardware
        effectsList.add(Presentation.createForHeight(720))
        
        // Handle Aspect Ratio
        if (aspectRatio != "Original") {
            val ratio = when (aspectRatio) {
                "9:16" -> 9f / 16f
                "16:9" -> 16f / 9f
                "1:1" -> 1f
                else -> -1f
            }
            if (ratio > 0) {
                // Presentation effect can crop/pad to a specific aspect ratio
                effectsList.add(Presentation.createForAspectRatio(ratio, Presentation.LAYOUT_SCALE_TO_FIT))
            }
        }

        // Handle Captions Burn-in
        if (!captions.isNullOrEmpty()) {
            val textOverlay = object : TextOverlay() {
                override fun getText(presentationTimeUs: Long): SpannableString {
                    val presentationTimeMs = presentationTimeUs / 1000
                    // The presentation time here is relative to the cropped media item (starts at 0)
                    // But our captions might have timestamps relative to the original video?
                    // The prompt: "When a video clip is trimmed, automatically convert original caption timestamps to the new clip timeline."
                    // So we assume the `captions` passed here already have their timestamps adjusted to start from 0 for this clip.
                    
                    val currentCaption = captions.find { 
                        presentationTimeMs in it.startTimeMs..it.endTimeMs 
                    }
                    
                    if (currentCaption != null && currentCaption.text.isNotBlank()) {
                        val builder = SpannableStringBuilder(currentCaption.text)
                        // Simple styling
                        builder.setSpan(ForegroundColorSpan(Color.WHITE), 0, builder.length, 0)
                        builder.setSpan(BackgroundColorSpan(Color.parseColor("#80000000")), 0, builder.length, 0)
                        builder.setSpan(AbsoluteSizeSpan(60), 0, builder.length, 0)
                        return SpannableString(builder)
                    }
                    return SpannableString("")
                }
            }
            
            val overlaySettings = OverlaySettings.Builder()
                .setAlphaScale(1f)
                .build()
                
            val overlayEffect = OverlayEffect(ImmutableList.of(textOverlay))
            effectsList.add(overlayEffect)
        }

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), ImmutableList.copyOf(effectsList)))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    continuation.resume(outputFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    continuation.resumeWithException(exportException)
                }
            })
            .build()
            
        transformer.start(editedMediaItem, outputFile.absolutePath)
        
        continuation.invokeOnCancellation {
            transformer.cancel()
        }
    }
}
