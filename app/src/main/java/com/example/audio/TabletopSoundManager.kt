package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class TabletopSoundManager(context: Context? = null) {
    private val appContext = context?.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val soundPool: SoundPool?
    private var captureSoundId: Int = 0
    private var finalStretchPlayer: MediaPlayer? = null

    @Volatile
    private var captureLoaded: Boolean = false

    @Volatile
    private var finalStretchWanted: Boolean = false

    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            mainHandler.post { syncFinalStretchOnMain() }
        }

    init {
        if (appContext != null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build().apply {
                    setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0 && sampleId == captureSoundId) {
                            captureLoaded = true
                        }
                    }
                }
            soundPool = pool
            captureSoundId = runCatching {
                pool.load(appContext, R.raw.sfx_capture, 1)
            }.getOrDefault(0)
        } else {
            soundPool = null
        }
    }

    fun updateFinalStretchTension(active: Boolean) {
        if (finalStretchWanted == active) return
        finalStretchWanted = active
        mainHandler.post { syncFinalStretchOnMain() }
    }

    private fun syncFinalStretchOnMain() {
        val shouldPlay = enabled && finalStretchWanted && appContext != null
        if (shouldPlay) {
            if (finalStretchPlayer == null) {
                runCatching {
                    MediaPlayer.create(appContext, R.raw.sfx_final_stretch)?.apply {
                        isLooping = true
                        setVolume(0.75f, 0.75f)
                        setOnErrorListener { mp, _, _ ->
                            runCatching { mp.release() }
                            if (finalStretchPlayer === mp) finalStretchPlayer = null
                            true
                        }
                        start()
                        finalStretchPlayer = this
                    }
                }
            }
        } else {
            finalStretchPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
                finalStretchPlayer = null
            }
        }
    }

    fun playDiceRoll() {
        if (!enabled) return
        playToneBurst(freqHz = 320.0, durationMs = 45, gain = 0.25)
    }

    fun playPawnHop(stepIndex: Int = 0) {
        if (!enabled) return
        val baseFreq = 460.0 + (stepIndex.coerceAtMost(6) * 35.0)
        playToneBurst(freqHz = baseFreq, durationMs = 42, gain = 0.28)
    }

    fun playCapture() {
        if (!enabled) return
        val pool = soundPool
        if (pool != null && captureSoundId != 0 && captureLoaded) {
            val streamId = pool.play(captureSoundId, 1f, 1f, 1, 0, 1f)
            if (streamId != 0) return
        }
        val ctx = appContext
        if (ctx != null) {
            mainHandler.post {
                runCatching {
                    MediaPlayer.create(ctx, R.raw.sfx_capture)?.apply {
                        setOnCompletionListener { mp -> mp.release() }
                        setOnErrorListener { mp, _, _ ->
                            mp.release()
                            true
                        }
                        start()
                    }
                }
            }
            return
        }
        scope.launch {
            playToneSync(freqHz = 520.0, durationMs = 70, gain = 0.35)
            playToneSync(freqHz = 280.0, durationMs = 130, gain = 0.38)
        }
    }

    fun playGoalReached() {
        if (!enabled) return
        scope.launch {
            playToneSync(freqHz = 523.25, durationMs = 75, gain = 0.32)
            playToneSync(freqHz = 659.25, durationMs = 75, gain = 0.32)
            playToneSync(freqHz = 783.99, durationMs = 140, gain = 0.35)
        }
    }

    fun playVictory() {
        if (!enabled) return
        scope.launch {
            listOf(523.25, 659.25, 783.99, 1046.5).forEachIndexed { idx, freq ->
                playToneSync(freqHz = freq, durationMs = if (idx == 3) 240 else 95, gain = 0.36)
            }
        }
    }

    fun release() {
        finalStretchWanted = false
        mainHandler.post { syncFinalStretchOnMain() }
        runCatching { soundPool?.release() }
    }

    private fun playToneBurst(freqHz: Double, durationMs: Int, gain: Double) {
        scope.launch {
            playToneSync(freqHz, durationMs, gain)
        }
    }

    private fun playToneSync(freqHz: Double, durationMs: Int, gain: Double) {
        runCatching {
            val sampleRate = 22050
            val count = (sampleRate * durationMs) / 1000
            if (count <= 0) return
            val samples = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-5.0 * i / count)
                val wave = sin(2.0 * PI * freqHz * t) * env * gain
                samples[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 15L)
            track.stop()
            track.release()
        }
    }
}
