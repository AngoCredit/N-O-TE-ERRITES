// NTE_EMOJI_SOUND_155 — short, local, non-looping game sound effects.
// No audio focus requests or changes to microphone, Bluetooth or WebRTC routing.
package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.media.MediaPlayer
import com.example.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal val LocalEmojiSound = staticCompositionLocalOf<EmojiSoundPlayer?> { null }

/** A generation is invalidated when muted, paused, or disposed; an old effect cannot resume audio. */
internal class EmojiSoundPlayer {
    private var pool: SoundPool? = null
    private var context: Context? = null
    private var capture: MediaPlayer? = null
    private var captureDone: CompletableDeferred<Unit>? = null
    private val samples = mutableMapOf<Int, Int>()
    private val loadedSamples = mutableSetOf<Int>()
    private val streams = mutableSetOf<Int>()
    private var enabled = false
    private var foreground = false
    private var generation = 0L

    @Synchronized
    fun open(context: Context) {
        if (pool != null) return
        this.context = context.applicationContext
        try {
            val p = SoundPool.Builder().setMaxStreams(1)
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .build()
            pool = p
            p.setOnLoadCompleteListener { sender, sampleId, status ->
                synchronized(this) {
                    if (sender === pool && status == 0) loadedSamples.add(sampleId)
                }
            }
            for (clip in ReactionKind.entries.flatMap { emojiClips(it) }.distinctBy { it.audioId }) {
                val sampleId = p.load(context.applicationContext, clip.audioId, 1)
                if (sampleId != 0) samples[clip.audioId] = sampleId
            }
        } catch (_: RuntimeException) {
            close()
        }
    }

    @Synchronized
    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        if (!value) invalidate()
    }

    @Synchronized
    fun setForeground(value: Boolean) {
        if (foreground == value) return
        foreground = value
        if (!value) invalidate()
    }

    private fun stopCapture() {
        capture?.let { runCatching { it.release() } }
        capture = null
        captureDone?.complete(Unit)
        captureDone = null
    }

    private fun invalidate() {
        generation++
        stopCapture()
        val p = pool
        streams.forEach { stream -> runCatching { p?.stop(stream) } }
        streams.clear()
    }

    @Synchronized
    fun permit(): Long? = generation.takeIf { enabled && foreground && pool != null }

    @Synchronized
    private fun valid(token: Long): Boolean =
        token == generation && enabled && foreground && pool != null

    @Synchronized
    private fun isLoaded(audioId: Int): Boolean = samples[audioId]?.let { it in loadedSamples } == true

    /** Preloaded in the lobby; wait briefly if the user enters a game before decoding completes. */
    suspend fun awaitReady(clips: List<EmojiClip>, token: Long): Boolean {
        return withTimeoutOrNull(350L) {
            while (valid(token)) {
                if (clips.all { isLoaded(it.audioId) }) return@withTimeoutOrNull true
                delay(15L)
            }
            false
        } == true && valid(token)
    }

    // MediaPlayer provides the actual end of the existing capture clip rather
    // than a guessed delay. Muting/backgrounding releases it immediately.
    suspend fun playCaptureAndWait(token: Long) {
        val done = CompletableDeferred<Unit>()
        val player = synchronized(this) {
            if (!valid(token)) return
            val ctx = context ?: return
            stopCapture()
            streams.forEach { runCatching { pool?.stop(it) } }
            streams.clear()
            try {
                val mp = MediaPlayer.create(ctx, R.raw.sfx_capture) ?: return
                capture = mp
                captureDone = done
                mp.setOnCompletionListener { done.complete(Unit) }
                mp.setOnErrorListener { _, _, _ -> done.complete(Unit); true }
                mp.start()
                mp
            } catch (_: RuntimeException) {
                stopCapture()
                return
            }
        }
        try {
            withTimeoutOrNull(15000L) { done.await() }
        } finally {
            synchronized(this) {
                if (capture === player) stopCapture()
            }
        }
    }

    @Synchronized
    fun play(clip: EmojiClip, token: Long): Int? {
        if (!valid(token)) return null
        val sampleId = samples[clip.audioId]?.takeIf { it in loadedSamples } ?: return null
        val p = pool ?: return null
        // Exactly one reaction sound at a time, even during a screen transition.
        stopCapture()
        streams.forEach { runCatching { p.stop(it) } }
        streams.clear()
        return try {
            val stream = p.play(sampleId, .30f, .30f, 1, 0, 1f)
            if (stream == 0) null else stream.also { streams.add(it) }
        } catch (_: RuntimeException) {
            null
        }
    }

    @Synchronized
    fun stop(stream: Int?) {
        if (stream != null && streams.remove(stream)) runCatching { pool?.stop(stream) }
    }

    @Synchronized
    fun close() {
        invalidate()
        val p = pool
        pool = null
        context = null
        loadedSamples.clear()
        samples.clear()
        runCatching { p?.setOnLoadCompleteListener(null) }
        runCatching { p?.release() }
    }
}

@Composable
internal fun EmojiSoundHost(enabled: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(context) { EmojiSoundPlayer() }
    DisposableEffect(player, lifecycle) {
        player.open(context)
        player.setForeground(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> player.setForeground(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY ->
                    player.setForeground(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.setForeground(false)
            player.close()
        }
    }
    SideEffect { player.setEnabled(enabled) }
    CompositionLocalProvider(LocalEmojiSound provides player, content = content)
}
