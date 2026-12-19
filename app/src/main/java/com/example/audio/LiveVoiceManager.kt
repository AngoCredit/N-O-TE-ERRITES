// NTE_VOICE_DIAG_132
// NTE_VOICE_RESUME_133
package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.os.Build
import android.util.Log
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.OnlineMatch
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Live voice: audio-only mesh, P2P ICE with managed TURN fallback.
 * Redis stores presence and complete offer/answer SDP with automatic TTL; Firebase validates the match.
 * All mutable session state and native wrapper calls are confined to Main.
 */
class LiveVoiceManager(context: Context, private val uid: String, private val notice: (String) -> Unit) {
    private val app = context.applicationContext
    private val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
    private val turn = VoiceTurnClient()
    private val signaling = VoiceSignalClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mic = MutableStateFlow(false)
    val micEnabled: StateFlow<Boolean> = mic.asStateFlow()
    private val level = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = level.asStateFlow()
    private val talking = MutableStateFlow<String?>(null)
    val activeSpeakerUid: StateFlow<String?> = talking.asStateFlow()
    private val talkingName = MutableStateFlow<String?>(null)
    val activeSpeakerName: StateFlow<String?> = talkingName.asStateFlow()
    private var playback = true
    private var desired: Room? = null
    private var running: Session? = null
    private var retry: Job? = null
    private var released = false
    // One accelerated session recovery per foreground/room entry, never for auth/quota errors.
    private var fastRetryUsed = false
    private var lastRoomDiagnostic: String? = null
    private data class Room(val id: String, val humans: Map<String, String>)
    private val idPattern = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val sessionPattern = Regex("^[a-f0-9]{32}$")
    private fun newId() = UUID.randomUUID().toString().replace("-", "")

    fun updateRoom(match: OnlineMatch?) {
        if (released) return
        val humans = match?.slots?.filter { it["control"] == "HUMAN" }
            ?.mapNotNull { slot ->
                val id = slot["uid"] as? String ?: return@mapNotNull null
                if (!idPattern.matches(id)) return@mapNotNull null
                id to ((slot["name"] as? String)?.take(40) ?: "Jogador")
            }?.toMap().orEmpty()
        val target = if (match != null && idPattern.matches(match.id) && match.status == "PLAYING" &&
            match.phase != "GAME_OVER" && match.winnerUid.isNullOrBlank() &&
            humans.size in 2..4 && uid in humans && humans.keys == match.memberUids.toSet()) Room(match.id, humans) else null
        // Log only counts/booleans, never room IDs, names, credentials or SDP.
        val diagnostic = "Room voice eligible=${target != null} humans=${humans.size} members=${match?.memberUids?.size ?: 0}"
        if (diagnostic != lastRoomDiagnostic) {
            lastRoomDiagnostic = diagnostic
            Log.i(TAG, diagnostic)
        }
        if (target?.id == desired?.id && target?.humans?.keys == desired?.humans?.keys) return
        stop()
        desired = target
        fastRetryUsed = false
        if (target != null) start(target)
    }

    fun openMic(): Boolean {
        if (released || ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "Microphone blocked: permission or released")
            return false
        }
        val s = running ?: run {
            Log.i(TAG, "Microphone blocked: no active voice session")
            return false
        }
        if (s.links.values.none { it.isConnected() }) {
            Log.i(TAG, "Microphone blocked: no connected peer")
            return false
        }
        return try { s.setMic(true); notice(""); true } catch (e: Exception) {
            Log.w(TAG, "Microphone open failed: " + e.javaClass.simpleName)
            s.setMic(false); false
        }
    }
    fun closeMic() { running?.setMic(false); mic.value = false; level.value = 0f }
    fun setSpeaker(enabled: Boolean) { playback = enabled; running?.applyPlayback(); if (!enabled) clearSpeaker() }
    private fun clearSpeaker() { talking.value = null; talkingName.value = null }
    fun stop() {
        val hadVoiceSession = desired != null || running != null
        desired = null
        retry?.cancel(); retry = null
        val s = running
        running = null
        s?.close()
        mic.value = false; level.value = 0f; clearSpeaker()
        if (hadVoiceSession) {
            Log.i(TAG, "Voice session stopped")
            notice("")
        }
    }
    fun release() { released = true; stop(); turn.clear(); scope.cancel() }

    private fun start(room: Room) {
        if (released || desired != room || running != null || FirebaseAuth.getInstance().currentUser?.uid != uid) return
        val s = Session(room)
        running = s
        s.start()
    }
    private fun fail(s: Session, reason: String, fastRetry: Boolean = false, rateLimited: Boolean = false) {
        if (running !== s) return
        Log.w(TAG, "Voice retry reason=" + reason)
        running = null
        s.close()
        mic.value = false; level.value = 0f; clearSpeaker()
        if (!released && desired == s.room) {
            notice("Voz em direto indisponível. A tentar restabelecer a ligação…")
            retry?.cancel()
            val waitMs = when {
                rateLimited -> 60000L
                fastRetry && !fastRetryUsed -> { fastRetryUsed = true; 5000L }
                else -> 30000L
            }
            Log.i(TAG, "Voice retry delay ms=" + waitMs)
            retry = scope.launch { delay(waitMs); if (desired == s.room) start(s.room) }
        }
    }

    private inner class Session(val room: Room) {
        val sid = newId()
        val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val links = mutableMapOf<String, Link>()
        val listeners = mutableListOf<ListenerRegistration>()
        val remoteSeen = mutableMapOf<String, Long>()
        var factory: PeerConnectionFactory? = null
        var device: JavaAudioDeviceModule? = null
        var source: AudioSource? = null
        var track: AudioTrack? = null
        var config: PeerConnection.RTCConfiguration? = null
        var renewAt = 0L
        var closed = false
        var confirmedMatch = false
        private var lastPeerReport = ""
        private var lastPeerReportAt = 0L
        private var lastConnected = -1
        private val startedAt = SystemClock.elapsedRealtime()
        private val pollWake = Channel<Unit>(Channel.CONFLATED)

        // Wake a sleeping heartbeat only on an observed connection loss.
        // Do not launch another HTTP request or increase the steady-state poll rate.
        private fun requestFastPoll() {
            if (isActiveSession()) pollWake.trySend(Unit)
        }
        var previousMode: Int? = null
        private var previousSpeaker: Boolean? = null
        private var selectedCommunicationDevice = false

        // Keep a connected headset if one is selected. Otherwise use the loudspeaker,
        // not the tiny phone earpiece. Restore the route when leaving the match.
        @Suppress("DEPRECATION")
        private fun configureAudioRoute() {
            previousMode = audio.mode
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val existing = audio.communicationDevice
                    if (existing == null || existing.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) {
                        val devices = audio.availableCommunicationDevices
                        val headset = devices.firstOrNull { it.type in setOf(
                            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID
                        ) }
                        val output = headset ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                        if (output != null) selectedCommunicationDevice = audio.setCommunicationDevice(output)
                    }
                    Log.i(TAG, "Audio route type=" + (audio.communicationDevice?.type ?: 0))
                } else {
                    previousSpeaker = audio.isSpeakerphoneOn
                    if (!audio.isWiredHeadsetOn && !audio.isBluetoothScoOn) audio.isSpeakerphoneOn = true
                    Log.i(TAG, "Legacy speaker enabled=" + audio.isSpeakerphoneOn)
                }
            }.onFailure { Log.w(TAG, "Audio routing unavailable") }
        }

        @Suppress("DEPRECATION")
        private fun restoreAudioRoute() {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && selectedCommunicationDevice) audio.clearCommunicationDevice()
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) previousSpeaker?.let { audio.isSpeakerphoneOn = it }
                previousMode?.let { if (audio.mode == AudioManager.MODE_IN_COMMUNICATION) audio.mode = it }
            }
            previousMode = null; previousSpeaker = null; selectedCommunicationDevice = false
        }
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        fun start() {
            jobs.launch {
                try {
                    Log.i(TAG, "Starting voice session; expectedPeers=" + (room.humans.size - 1))
                    val turnCredentials = turn.obtain(uid, room.id)
                    if (closed) return@launch
                    renewAt = turnCredentials.renewAt
                    initializeWebRtc(app)
                    configureAudioRoute()
                    device = JavaAudioDeviceModule.builder(app).createAudioDeviceModule()
                    device!!.setMicrophoneMute(true)
                    device!!.setSpeakerMute(!playback)
                    factory = requireNotNull(PeerConnectionFactory.builder().setAudioDeviceModule(requireNotNull(device)).createPeerConnectionFactory())
                    config = PeerConnection.RTCConfiguration(turnCredentials.servers).apply {
                        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                        iceTransportsType = PeerConnection.IceTransportsType.ALL
                    }
                    // Server validates the current authenticated player and match; Redis gives the ephemeral session a TTL.
                    val joined = signalRequest("join")
                    if (closed) return@launch
                    receiveSnapshot(joined)
                    Log.i(TAG, "Voice signalling joined")
                    // Observe the parent's current game state directly as a separate fail-closed check.
                    listeners += db.collection("matches").document(room.id).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
                        jobs.launch {
                            if (closed) return@launch
                            if (doc?.metadata?.isFromCache == true && !confirmedMatch && error == null) return@launch
                            if (error == null && doc != null && !doc.metadata.isFromCache && !confirmedMatch) {
                                confirmedMatch = true
                                Log.i(TAG, "Voice match confirmed by Firestore")
                            }
                            // Preserve the original fail-closed checks, identifying only the branch.
                            val reason = when {
                                error != null -> "match-listener-error"
                                doc == null -> "match-missing"
                                doc.metadata.isFromCache -> "match-cache-after-confirmation"
                                doc.getString("status") != "PLAYING" -> "match-not-playing"
                                doc.getString("phase") == "GAME_OVER" -> "match-game-over"
                                !doc.getString("winnerUid").isNullOrBlank() -> "match-has-winner"
                                (doc.get("memberUids") as? List<*>)?.toSet() != room.humans.keys -> "match-members-changed"
                                else -> null
                            }
                            if (reason != null) fail(this@Session, reason)
                        }
                    }
                    jobs.launch { heartbeat() }
                    jobs.launch { monitor() }
                } catch (e: TimeoutCancellationException) { if (!closed) fail(this@Session, "start-timeout", fastRetry = true) }
                catch (e: CancellationException) { throw e }
                catch (e: VoiceSignalHttpException) { if (!closed) fail(this@Session, "start-http-" + e.status, fastRetry = e.status == 409, rateLimited = e.status == 429) }
                catch (e: Exception) { if (!closed) fail(this@Session, "start-" + e.javaClass.simpleName) }
            }
        }

        private suspend fun signalRequest(op: String): JSONObject = withTimeout(16000) {
            signaling.request(uid, room.id, JSONObject().put("op", op).put("sessionId", sid))
        }
        private suspend fun heartbeat() {
            var lastPollAt = SystemClock.elapsedRealtime()
            while (isActiveSession()) {
                val interval = if (links.values.any { it.isConnected() }) 12000L else 4000L
                val expedited = withTimeoutOrNull(interval) { pollWake.receive(); true } ?: false
                // Coalesce connection-loss events, keep at least 4 seconds between polls.
                val remaining = 4000L - (SystemClock.elapsedRealtime() - lastPollAt)
                if (remaining > 0L) delay(remaining)
                if (!isActiveSession()) return
                lastPollAt = SystemClock.elapsedRealtime()
                if (expedited) Log.i(TAG, "Voice reconnect poll expedited")
                try { receiveSnapshot(signalRequest("poll")) }
                catch (e: TimeoutCancellationException) { fail(this, "poll-timeout", fastRetry = true); return }
                catch (e: CancellationException) { throw e }
                catch (e: VoiceSignalHttpException) { fail(this, "poll-http-" + e.status, fastRetry = e.status == 409, rateLimited = e.status == 429); return }
                catch (e: Exception) { fail(this, "poll-" + e.javaClass.simpleName); return }
            }
        }
        private fun isActiveSession() = !closed && running === this && FirebaseAuth.getInstance().currentUser?.uid == uid

        private suspend fun receiveSnapshot(snapshot: JSONObject) {
            if (!isActiveSession()) return
            val peers = requireNotNull(snapshot.optJSONArray("peers"))
            val online = mutableSetOf<String>()
            var packets = 0
            for (i in 0 until peers.length()) {
                val peer = peers.optJSONObject(i) ?: continue
                val remote = peer.optString("uid")
                val remoteSid = peer.optString("sid")
                if (remote == uid || remote !in room.humans || !sessionPattern.matches(remoteSid) || !online.add(remote)) continue
                remoteSeen[remote] = SystemClock.elapsedRealtime()
                if (links[remote]?.remoteSid != remoteSid) {
                    links.remove(remote)?.close()
                    val link = Link(remote, remoteSid)
                    links[remote] = link
                    Log.i(TAG, "Voice peer discovered; offerer=" + link.initiator)
                    link.listen()
                }
                peer.optJSONObject("signal")?.let { packets++; links[remote]?.receiveSignal(it) }
            }
            links.keys.filter { it !in online }.toList().forEach(::removePeer)
            val summary = "expected=${room.humans.size - 1} server=${peers.length()} accepted=${online.size} signals=$packets"
            val now = SystemClock.elapsedRealtime()
            if (summary != lastPeerReport || now - lastPeerReportAt >= 15000L) {
                Log.i(TAG, "Voice peer snapshot: $summary")
                lastPeerReport = summary
                lastPeerReportAt = now
            }
        }

        private fun removePeer(remote: String) {
            remoteSeen.remove(remote)
            links.remove(remote)?.close()
            if (links.values.none { it.isConnected() }) setMic(false)
            if (talking.value == remote) clearSpeaker()
        }

        fun setMic(enabled: Boolean) {
            if (closed && enabled) return
            if (enabled) {
                if (mic.value) return
                check(ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                check(links.values.any { it.isConnected() } && isActiveSession())
                val f = requireNotNull(factory)
                source = f.createAudioSource(MediaConstraints())
                track = f.createAudioTrack("nteAudio", requireNotNull(source)).also { it.setEnabled(true) }
                try {
                    links.values.forEach { it.attach(track) }
                    device?.setMicrophoneMute(false)
                    links.values.forEach { it.pc?.setAudioRecording(true) }
                    mic.value = true
                    Log.i(TAG, "Microphone opened, connected peers=" + links.values.count { it.isConnected() })
                } catch (e: Exception) { Log.w(TAG, "Microphone attach failed"); setMic(false); throw e }
            } else {
                // Three independent gates: device mute, PC recording disabled, sender detached.
                runCatching { device?.setMicrophoneMute(true) }
                runCatching { track?.setEnabled(false) }
                links.values.forEach { link ->
                    runCatching { link.pc?.setAudioRecording(false) }
                    runCatching { link.attach(null) }
                }
                runCatching { track?.dispose() }
                runCatching { source?.dispose() }
                track = null; source = null
                mic.value = false; level.value = 0f
            }
        }

        fun applyPlayback() {
            runCatching { device?.setSpeakerMute(!playback) }
            links.values.forEach { runCatching { it.pc?.setAudioPlayout(playback) } }
        }

        private suspend fun monitor() {
            var tick = 0
            while (isActiveSession()) {
                delay(1000)
                if (!isActiveSession()) { if (!closed) fail(this, "session-inactive"); return }
                if (SystemClock.elapsedRealtime() >= renewAt) { fail(this, "turn-renewal"); return }
                if (mic.value && ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) setMic(false)
                val now = SystemClock.elapsedRealtime()
                remoteSeen.filterValues { now - it > 35000 }.keys.toList().forEach(::removePeer)
                if (mic.value && links.values.none { it.isConnected() }) setMic(false)
                val connected = links.values.count { it.isConnected() }
                if (connected != lastConnected) {
                    Log.i(TAG, "Voice connected peers=$connected")
                    // Clear only the voice warning (handled by the ViewModel) after actual connection.
                    if (connected > 0) {
                        notice("")
                        if (lastConnected <= 0) Log.i(TAG, "Voice ready after ms=" + (SystemClock.elapsedRealtime() - startedAt))
                    } else if (lastConnected > 0) {
                        notice("Voz em direto indisponível. A restabelecer a ligação…")
                    }
                    if (lastConnected > connected) requestFastPoll()
                    lastConnected = connected
                }
                links.values.toList().forEach { link ->
                    if (link.shouldOffer(now)) link.offer()
                }
                if (tick++ % 2 == 0) links.values.forEach { it.readLevels() }
                val loudest = if (playback) links.values.maxByOrNull { it.remoteLevel }?.takeIf { it.remoteLevel > 0.015 } else null
                talking.value = loudest?.remote
                talkingName.value = loudest?.remote?.let(room.humans::get)
                level.value = if (mic.value) (links.values.maxOfOrNull { it.localLevel } ?: 0.0).toFloat().coerceIn(0f,1f) else 0f
            }
        }

        inner class Link(val remote: String, val remoteSid: String) {
            val initiator = uid < remote
            var pc: PeerConnection? = null
            private var sender: RtpSender? = null
            private var work: Job? = null
            private var exchange: String? = null
            private var remoteApplied = false
            private var dead = false
            var lastAttempt = 0L
            private var quickOfferUsed = false
            private var quickOfferAt = Long.MAX_VALUE
            fun shouldOffer(now: Long): Boolean =
                initiator && !dead && !closed && !isConnected() && work?.isActive != true &&
                    (now - lastAttempt > 45000L || now >= quickOfferAt)

            private fun recoverOffer(id: String, fast: Boolean) {
                if (exchange != id || dead || closed) return
                closePc()
                if (fast && !quickOfferUsed) {
                    quickOfferUsed = true
                    quickOfferAt = SystemClock.elapsedRealtime() + 8000L
                    requestFastPoll()
                    Log.i(TAG, "Voice offer quick retry scheduled")
                }
            }

            var localLevel = 0.0
            var remoteLevel = 0.0
            private var lastStatsLog = 0L
            fun isConnected() = !dead && pc?.connectionState() == PeerConnection.PeerConnectionState.CONNECTED

            fun listen() { if (initiator) offer() }

            suspend fun receiveSignal(packet: JSONObject) {
                if (dead || closed) return
                val id = packet.optString("exchangeId")
                val sdp = packet.optString("sdp")
                val type = packet.optString("type")
                if (!sessionPattern.matches(id) || !validAudioSdp(sdp)) {
                    Log.w(TAG, "Voice signal rejected: invalid audio payload")
                    return
                }
                if (!initiator && type == "OFFER" && exchange != id) answer(id, sdp)
                if (initiator && type == "ANSWER" && exchange == id && !remoteApplied) {
                    val p = pc ?: return
                    remoteApplied = true
                    Log.i(TAG, "Voice answer received")
                    try { withTimeout(10000) { p.setRemote(SessionDescription(SessionDescription.Type.ANSWER, sdp)) } }
                    catch (e: TimeoutCancellationException) { Log.w(TAG, "Voice remote answer timeout"); if (pc === p) closePc() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Log.w(TAG, "Voice remote answer failed: " + e.javaClass.simpleName); if (pc === p) closePc() }
                }
            }

            private fun newPeer(creatingOffer: Boolean): PeerConnection {
                closePc()
                val p = requireNotNull(factory?.createPeerConnection(requireNotNull(config), object : PeerConnection.Observer {
                    override fun onSignalingChange(state: PeerConnection.SignalingState) {}
                    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) { Log.i(TAG, "ICE state=" + state.name) }
                    override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) { Log.i(TAG, "ICE gathering=" + state.name) }
                    override fun onIceCandidate(candidate: IceCandidate) {} // full SDP after gathering
                    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
                    override fun onAddStream(stream: MediaStream) {}
                    override fun onRemoveStream(stream: MediaStream) {}
                    override fun onDataChannel(channel: DataChannel) { channel.close() }
                    override fun onRenegotiationNeeded() {}
                    override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) {}
                }))
                pc = p
                p.setAudioRecording(false)
                p.setAudioPlayout(playback)
                // Only the offerer creates a transceiver. For an incoming offer the
                // remote SDP creates/associates the actual negotiated audio transceiver.
                if (creatingOffer) {
                    val t = p.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV))
                    bindSender(p, t)
                }
                return p
            }

            private fun bindSender(p: PeerConnection, transceiver: RtpTransceiver) {
                check(transceiver.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)
                check(transceiver.direction == RtpTransceiver.RtpTransceiverDirection.SEND_RECV ||
                    transceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV))
                sender = transceiver.sender
                if (mic.value) { attach(requireNotNull(track)); p.setAudioRecording(true) }
                Log.i(TAG, "Negotiation audio sender bound (offerer=$initiator)")
            }

            fun attach(audioTrack: AudioTrack?) {
                val s = sender ?: return
                check(s.setTrack(audioTrack, false))
            }

            fun offer() {
                if (!initiator || dead || closed) return
                work?.cancel()
                exchange = newId()
                remoteApplied = false
                lastAttempt = SystemClock.elapsedRealtime()
                quickOfferAt = Long.MAX_VALUE
                val id = requireNotNull(exchange)
                work = jobs.launch {
                    try {
                        val p = newPeer(creatingOffer = true)
                        val local = withTimeout(30000) { p.completeLocal(true) }
                        if (!dead && !closed && pc === p && exchange == id) send(id, "OFFER", local)
                    } catch (e: TimeoutCancellationException) { Log.w(TAG, "Voice offer timeout"); recoverOffer(id, fast = true) }
                    catch (e: CancellationException) { throw e }
                    catch (e: VoiceSignalHttpException) {
                        Log.w(TAG, "Voice offer HTTP " + e.status)
                        if (e.status == 429) {
                            if (exchange == id) { closePc(); lastAttempt = SystemClock.elapsedRealtime() + 15000L }
                        } else recoverOffer(id, fast = e.status == 409)
                    }
                    catch (e: Exception) { Log.w(TAG, "Voice offer failed: " + e.javaClass.simpleName); recoverOffer(id, fast = false) }
                }
            }

            private fun answer(id: String, offer: String) {
                work?.cancel()
                exchange = id; lastAttempt = SystemClock.elapsedRealtime()
                work = jobs.launch {
                    try {
                        val p = newPeer(creatingOffer = false)
                        val local = withTimeout(30000) {
                            p.setRemote(SessionDescription(SessionDescription.Type.OFFER, offer))
                            // getTransceivers() invalidates its previous wrappers: call it
                            // once for this answer and keep the selected sender until close.
                            val negotiated = p.transceivers.single { t ->
                                t.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO && t.mid != null
                            }
                            bindSender(p, negotiated)
                            p.completeLocal(false)
                        }
                        if (!dead && !closed && pc === p && exchange == id) send(id, "ANSWER", local)
                    } catch (e: TimeoutCancellationException) { Log.w(TAG, "Voice answer timeout"); if (exchange == id) closePc() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Log.w(TAG, "Voice answer failed: " + e.javaClass.simpleName); if (exchange == id) closePc() }
                }
            }

            private suspend fun send(id: String, kind: String, sdp: String) {
                check(validAudioSdp(sdp))
                Log.i(TAG, "Voice sending " + kind)
                withTimeout(16000) {
                    signaling.request(uid, room.id, JSONObject().put("op", "send").put("sessionId", sid)
                        .put("peerUid", remote).put("peerSid", remoteSid).put("exchangeId", id).put("type", kind).put("sdp", sdp))
                }
                Log.i(TAG, "Voice sent " + kind)
            }

            fun readLevels() {
                val p = pc ?: return
                if (!isConnected()) { localLevel=0.0; remoteLevel=0.0; return }
                runCatching { p.getStats { report ->
                    val stats = report.statsMap.values
                    val inbound = stats.filter { it.type=="inbound-rtp" && (it.members["kind"]=="audio"||it.members["mediaType"]=="audio") }
                        .mapNotNull { (it.members["audioLevel"] as? Number)?.toDouble() }.maxOrNull() ?: 0.0
                    val outbound = stats.filter { it.type=="media-source" && it.members["kind"]=="audio" }
                        .mapNotNull { (it.members["audioLevel"] as? Number)?.toDouble() }.maxOrNull() ?: 0.0
                    val bytesIn = stats.filter { it.type == "inbound-rtp" && (it.members["kind"] == "audio" || it.members["mediaType"] == "audio") }
                        .sumOf { (it.members["bytesReceived"] as? Number)?.toLong() ?: 0L }
                    val bytesOut = stats.filter { it.type == "outbound-rtp" && (it.members["kind"] == "audio" || it.members["mediaType"] == "audio") }
                        .sumOf { (it.members["bytesSent"] as? Number)?.toLong() ?: 0L }
                    jobs.launch {
                        if (!dead && pc === p) {
                            remoteLevel = inbound.coerceIn(0.0,1.0); localLevel = outbound.coerceIn(0.0,1.0)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastStatsLog >= 10000L) {
                                lastStatsLog = now
                                Log.i(TAG, "RTP audio: sent=$bytesOut received=$bytesIn mic=${mic.value} playback=$playback localSignal=${localLevel > 0.015} remoteSignal=${remoteLevel > 0.015}")
                            }
                        }
                    }
                } }
            }

            private fun closePc() {
                val p = pc
                pc = null
                runCatching { p?.setAudioRecording(false) }
                runCatching { sender?.setTrack(null,false) }
                sender = null
                runCatching { p?.close() }
                runCatching { p?.dispose() }
                localLevel=0.0;remoteLevel=0.0
            }
            fun close() {
                dead=true; work?.cancel(); closePc()
            }
        }

        fun close() {
            if (closed) return
            closed = true
            setMic(false)
            listeners.forEach { it.remove() }; listeners.clear()
            links.values.toList().forEach { it.close() };links.clear()
            jobs.cancel()
            runCatching { factory?.dispose() };factory=null
            runCatching { device?.release() };device=null
            restoreAudioRoute()
            // Best effort immediate deletion; Redis TTL also works after loss of power/network.
            if (FirebaseAuth.getInstance().currentUser?.uid == uid) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { withTimeout(18000) { signalRequest("leave") } }
                }
            }
        }
    }

    companion object {
        private const val TAG = "NTEVoice"
        private var initialized = false
        @Synchronized private fun initializeWebRtc(context: Context) {
            if (!initialized) {
                PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
                initialized = true
            }
        }
        internal fun validAudioSdp(sdp:String):Boolean {
            if (sdp.length !in 10..32768 || !sdp.startsWith("v=0")) return false
            val media=sdp.lineSequence().filter { it.startsWith("m=") }.toList()
            return media.size==1 && media.single().startsWith("m=audio ")
        }
    }
}

private suspend fun PeerConnection.completeLocal(offer:Boolean):String {
    val desc=suspendCancellableCoroutine<SessionDescription> { c ->
        val observer=object:SdpObserver {
            override fun onCreateSuccess(sdp:SessionDescription) { if(c.isActive)c.resume(sdp) }
            override fun onCreateFailure(error:String) { if(c.isActive)c.resumeWithException(IllegalStateException("Falha SDP")) }
            override fun onSetSuccess() {}
            override fun onSetFailure(error:String) {}
        }
        if(offer)createOffer(observer,MediaConstraints()) else createAnswer(observer,MediaConstraints())
    }
    applyDescription(desc,true)
    while(iceGatheringState()!=PeerConnection.IceGatheringState.COMPLETE) delay(100)
    return requireNotNull(localDescription).description
}
private suspend fun PeerConnection.setRemote(desc:SessionDescription) = applyDescription(desc,false)
private suspend fun PeerConnection.applyDescription(desc:SessionDescription,local:Boolean) =
    suspendCancellableCoroutine<Unit> { c ->
        val observer=object:SdpObserver {
            override fun onCreateSuccess(sdp:SessionDescription) {}
            override fun onCreateFailure(error:String) {}
            override fun onSetSuccess() { if(c.isActive)c.resume(Unit) }
            override fun onSetFailure(error:String) { if(c.isActive)c.resumeWithException(IllegalStateException("Falha SDP")) }
        }
        if(local)setLocalDescription(observer,desc) else setRemoteDescription(observer,desc)
    }
