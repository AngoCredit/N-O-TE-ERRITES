package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.RoomVoiceClip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class VoiceTableManager(context: Context?) {
    private val appContext: Context? = context?.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recordStartMs: Long = 0L
    private var amplitudeJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private val playQueue = ArrayDeque<RoomVoiceClip>()
    private val playedClipIds = mutableSetOf<String>()
    private var isPlayingClip = false

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _activeSpeakerUid = MutableStateFlow<String?>(null)
    val activeSpeakerUid: StateFlow<String?> = _activeSpeakerUid.asStateFlow()

    private val _activeSpeakerName = MutableStateFlow<String?>(null)
    val activeSpeakerName: StateFlow<String?> = _activeSpeakerName.asStateFlow()

    var speakerEnabled: Boolean = true

    fun startRecording(onMaxDurationReached: () -> Unit): Boolean {
        val ctx = appContext ?: return false
        if (_isRecording.value) return false
        return try {
            val file = File(ctx.cacheDir, "voice_tx_${System.currentTimeMillis()}.m4a")
            outputFile = file
            @Suppress("DEPRECATION")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(ctx)
            } else {
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(24000)
            mr.setMaxDuration(11000)
            mr.setOutputFile(file.absolutePath)
            mr.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    onMaxDurationReached()
                }
            }
            mr.prepare()
            mr.start()
            recorder = mr
            recordStartMs = System.currentTimeMillis()
            _isRecording.value = true

            amplitudeJob?.cancel()
            amplitudeJob = scope.launch {
                while (isActive && _isRecording.value) {
                    val amp = try {
                        recorder?.maxAmplitude ?: 0
                    } catch (_: Exception) {
                        0
                    }
                    _micLevel.value = (amp / 18000f).coerceIn(0f, 1f)
                    delay(75)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start voice recording", e)
            cleanupRecorder()
            false
        }
    }

    suspend fun stopRecordingAndEncode(): Pair<String, Long>? {
        if (!_isRecording.value) return null
        val elapsedMs = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(150L)
        _isRecording.value = false
        _micLevel.value = 0f
        amplitudeJob?.cancel()

        try {
            recorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Recorder stop aborted cleanly: ${e.message}")
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null

        val file = outputFile
        outputFile = null
        if (file == null || !file.exists() || elapsedMs < 250L) {
            runCatching { file?.delete() }
            return null
        }

        return withContext(Dispatchers.IO) {
            try {
                val bytes = file.readBytes()
                runCatching { file.delete() }
                if (bytes.isEmpty()) return@withContext null
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length > 145000) {
                    Log.w(TAG, "Encoded clip too large: ${encoded.length}")
                    return@withContext null
                }
                encoded to elapsedMs.coerceIn(250L, 14000L)
            } catch (e: Exception) {
                Log.e(TAG, "Failed encoding voice clip", e)
                null
            }
        }
    }

    fun cancelRecording() {
        _isRecording.value = false
        _micLevel.value = 0f
        amplitudeJob?.cancel()
        cleanupRecorder()
    }

    fun seedExistingClipIds(clips: List<RoomVoiceClip>) {
        clips.forEach { if (it.id.isNotBlank()) playedClipIds.add(it.id) }
    }

    fun enqueueIncomingClips(clips: List<RoomVoiceClip>, currentUserId: String) {
        if (!speakerEnabled) {
            clips.forEach { if (it.id.isNotBlank()) playedClipIds.add(it.id) }
            return
        }
        clips.forEach { clip ->
            if (clip.id.isNotBlank() && clip.id !in playedClipIds) {
                playedClipIds.add(clip.id)
                if (clip.senderUid != currentUserId && clip.audioBase64.isNotBlank()) {
                    playQueue.addLast(clip)
                }
            }
        }
        if (!isPlayingClip) {
            playNextInQueue()
        }
    }

    private fun playNextInQueue() {
        val ctx = appContext ?: return
        val next = playQueue.removeFirstOrNull()
        if (next == null) {
            isPlayingClip = false
            _activeSpeakerUid.value = null
            _activeSpeakerName.value = null
            return
        }

        isPlayingClip = true
        _activeSpeakerUid.value = next.senderUid
        _activeSpeakerName.value = next.senderName

        scope.launch {
            val tempFile = withContext(Dispatchers.IO) {
                try {
                    val bytes = Base64.decode(next.audioBase64, Base64.DEFAULT)
                    val f = File(ctx.cacheDir, "voice_rx_${next.id}.m4a")
                    f.writeBytes(bytes)
                    f
                } catch (e: Exception) {
                    Log.e(TAG, "Failed decoding incoming voice clip", e)
                    null
                }
            }

            if (tempFile == null || !tempFile.exists()) {
                playNextInQueue()
                return@launch
            }

            try {
                mediaPlayer?.release()
                val mp = MediaPlayer()
                mediaPlayer = mp
                mp.setDataSource(tempFile.absolutePath)
                mp.setOnCompletionListener {
                    runCatching { it.release() }
                    mediaPlayer = null
                    runCatching { tempFile.delete() }
                    playNextInQueue()
                }
                mp.setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    mediaPlayer = null
                    runCatching { tempFile.delete() }
                    playNextInQueue()
                    true
                }
                mp.prepare()
                mp.start()
            } catch (e: Exception) {
                Log.e(TAG, "Playback error for voice clip", e)
                runCatching { tempFile.delete() }
                playNextInQueue()
            }
        }
    }

    fun stopPlayback() {
        playQueue.clear()
        isPlayingClip = false
        _activeSpeakerUid.value = null
        _activeSpeakerName.value = null
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    private fun cleanupRecorder() {
        try {
            recorder?.reset()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        runCatching { outputFile?.delete() }
        outputFile = null
    }

    fun release() {
        cancelRecording()
        stopPlayback()
        playedClipIds.clear()
        scope.cancel()
    }

    private companion object {
        const val TAG = "VoiceTableManager"
    }
}
