package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

import kotlinx.coroutines.delay
import com.example.data.Caption
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun VideoPlayerView(
    uri: Uri,
    modifier: Modifier = Modifier,
    playWhenReady: Boolean = false,
    startTimeMs: Long = 0L,
    endTimeMs: Long = 0L,
    captions: List<Caption> = emptyList()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var currentPositionMs by remember { mutableStateOf(0L) }
    
    DisposableEffect(uri, startTimeMs, endTimeMs) {
        val player = ExoPlayer.Builder(context).build().apply {
            val clippingConfig = if (endTimeMs > 0) {
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startTimeMs)
                    .setEndPositionMs(endTimeMs)
                    .build()
            } else if (startTimeMs > 0) {
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startTimeMs)
                    .build()
            } else {
                MediaItem.ClippingConfiguration.UNSET
            }
            
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setClippingConfiguration(clippingConfig)
                .build()
                
            setMediaItem(mediaItem)
            repeatMode = if (endTimeMs > 0) ExoPlayer.REPEAT_MODE_ALL else ExoPlayer.REPEAT_MODE_OFF
            this.playWhenReady = playWhenReady
            prepare()
        }
        exoPlayer = player
        
        onDispose {
            player.release()
            exoPlayer = null
        }
    }
    
    LaunchedEffect(exoPlayer) {
        while (true) {
            val p = exoPlayer
            if (p != null && p.isPlaying) {
                // p.currentPosition is relative to the clipped media item (starts at 0)
                // However, we want it relative to the original video so we add startTimeMs
                currentPositionMs = p.currentPosition + startTimeMs
            } else if (p != null) {
                currentPositionMs = p.currentPosition + startTimeMs
            }
            delay(100)
        }
    }
    
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> exoPlayer?.pause()
                Lifecycle.Event.ON_RESUME -> if (playWhenReady) exoPlayer?.play()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize()
        )
        
        // Render Active Caption
        val activeCaption = captions.find { currentPositionMs in it.startTimeMs..it.endTimeMs }
        if (activeCaption != null && activeCaption.text.isNotBlank()) {
            Text(
                text = activeCaption.text,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center) // Typical for TikTok/Shorts style
                    .padding(horizontal = 32.dp)
                    .background(Color.Black.copy(alpha = 0.5f), shape = MaterialTheme.shapes.small)
                    .padding(8.dp)
            )
        }
    }
}
