package com.example.ui.screens

import android.net.Uri
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.BrassGold
import kotlinx.coroutines.delay

@Composable
fun PromoVideoScreen(
    onPromoCompleted: () -> Unit
) {
    // Block system back navigation: promo has no close/skip option.
    BackHandler(enabled = true) {}

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCompleted by rememberUpdatedState(onPromoCompleted)

    var isPrepared by remember { mutableStateOf(false) }
    var hasCompleted by remember { mutableStateOf(false) }
    var pausedPositionMs by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }

    val videoView = remember(context) {
        VideoView(context).apply {
            setMediaController(null)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
            setVideoURI(Uri.parse("android.resource://${context.packageName}/${R.raw.promo_nao_te_errites}"))
        }
    }

    fun finishOnce() {
        if (!hasCompleted) {
            hasCompleted = true
            currentOnCompleted()
        }
    }

    DisposableEffect(videoView) {
        videoView.setOnPreparedListener { mediaPlayer ->
            mediaPlayer.isLooping = false
            isPrepared = true
            if (pausedPositionMs > 0) {
                videoView.seekTo(pausedPositionMs)
            }
            videoView.start()
        }
        videoView.setOnCompletionListener {
            progress = 1f
            finishOnce()
        }
        videoView.setOnErrorListener { _, what, extra ->
            Log.w("PromoVideoScreen", "Promo playback error ($what, $extra); advancing to lobby")
            finishOnce()
            true
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (videoView.isPlaying) {
                        pausedPositionMs = videoView.currentPosition
                        videoView.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isPrepared && !hasCompleted && !videoView.isPlaying) {
                        if (pausedPositionMs > 0) {
                            videoView.seekTo(pausedPositionMs)
                        }
                        videoView.start()
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    videoView.stopPlayback()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoView.stopPlayback()
        }
    }

    LaunchedEffect(isPrepared, hasCompleted) {
        while (isPrepared && !hasCompleted) {
            val duration = videoView.duration
            val position = videoView.currentPosition
            if (duration > 0) {
                progress = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            }
            delay(150L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("promo_video_screen"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    (videoView.parent as? ViewGroup)?.removeView(videoView)
                    addView(videoView)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isPrepared) {
            CircularProgressIndicator(color = BrassGold)
        }

        LinearProgressIndicator(
            progress = { progress },
            color = BrassGold,
            trackColor = Color.White.copy(alpha = 0.2f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(3.dp)
        )
    }
}
