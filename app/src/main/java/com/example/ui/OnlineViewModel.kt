// NTE_VOICE_DIAG_132
// NTE_VOICE_RESUME_133
package com.example.ui

import com.example.data.isDuel
import com.example.data.serverManagedRoom
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.TabletopSoundManager
import com.example.BuildConfig
import com.example.audio.LiveVoiceManager
import com.example.audio.VoiceTableManager
import com.example.data.Friendship
import com.example.data.GameInvite
import com.example.data.OnlineMatch
import com.example.data.OnlineMatchRepository
import com.example.data.PlayerDirectoryEntry
import com.example.data.RoomChatMessage
import com.example.data.RoomEmojiReaction
import com.example.data.UserProfile
import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.example.ui.components.ActiveEmojiBurst
import com.example.ui.components.TableEmojiReaction
import com.example.ui.components.compressPickedImageToAvatarDataUrl
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineViewModel(
    private val repository: OnlineMatchRepository,
    val currentUserId: String,
    val currentUserName: String,
    val isAdmin: Boolean = false,
    appContext: Context? = null
) : ViewModel() {

    private val appCtx = appContext?.applicationContext
    private val soundManager = TabletopSoundManager(appCtx)
    private val voiceManager = VoiceTableManager(appCtx)

    private val _activeMatchId = MutableStateFlow<String?>(null)
    val activeMatchId: StateFlow<String?> = _activeMatchId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isUpdatingPhoto = MutableStateFlow(false)
    val isUpdatingPhoto: StateFlow<Boolean> = _isUpdatingPhoto.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _socialNotice = MutableStateFlow<String?>(null)
    val socialNotice: StateFlow<String?> = _socialNotice.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _playerSearchResults = MutableStateFlow<List<PlayerDirectoryEntry>>(emptyList())
    val playerSearchResults: StateFlow<List<PlayerDirectoryEntry>> = _playerSearchResults.asStateFlow()

    private val _isSearchingPlayers = MutableStateFlow(false)
    val isSearchingPlayers: StateFlow<Boolean> = _isSearchingPlayers.asStateFlow()

    private val _roomMemberProfiles = MutableStateFlow<Map<String, PlayerDirectoryEntry>>(emptyMap())
    val roomMemberProfiles: StateFlow<Map<String, PlayerDirectoryEntry>> = _roomMemberProfiles.asStateFlow()

    private val _friendProfilesMap = MutableStateFlow<Map<String, PlayerDirectoryEntry>>(emptyMap())
    val friendProfilesMap: StateFlow<Map<String, PlayerDirectoryEntry>> = _friendProfilesMap.asStateFlow()

    private val _voiceSpeakerEnabled = MutableStateFlow(true)
    val voiceSpeakerEnabled: StateFlow<Boolean> = _voiceSpeakerEnabled.asStateFlow()

    private val _activeEmojiBursts = MutableStateFlow<List<ActiveEmojiBurst>>(emptyList())
    val activeEmojiBursts: StateFlow<List<ActiveEmojiBurst>> = _activeEmojiBursts.asStateFlow()

    private val voiceForeground = MutableStateFlow(false)
    private val liveVoiceManager = if (BuildConfig.VOICE_LIVE_ENABLED && appCtx != null)
        LiveVoiceManager(appCtx, currentUserId) { message ->
            if (message.isNotEmpty()) _errorMessage.value = message
            else if (_errorMessage.value?.startsWith("Voz em direto indisponível.") == true) _errorMessage.value = null
        } else null
    val isMicRecording: StateFlow<Boolean> = liveVoiceManager?.micEnabled ?: voiceManager.isRecording
    val micLevel: StateFlow<Float> = liveVoiceManager?.micLevel ?: voiceManager.micLevel
    val activeSpeakerUid: StateFlow<String?> = liveVoiceManager?.activeSpeakerUid ?: voiceManager.activeSpeakerUid
    val activeSpeakerName: StateFlow<String?> = liveVoiceManager?.activeSpeakerName ?: voiceManager.activeSpeakerName

    private val _selectedStakeChips = MutableStateFlow(0L)
    val selectedStakeChips: StateFlow<Long> = _selectedStakeChips.asStateFlow()

    private val _adminSearchQuery = MutableStateFlow("")
    val adminSearchQuery: StateFlow<String> = _adminSearchQuery.asStateFlow()

    private val _adminPlayers = MutableStateFlow<List<PlayerDirectoryEntry>>(emptyList())
    val adminPlayers: StateFlow<List<PlayerDirectoryEntry>> = _adminPlayers.asStateFlow()

    private val _isAdminBusy = MutableStateFlow(false)
    val isAdminBusy: StateFlow<Boolean> = _isAdminBusy.asStateFlow()

    private var searchJob: Job? = null
    private var adminSearchJob: Job? = null

    private val _isRollingLocally = MutableStateFlow(false)
    private val humanMoveInFlight = MutableStateFlow(false)
    private val autoMoveForeground = MutableStateFlow(false)
    private val _localRollDice = MutableStateFlow(6)
    private val _localRollDice2 = MutableStateFlow(6)

    private var botJob: Job? = null
    private var outcomeRecordedForMatchId: String? = null
    private var potClaimedForMatchId: String? = null
    private var lastLoadedMemberSet: Set<String> = emptySet()
    private var profileRoomId: String? = null
    private var roomProfileJob: Job? = null

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar perfil."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val waitingPublicRooms: StateFlow<UiState<List<OnlineMatch>>> = repository.observeWaitingPublicRooms()
        .map<List<OnlineMatch>, UiState<List<OnlineMatch>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing public rooms", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar salas."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myMatches: StateFlow<UiState<List<OnlineMatch>>> = repository.observeMyMatches(currentUserId)
        .map<List<OnlineMatch>, UiState<List<OnlineMatch>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing my matches", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar partidas."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeMatch: StateFlow<OnlineMatch?> = _activeMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(null)
            else repository.observeMatch(matchId)
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    _errorMessage.value = (fsErr ?: error).localizedMessage ?: "Erro na sincronização da sala."
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val myPlayerProfile: StateFlow<PlayerDirectoryEntry?> = repository.observeMyPlayerProfile(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing public profile", fsErr ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val recentPlayers: StateFlow<List<PlayerDirectoryEntry>> = repository.observeRecentPlayers(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing recent players", fsErr ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendships: StateFlow<UiState<List<Friendship>>> = repository.observeFriendships(currentUserId)
        .map<List<Friendship>, UiState<List<Friendship>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing friendships", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar amizades."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val incomingInvites: StateFlow<UiState<List<GameInvite>>> = repository.observeIncomingGameInvites(currentUserId)
        .map<List<GameInvite>, UiState<List<GameInvite>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing incoming game invites", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar convites."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val sentInvites: StateFlow<List<GameInvite>> = repository.observeSentGameInvites(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing sent invites", fsErr ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val onlinePlayersCount: StateFlow<Int> = repository.observeOnlinePlayersCount()
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing online player count", fsErr ?: error)
            emit(1)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 1)

    val roomMessages: StateFlow<List<RoomChatMessage>> = _activeMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeRoomMessages(matchId, currentUserId)
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Failed observing room chat", fsErr ?: error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        // Watch active match to run host-owned bot turns, fetch member avatars, & play audio feedback
        viewModelScope.launch {
            var lastBannerId: Long? = null
            activeMatch.collect { match ->
                if (match == null) {
                    botJob?.cancel()
                    soundManager.updateFinalStretchTension(false)
                    lastLoadedMemberSet = emptySet()
                    profileRoomId = null
                    roomProfileJob?.cancel()
                    _roomMemberProfiles.value = emptyMap()
                    return@collect
                }

                val memberSet = match.memberUids.filter { it.isNotBlank() }.toSet()
                if (memberSet != lastLoadedMemberSet || profileRoomId != match.id) {
                    val sameRoom = profileRoomId == match.id
                    profileRoomId = match.id
                    lastLoadedMemberSet = memberSet
                    roomProfileJob?.cancel()
                    _roomMemberProfiles.value = if (sameRoom)
                        _roomMemberProfiles.value.filterKeys { it in memberSet } else emptyMap()
                    val observedRoomId = match.id
                    roomProfileJob = launch {
                        memberSet.forEach { uid ->
                            launch {
                                repository.observeMyPlayerProfile(uid)
                                    .retryWhen { cause, attempt ->
                                        if (cause is CancellationException) throw cause
                                        delay((2_000L * (attempt + 1).coerceAtMost(15L)))
                                        true
                                    }
                                    .collect { entry ->
                                        if (profileRoomId == observedRoomId && uid in lastLoadedMemberSet) {
                                            val old = _roomMemberProfiles.value
                                            _roomMemberProfiles.value = if (entry != null && entry.userId == uid)
                                                old + (uid to entry) else old - uid
                                        }
                                    }
                            }
                        }
                    }
                }

                val gameState = match.toGameState()
                val tension = match.status == "PLAYING" && GameEngine.isFinalStretchTensionActive(gameState)
                soundManager.updateFinalStretchTension(tension)
                val bannerId = gameState.eventBanner?.id
                if (bannerId != null && bannerId != lastBannerId) {
                    lastBannerId = bannerId
                    // Capture sound is sequenced by AutoBoardReactions (NTE 156).
                }
                if (match.status == "FINISHED" && match.duelEndReason != "BOTH_OFFLINE" && outcomeRecordedForMatchId != match.id) {
                    outcomeRecordedForMatchId = match.id
                    soundManager.playVictory()
                    val won = match.winnerUid == currentUserId
                    if (!match.serverManagedRoom) repository.recordOnlineOutcome(won = won, capturesMade = 0)
                }
                if (!match.serverManagedRoom && match.status == "FINISHED" &&
                    match.winnerUid == currentUserId &&
                    match.potChips > 0L &&
                    potClaimedForMatchId != match.id
                ) {
                    potClaimedForMatchId = match.id
                    launch {
                        repository.claimFinishedMatchPot(match)
                            .onSuccess { awarded ->
                                if (awarded > 0L) {
                                    _socialNotice.value = "Parabéns! Recebeste +$awarded fichas virtuais!"
                                }
                            }
                            .onFailure {
                                potClaimedForMatchId = null
                            }
                    }
                }

                // Host executes bot turns automatically when a BOT holds the turn
                if (match.status == "PLAYING" &&
                    match.hostUid == currentUserId &&
                    gameState.currentPlayer.control == PlayerControl.BOT &&
                    (gameState.phase == TurnPhase.WAITING_FOR_ROLL || gameState.phase == TurnPhase.SELECTING_PAWN)
                ) {
                    scheduleHostBotTurn(match)
                }
            }
        }

        // NTE_RULES_158: observe committed board snapshots, including the second die.
        // Only the active human's foreground client may request automatic movement.
        // Every move uses the existing transactional sync; no local speculative board.
        viewModelScope.launch {
            var attempted: OnlineMatch? = null
            combine(activeMatch, _activeMatchId, autoMoveForeground, humanMoveInFlight) { match, id, visible, busy ->
                if (match?.id == id && visible && !busy) match else null
            }.collect { match ->
                if (match == null || match == attempted || match.status != "PLAYING" ||
                    match.id != _activeMatchId.value || !autoMoveForeground.value || humanMoveInFlight.value) return@collect
                val state = match.toGameState()
                if (state.activePlayers.isEmpty() || state.currentPlayer.uid != currentUserId ||
                    state.currentPlayer.control != PlayerControl.HUMAN) return@collect
                val choice = GameEngine.automaticMove(state) ?: return@collect
                attempted = match
                humanMoveInFlight.value = true
                try {
                    delay(300)
                    val latest = activeMatch.value
                    if (latest == null || latest.id != match.id || _activeMatchId.value != match.id ||
                        latest.status != "PLAYING" || !autoMoveForeground.value ||
                        latest.toGameState().copy(eventBanner = null) != state.copy(eventBanner = null)) {
                        attempted = null
                        return@collect
                    }
                    attempted = latest
                    performOnlineMove(latest, state.copy(selectedDieIndex = choice.dieIndex),
                        choice.pawn, isBot = false)
                } finally {
                    humanMoveInFlight.value = false
                }
            }
        }

        // Live voice is used exclusively when enabled. The server independently authorizes each room.
        if (liveVoiceManager != null) {
            viewModelScope.launch {
                combine(activeMatch, _activeMatchId, voiceForeground) { match, id, visible ->
                    if (visible && match?.id == id) match else null
                }.collect { match -> liveVoiceManager.updateRoom(match) }
            }
        } else viewModelScope.launch {
            var seededMatchId: String? = null
            _activeMatchId
                .flatMapLatest { matchId ->
                    if (matchId.isNullOrBlank()) {
                        seededMatchId = null
                        voiceManager.cancelRecording()
                        voiceManager.stopPlayback()
                        flowOf(Pair<String?, List<com.example.data.RoomVoiceClip>>(null, emptyList()))
                    } else {
                        repository.observeRoomVoiceClips(matchId, currentUserId)
                            .map { clips -> Pair(matchId, clips) }
                            .catch { error ->
                                val fsErr = unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "Failed observing voice clips", fsErr ?: error)
                                emit(Pair(matchId, emptyList()))
                            }
                    }
                }
                .collect { (matchId, clips) ->
                    if (matchId == null) return@collect
                    if (seededMatchId != matchId) {
                        seededMatchId = matchId
                        voiceManager.seedExistingClipIds(clips)
                    } else {
                        voiceManager.enqueueIncomingClips(clips, currentUserId)
                    }
                }
        }

        // Watch incoming animated Lottie emoji reactions for the active match
        viewModelScope.launch {
            var seededReactionMatchId: String? = null
            val seenReactionIds = mutableSetOf<String>()
            _activeMatchId
                .flatMapLatest { matchId ->
                    if (matchId.isNullOrBlank()) {
                        seededReactionMatchId = null
                        seenReactionIds.clear()
                        _activeEmojiBursts.value = emptyList()
                        flowOf(Pair<String?, List<RoomEmojiReaction>>(null, emptyList()))
                    } else {
                        repository.observeRoomReactions(matchId, currentUserId)
                            .map { list -> Pair(matchId, list) }
                            .catch { error ->
                                val fsErr = unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "Failed observing room reactions", fsErr ?: error)
                                emit(Pair(matchId, emptyList()))
                            }
                    }
                }
                .collect { (matchId, reactions) ->
                    if (matchId == null) return@collect
                    if (seededReactionMatchId != matchId) {
                        seededReactionMatchId = matchId
                        seenReactionIds.clear()
                        seenReactionIds.addAll(reactions.mapNotNull { it.id.takeIf(String::isNotBlank) })
                    } else {
                        reactions.forEach { rx ->
                            val rxId = rx.id.ifBlank { "${rx.senderUid}_${rx.emojiId}_${rx.createdAt?.nanoseconds}" }
                            if (seenReactionIds.add(rxId)) {
                                val emoji = TableEmojiReaction.fromId(rx.emojiId) ?: return@forEach
                                val color = PlayerColor.entries.firstOrNull { it.name == rx.senderColor } ?: PlayerColor.RED
                                val burstKey = "${rxId}_${System.nanoTime()}"
                                val bias = (Random.nextFloat() * 2f) - 1f
                                val burst = ActiveEmojiBurst(
                                    key = burstKey,
                                    emoji = emoji,
                                    senderName = rx.senderName,
                                    senderColor = color,
                                    horizontalBias = bias
                                )
                                _activeEmojiBursts.value = (_activeEmojiBursts.value + burst).takeLast(6)
                                launch {
                                    delay(2500L)
                                    _activeEmojiBursts.value = _activeEmojiBursts.value.filterNot { it.key == burstKey }
                                }
                            }
                        }
                    }
                }
        }

        // Load avatar & online info for accepted/pending friends
        viewModelScope.launch {
            friendships.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val uids = list.map { it.otherUserId(currentUserId) }.filter { it.isNotBlank() }.distinct()
                if (uids.isNotEmpty()) {
                    _friendProfilesMap.value = repository.getPlayerProfilesMap(uids)
                } else {
                    _friendProfilesMap.value = emptyMap()
                }
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundManager.enabled = enabled
    }

    fun syncUserProfile(user: FirebaseUser) {
        viewModelScope.launch {
            repository.ensureUserProfile(user)
        }
    }

    fun sendPresenceHeartbeat(onlineNow: Boolean = true) {
        viewModelScope.launch {
            repository.sendPresenceHeartbeat(onlineNow)
        }
    }

    suspend fun markOfflineBeforeSignOut() {
        repository.sendPresenceHeartbeat(false)
    }

    fun updateProfilePhoto(uri: Uri) {
        val ctx = appCtx ?: return
        viewModelScope.launch {
            _isUpdatingPhoto.value = true
            _errorMessage.value = null
            val encoded = compressPickedImageToAvatarDataUrl(ctx, uri)
            if (encoded == null) {
                _isUpdatingPhoto.value = false
                _errorMessage.value = "Não foi possível processar esta fotografia."
                return@launch
            }
            repository.updateProfilePhoto(encoded)
                .onSuccess {
                    _socialNotice.value = "Fotografia de perfil atualizada!"
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Erro ao guardar a fotografia."
                }
            _isUpdatingPhoto.value = false
        }
    }

    fun sendChatMessage(text: String) {
        val match = activeMatch.value ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        val mySlot = match.parsedSlots().firstOrNull { it.uid == currentUserId }
        val myColor = mySlot?.color ?: PlayerColor.RED
        val myName = mySlot?.name?.takeIf { it.isNotBlank() } ?: currentUserName
        viewModelScope.launch {
            repository.sendRoomMessage(match, myName, myColor, clean)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível enviar a mensagem."
                }
        }
    }

    fun sendEmojiReaction(emoji: TableEmojiReaction) {
        val match = activeMatch.value ?: return
        val mySlot = match.parsedSlots().firstOrNull { it.uid == currentUserId }
        val myColor = mySlot?.color ?: PlayerColor.RED
        val myName = mySlot?.name?.takeIf { it.isNotBlank() } ?: currentUserName
        viewModelScope.launch {
            repository.sendRoomReaction(match, myName, myColor, emoji.id)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível enviar a reação."
                }
        }
    }

    fun sendFriendRequestToTablePlayer(targetUid: String, targetName: String) {
        if (targetUid.isBlank() || targetUid == currentUserId) return
        val profile = _roomMemberProfiles.value[targetUid] ?: PlayerDirectoryEntry(
            userId = targetUid,
            displayName = targetName.ifBlank { "Jogador" },
            displayNameLower = targetName.lowercase()
        )
        sendFriendRequest(profile)
    }

    fun requestRematch() {
        val match = activeMatch.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            repository.requestOrJoinRematch(match, currentUserName)
                .onSuccess { newMatchId ->
                    _activeMatchId.value = newMatchId
                    _socialNotice.value = "Sala de revanche pronta! Convida ou aguarda os oponentes."
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível abrir a revanche."
                }
            _isBusy.value = false
        }
    }

    fun setVoiceForeground(visible: Boolean) {
        autoMoveForeground.value = visible
        val manager = liveVoiceManager ?: return
        val changed = voiceForeground.value != visible
        voiceForeground.value = visible
        if (!visible) {
            // Preserve full shutdown on lock, background and exit. Never capture audio in background.
            manager.stop()
            if (changed) Log.i("NTEVoice", "Voice foreground paused")
        } else if (changed) {
            // Start immediately from the current room; the existing flow still observes future changes.
            Log.i("NTEVoice", "Voice foreground resumed")
            val match = activeMatch.value
            manager.updateRoom(match?.takeIf { it.id == _activeMatchId.value })
        }
    }

    fun startVoiceRecording() {
        liveVoiceManager?.let {
            if (!it.openMic()) _errorMessage.value = "Voz em direto indisponível. Aguarda a ligação de outro jogador."
            return
        }
        val started = voiceManager.startRecording(onMaxDurationReached = {
            stopAndSendVoiceRecording()
        })
        if (!started) {
            _errorMessage.value = "Não foi possível ativar o microfone."
        }
    }

    fun stopAndSendVoiceRecording() {
        liveVoiceManager?.let { it.closeMic(); return }
        val match = activeMatch.value ?: run {
            voiceManager.cancelRecording()
            return
        }
        viewModelScope.launch {
            val result = voiceManager.stopRecordingAndEncode() ?: return@launch
            val mySlot = match.parsedSlots().firstOrNull { it.uid == currentUserId }
            val myName = mySlot?.name?.takeIf { it.isNotBlank() } ?: currentUserName
            repository.sendRoomVoiceClip(match, myName, result.first, result.second)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Erro ao enviar áudio."
                }
        }
    }

    fun cancelVoiceRecording() {
        liveVoiceManager?.let { it.closeMic(); return }
        voiceManager.cancelRecording()
    }

    fun toggleVoiceSpeaker() {
        val next = !_voiceSpeakerEnabled.value
        _voiceSpeakerEnabled.value = next
        liveVoiceManager?.let { it.setSpeaker(next); return }
        voiceManager.speakerEnabled = next
        if (!next) {
            voiceManager.stopPlayback()
        }
    }

    fun setSelectedStakeChips(stake: Long) {
        if (stake in OnlineMatchRepository.ALLOWED_STAKES) {
            _selectedStakeChips.value = stake
        }
    }

    fun claimDailyFreeChips() {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            repository.claimDailyFreeChips()
                .onSuccess { awarded ->
                    _socialNotice.value = "Bónus diário recebido: +$awarded fichas virtuais!"
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível reclamar o bónus."
                }
            _isBusy.value = false
        }
    }

    fun loadAdminPlayers(query: String = _adminSearchQuery.value) {
        if (!isAdmin) return
        adminSearchJob?.cancel()
        adminSearchJob = viewModelScope.launch {
            _isAdminBusy.value = true
            repository.adminSearchPlayers(query)
                .onSuccess { list ->
                    _adminPlayers.value = list
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Erro ao carregar lista de jogadores."
                }
            _isAdminBusy.value = false
        }
    }

    fun onAdminSearchQueryChange(query: String) {
        _adminSearchQuery.value = query
        if (!isAdmin) return
        adminSearchJob?.cancel()
        adminSearchJob = viewModelScope.launch {
            delay(250)
            loadAdminPlayers(query)
        }
    }

    fun adminAdjustPlayerChips(target: PlayerDirectoryEntry, delta: Long) {
        if (!isAdmin || target.userId.isBlank() || delta == 0L) return
        viewModelScope.launch {
            _isAdminBusy.value = true
            _errorMessage.value = null
            repository.adminAdjustPlayerChips(target.userId, delta)
                .onSuccess { newBalance ->
                    _adminPlayers.value = _adminPlayers.value.map { entry ->
                        if (entry.userId == target.userId) entry.copy(chips = newBalance) else entry
                    }
                    val sign = if (delta > 0) "+$delta" else "$delta"
                    _socialNotice.value = "${target.displayName}: $sign fichas (saldo: $newBalance)."
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Erro ao atualizar fichas."
                }
            _isAdminBusy.value = false
        }
    }

    private var socialNoticeJob: Job? = null

    private fun postSocialNotice(message: String) {
        socialNoticeJob?.cancel()
        _socialNotice.value = message
        socialNoticeJob = viewModelScope.launch {
            delay(3500L)
            if (_socialNotice.value == message) {
                _socialNotice.value = null
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearSocialNotice() {
        socialNoticeJob?.cancel()
        _socialNotice.value = null
    }

    fun onPlayerSearchQueryChange(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _playerSearchResults.value = emptyList()
            _isSearchingPlayers.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _isSearchingPlayers.value = true
            delay(250)
            val res = repository.searchPlayers(trimmed, currentUserId)
            _isSearchingPlayers.value = false
            res.onSuccess { list ->
                _playerSearchResults.value = list
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Erro ao procurar jogadores."
            }
        }
    }

    fun sendFriendRequest(target: PlayerDirectoryEntry) {
        viewModelScope.launch {
            _errorMessage.value = null
            repository.sendFriendRequest(target, currentUserName)
                .onSuccess {
                    postSocialNotice("Solicitação enviada para ${target.displayName}!")
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível enviar a solicitação."
                }
        }
    }

    fun respondToFriendRequest(friendship: Friendship, accept: Boolean) {
        viewModelScope.launch {
            _errorMessage.value = null
            repository.respondToFriendRequest(friendship, accept, currentUserName)
                .onSuccess {
                    val other = friendship.otherUserName(currentUserId)
                    postSocialNotice(if (accept) "$other agora é teu amigo!" else "Solicitação recusada.")
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível responder à solicitação."
                }
        }
    }

    fun removeFriendship(pairId: String) {
        viewModelScope.launch {
            _errorMessage.value = null
            repository.removeFriendship(pairId)
                .onSuccess {
                    _socialNotice.value = "Amizade atualizada."
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Erro ao remover amizade."
                }
        }
    }

    fun inviteFriendToActiveMatch(friendUid: String, friendName: String) {
        val match = activeMatch.value ?: return
        viewModelScope.launch {
            _errorMessage.value = null
            repository.sendGameInvite(match, friendUid, friendName, currentUserName)
                .onSuccess {
                    _socialNotice.value = "Convite enviado para $friendName!"
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível enviar o convite."
                }
        }
    }

    fun inviteFriendWithQuickRoom(
        friendUid: String,
        friendName: String,
        rules: GameRules,
        onRoomReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val existingOpen = (myMatches.value as? UiState.Success)?.data
                ?.firstOrNull { it.status == "WAITING" && it.memberUids.size < 4 && friendUid !in it.memberUids }

            if (existingOpen != null) {
                val inv = repository.sendGameInvite(existingOpen, friendUid, friendName, currentUserName)
                _isBusy.value = false
                inv.onSuccess {
                    _activeMatchId.value = existingOpen.id
                    _socialNotice.value = "Convite enviado para $friendName (Sala ${existingOpen.inviteCode})!"
                    onRoomReady(existingOpen.id)
                }.onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível enviar o convite."
                }
            } else {
                val createdRes = repository.createMatchRoom(currentUserName, publicRoom = false, rules = rules)
                createdRes.onSuccess { matchId ->
                    val freshRes = repository.getMatchOnce(matchId)
                    if (freshRes != null) {
                        val inv = repository.sendGameInvite(freshRes, friendUid, friendName, currentUserName)
                        _isBusy.value = false
                        _activeMatchId.value = matchId
                        inv.onSuccess {
                            _socialNotice.value = "Sala criada e convite enviado para $friendName!"
                        }.onFailure { err ->
                            _errorMessage.value = err.localizedMessage ?: "Sala criada, mas falhou ao convidar."
                        }
                        onRoomReady(matchId)
                    } else {
                        _isBusy.value = false
                        _activeMatchId.value = matchId
                        _errorMessage.value = "Sala criada, mas não foi possível enviar o convite."
                        onRoomReady(matchId)
                    }
                }.onFailure { err ->
                    _isBusy.value = false
                    _errorMessage.value = err.localizedMessage ?: "Não foi possível criar a sala."
                }
            }
        }
    }

    fun respondToGameInvite(invite: GameInvite, accept: Boolean, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = repository.respondToGameInvite(invite, accept, currentUserName)
            _isBusy.value = false
            res.onSuccess { joinedMatchId ->
                if (joinedMatchId != null) {
                    _activeMatchId.value = joinedMatchId
                    onJoined(joinedMatchId)
                } else {
                    _socialNotice.value = "Convite recusado."
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Não foi possível entrar pelo convite."
            }
        }
    }

    fun openMatch(matchId: String) {
        _activeMatchId.value = matchId
    }

    fun closeMatchView() {
        val leaving = activeMatch.value
        if (leaving != null && (leaving.serverManagedRoom || leaving.isDuel) && leaving.status == "PLAYING") {
            viewModelScope.launch { repository.leaveOrCancelWaitingMatch(leaving) }
        }
        liveVoiceManager?.stop()
        botJob?.cancel()
        soundManager.updateFinalStretchTension(false)
        _activeMatchId.value = null
    }

    fun createRoom(
        publicRoom: Boolean,
        rules: GameRules,
        stakeChips: Long = _selectedStakeChips.value,
        duel: Boolean = false,
        hostColor: PlayerColor = PlayerColor.RED,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = repository.createMatchRoom(currentUserName, publicRoom, rules, stakeChips, duel, hostColor)
            _isBusy.value = false
            res.onSuccess { matchId ->
                _activeMatchId.value = matchId
                onCreated(matchId)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Não foi possível criar a sala."
            }
        }
    }

    fun joinByCode(code: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = repository.joinByInviteCode(code, currentUserName)
            _isBusy.value = false
            res.onSuccess { matchId ->
                _activeMatchId.value = matchId
                onJoined(matchId)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Código de convite inválido ou sala fechada."
            }
        }
    }

    fun joinPublicRoom(match: OnlineMatch, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = repository.joinPublicMatch(match, currentUserName)
            _isBusy.value = false
            res.onSuccess { matchId ->
                _activeMatchId.value = matchId
                onJoined(matchId)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Não foi possível entrar na sala."
            }
        }
    }

    fun toggleSeat(color: PlayerColor) {
        val match = activeMatch.value ?: return
        viewModelScope.launch {
            repository.toggleSeatBotOrOff(match, color).onFailure {
                _errorMessage.value = it.localizedMessage ?: "Erro ao configurar lugar."
            }
        }
    }

    fun startOnlineMatch() {
        val match = activeMatch.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.startOnlineMatch(match)
            _isBusy.value = false
            res.onFailure {
                _errorMessage.value = it.localizedMessage ?: "Não foi possível iniciar."
            }
        }
    }

    fun leaveWaitingRoom(onLeft: () -> Unit) {
        val match = activeMatch.value ?: run { onLeft(); return }
        if (match.status == "WAITING" &&
            match.hostUid == currentUserId &&
            match.stakeChips > 0L &&
            match.memberUids.size > 1
        ) {
            _activeMatchId.value = null
            _socialNotice.value = "A mesa continua aberta em 'As Tuas Salas Ativas'."
            onLeft()
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.leaveOrCancelWaitingMatch(match)
            _isBusy.value = false
            res.onSuccess {
                _activeMatchId.value = null
                onLeft()
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Não foi possível sair da sala."
            }
        }
    }

    fun onOnlineRollClicked() {
        val match = activeMatch.value ?: return
        val state = match.toGameState()
        if (match.status != "PLAYING" || state.phase != TurnPhase.WAITING_FOR_ROLL) return
        if (state.currentPlayer.uid != currentUserId) return
        if (_isRollingLocally.value || humanMoveInFlight.value) return

        _errorMessage.value = null
        clearSocialNotice()
        humanMoveInFlight.value = true
        viewModelScope.launch {
            try { performOnlineRoll(match, state) }
            finally { humanMoveInFlight.value = false }
        }
    }

    fun onOnlinePawnClicked(pawn: Pawn, dieIndex: Int? = null) {
        val match = activeMatch.value ?: return
        val state = match.toGameState()
        if (match.status != "PLAYING" || state.phase != TurnPhase.SELECTING_PAWN) return
        if (state.currentPlayer.uid != currentUserId || humanMoveInFlight.value) return
        val automatic = GameEngine.automaticMove(state)
        val chosenPawn = automatic?.pawn ?: pawn
        val requested = if (state.activeBonusStep != null) null else automatic?.dieIndex ?: dieIndex ?: state.selectedDieIndex
        val choice = GameEngine.legalChoicesForPawn(state, chosenPawn).firstOrNull { it.dieIndex == requested } ?: return
        _errorMessage.value = null
        clearSocialNotice()
        humanMoveInFlight.value = true
        viewModelScope.launch {
            try {
                performOnlineMove(match, state.copy(selectedDieIndex = choice.dieIndex ?: state.selectedDieIndex),
                    chosenPawn, isBot = false)
            } finally { humanMoveInFlight.value = false }
        }
    }

    fun onOnlineDieSelected(dieIndex: Int) {
        val match = activeMatch.value ?: return
        val state = match.toGameState()
        if (match.status != "PLAYING" || state.phase != TurnPhase.SELECTING_PAWN) return
        if (state.currentPlayer.uid != currentUserId || humanMoveInFlight.value) return
        if (state.pendingBonusSteps.isNotEmpty() || GameEngine.automaticMove(state) != null) return
        if (dieIndex !in state.remainingDieIndices || dieIndex == state.selectedDieIndex) return

        val mover = state.currentPlayer
        val dieVal = if (dieIndex == 1) state.diceValue2 else state.diceValue
        val movable = GameEngine.getMovablePawns(state.pawns, mover.color, dieVal, state.rules)
        if (movable.isEmpty()) {
            val updated = state.copy(
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = "O dado $dieVal não tem jogada possível agora.",
                    accentColor = mover.color
                )
            )
            humanMoveInFlight.value = true
            viewModelScope.launch {
                try { syncOnlineState(match, updated, null) } finally { humanMoveInFlight.value = false }
            }
            return
        }

        val updated = state.copy(
            selectedDieIndex = dieIndex,
            movablePawnKeys = movable.map { it.color to it.id }.toSet()
        )
        humanMoveInFlight.value = true
        viewModelScope.launch {
            try { syncOnlineState(match, updated, null) } finally { humanMoveInFlight.value = false }
        }
    }

    fun effectiveBoardState(match: OnlineMatch): GameState {
        val base = match.toGameState()
        return if (_isRollingLocally.value) {
            base.copy(
                phase = TurnPhase.ROLLING_DICE,
                diceValue = _localRollDice.value,
                diceValue2 = _localRollDice2.value
            )
        } else {
            base
        }
    }

    private fun scheduleHostBotTurn(match: OnlineMatch) {
        botJob?.cancel()
        botJob = viewModelScope.launch {
            delay(750)
            val latest = activeMatch.value ?: return@launch
            val state = latest.toGameState()
            if (latest.status != "PLAYING" || state.currentPlayer.control != PlayerControl.BOT) return@launch
            when (state.phase) {
                TurnPhase.WAITING_FOR_ROLL -> performOnlineRoll(latest, state, isBot = true)
                TurnPhase.SELECTING_PAWN -> {
                    val activeBonus = state.activeBonusStep
                    if (activeBonus != null) {
                        val bonusPawn = GameEngine.chooseBestBotPawn(state)
                            ?: GameEngine.getMovablePawns(state.pawns, state.currentPlayer.color, activeBonus, state.rules).firstOrNull()
                        if (bonusPawn != null) {
                            performOnlineMove(latest, state, bonusPawn, isBot = true)
                        } else {
                            val nextIdx = GameEngine.nextActiveTurnIndex(state)
                            syncOnlineState(
                                latest,
                                state.copy(
                                    currentTurnIndex = nextIdx,
                                    consecutiveSixes = 0,
                                    remainingDieIndices = emptyList(),
                                    selectedDieIndex = 0,
                                    pendingBonusTurn = false,
                                    pendingBonusSteps = emptyList(),
                                    phase = TurnPhase.WAITING_FOR_ROLL,
                                    movablePawnKeys = emptySet()
                                ),
                                null
                            )
                        }
                    } else {
                        val botMove = GameEngine.chooseBestBotMove(state)
                        val chosenIdx = botMove?.first ?: state.selectedDieIndex
                        val chosenPawn = botMove?.second
                            ?: GameEngine.getMovablePawns(state.pawns, state.currentPlayer.color, state.activeDice, state.rules).firstOrNull()
                        if (chosenPawn != null) {
                            performOnlineMove(latest, state.copy(selectedDieIndex = chosenIdx), chosenPawn, isBot = true)
                        } else {
                            val nextIdx = GameEngine.nextActiveTurnIndex(state)
                            syncOnlineState(
                                latest,
                                state.copy(
                                    currentTurnIndex = nextIdx,
                                    consecutiveSixes = 0,
                                    remainingDieIndices = emptyList(),
                                    selectedDieIndex = 0,
                                    pendingBonusTurn = false,
                                    pendingBonusSteps = emptyList(),
                                    phase = TurnPhase.WAITING_FOR_ROLL,
                                    movablePawnKeys = emptySet()
                                ),
                                null
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private suspend fun performOnlineRoll(match: OnlineMatch, state: GameState, isBot: Boolean = false) {
        _isRollingLocally.value = true
        soundManager.playDiceRoll()
        repeat(6) {
            _localRollDice.value = Random.nextInt(1, 7)
            _localRollDice2.value = Random.nextInt(1, 7)
            delay(65)
        }
        val d1 = Random.nextInt(1, 7)
        val d2 = Random.nextInt(1, 7)
        _localRollDice.value = d1
        _localRollDice2.value = d2
        _isRollingLocally.value = false

        val isDoubles = d1 == d2
        val mover = state.currentPlayer
        if (isDoubles && state.consecutiveSixes >= 2) {
            val lostPawn = GameEngine.thirdDoublePenaltyPawn(state.pawns, mover.color)
            val nextIdx = GameEngine.nextActiveTurnIndex(state)
            val updated = state.copy(
                diceValue = d1,
                diceValue2 = d2,
                remainingDieIndices = emptyList(),
                selectedDieIndex = 0,
                pendingBonusTurn = false,
                pendingBonusSteps = emptyList(),
                consecutiveSixes = 0,
                currentTurnIndex = nextIdx,
                phase = TurnPhase.WAITING_FOR_ROLL,
                movablePawnKeys = emptySet(),
                pawns = GameEngine.applyThirdDoublePenalty(state.pawns, mover.color),
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = if (lostPawn != null) "Três duplas! ${mover.name} perdeu a vez e o peão avançado regressou à base."
                        else "Três duplas! ${mover.name} perdeu a vez — não te errites!",
                    accentColor = mover.color
                )
            )
            syncOnlineState(match, updated, null)
            return
        }

        val initialRemaining = listOf(0, 1)
        val playableIdx = GameEngine.choosePlayableDieIndex(
            pawns = state.pawns,
            color = mover.color,
            dice1 = d1,
            dice2 = d2,
            remainingDieIndices = initialRemaining,
            preferredIndex = 0,
            rules = state.rules
        )
        if (playableIdx == null) {
            val nextIdx = GameEngine.nextActiveTurnIndex(state)
            val updated = state.copy(
                diceValue = d1,
                diceValue2 = d2,
                remainingDieIndices = emptyList(),
                selectedDieIndex = 0,
                pendingBonusTurn = false,
                pendingBonusSteps = emptyList(),
                consecutiveSixes = 0,
                currentTurnIndex = nextIdx,
                phase = TurnPhase.WAITING_FOR_ROLL,
                movablePawnKeys = emptySet(),
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = "${mover.name} tirou $d1 e $d2 — sem jogada possível!",
                    accentColor = mover.color
                )
            )
            syncOnlineState(match, updated, null)
            return
        }

        val activeVal = if (playableIdx == 1) d2 else d1
        val movable = GameEngine.getMovablePawns(state.pawns, mover.color, activeVal, state.rules)
        val stateAfterRoll = state.copy(
            diceValue = d1,
            diceValue2 = d2,
            remainingDieIndices = initialRemaining,
            selectedDieIndex = playableIdx,
            pendingBonusTurn = isDoubles,
            pendingBonusSteps = emptyList(),
            consecutiveSixes = if (isDoubles) state.consecutiveSixes + 1 else 0,
            phase = TurnPhase.SELECTING_PAWN,
            movablePawnKeys = movable.map { it.color to it.id }.toSet(),
            eventBanner = if (isDoubles) {
                com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = "${mover.name} tirou par de $d1! Tem jogada extra!",
                    accentColor = mover.color
                )
            } else {
                state.eventBanner
            }
        )

        if (isBot) {
            delay(350)
            val botMove = GameEngine.chooseBestBotMove(stateAfterRoll)
            val chosenIdx = botMove?.first ?: playableIdx
            val chosenPawn = botMove?.second ?: movable.first()
            performOnlineMove(match, stateAfterRoll.copy(selectedDieIndex = chosenIdx), chosenPawn, isBot = true)
        } else {
            syncOnlineState(match, stateAfterRoll, null)
        }
    }

    private suspend fun performOnlineMove(
        match: OnlineMatch,
        state: GameState,
        pawn: Pawn,
        isBot: Boolean
    ) {
        val mover = state.currentPlayer
        val activeBonus = state.activeBonusStep
        val usedDieIndex = state.selectedDieIndex
        val dice = if (usedDieIndex == 1) state.diceValue2 else state.diceValue
        val steps = activeBonus ?: dice
        if (pawn !in state.pawns || pawn.color != mover.color ||
            !GameEngine.canPawnMove(pawn, steps, state.rules, state.pawns)) return
        val targetProgress = GameEngine.computeTargetProgress(pawn.progress, steps)

        soundManager.playPawnHop(1)
        val movedPawns = state.pawns.map {
            if (it.color == pawn.color && it.id == pawn.id) it.copy(progress = targetProgress) else it
        }

        val captured = GameEngine.findCapturedPawns(
            moverColor = pawn.color,
            targetProgress = targetProgress,
            allPawns = movedPawns,
            rules = state.rules
        )

        var bannerMsg = if (activeBonus != null) {
            "${mover.name} avançou +$activeBonus casas de bónus!"
        } else {
            "${mover.name} jogou $dice."
        }
        var isCapture = false

        val pawnsAfterCapture = if (captured.isNotEmpty()) {
            val capturedKeys = captured.map { it.color to it.id }.toSet()
            val victimColor = captured.first().color
            val victimName = state.players.firstOrNull { it.color == victimColor }?.name ?: victimColor.defaultName
            bannerMsg = GameEngine.buildCaptureMessage(mover.name, victimName, targetProgress + steps)
            isCapture = true
            // Capture sound is sequenced by AutoBoardReactions (NTE 156).
            movedPawns.map { if ((it.color to it.id) in capturedKeys) it.copy(progress = -1) else it }
        } else {
            movedPawns
        }

        val reachedGoal = targetProgress == GameEngine.GOAL_PROGRESS
        if (reachedGoal) {
            soundManager.playGoalReached()
            if (!isCapture) {
                bannerMsg = "${mover.name} entrou no centro! (+${GameEngine.GOAL_BONUS_STEPS} casas)"
            }
        }

        val moverFinishedAll = pawnsAfterCapture.count { it.color == mover.color && it.isFinished } == 4
        val updatedFinished = if (moverFinishedAll && mover.color !in state.finishedOrder) {
            state.finishedOrder + mover.color
        } else {
            state.finishedOrder
        }

        if (moverFinishedAll) {
            val winnerUid = mover.uid.takeIf { it.isNotBlank() }
            val finalState = state.copy(
                pawns = pawnsAfterCapture,
                finishedOrder = updatedFinished,
                remainingDieIndices = emptyList(),
                selectedDieIndex = 0,
                pendingBonusTurn = false,
                pendingBonusSteps = emptyList(),
                phase = TurnPhase.GAME_OVER,
                movablePawnKeys = emptySet(),
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = "${mover.name} venceu a partida online!",
                    accentColor = mover.color,
                    isCapture = false
                )
            )
            syncOnlineState(match, finalState, winnerUid)
            return
        }

        val remainingAfterDie = if (activeBonus != null) {
            state.remainingDieIndices
        } else {
            state.remainingDieIndices.filter { it != usedDieIndex }
        }

        val addedBonusSteps = buildList {
            if (captured.isNotEmpty() && state.rules.bonusOnCapture) {
                add(GameEngine.CAPTURE_BONUS_STEPS)
            }
            if (reachedGoal) {
                add(GameEngine.GOAL_BONUS_STEPS)
            }
        }
        val rawBonusQueue = (if (activeBonus != null) state.pendingBonusSteps.drop(1) else state.pendingBonusSteps) + addedBonusSteps
        val runnableQueue = rawBonusQueue.dropWhile { step ->
            GameEngine.getMovablePawns(pawnsAfterCapture, mover.color, step, state.rules).isEmpty()
        }

        if (runnableQueue.isNotEmpty()) {
            val nextBonus = runnableQueue.first()
            val bonusMovable = GameEngine.getMovablePawns(pawnsAfterCapture, mover.color, nextBonus, state.rules)
            val bonusBanner = when {
                isCapture -> "$bannerMsg Avança +$nextBonus com um peão à tua escolha!"
                reachedGoal -> "${mover.name} entrou no centro! Escolhe um peão para andar +$nextBonus casas!"
                else -> "${mover.name} tem bónus +$nextBonus! Escolhe um peão."
            }
            val bonusState = state.copy(
                pawns = pawnsAfterCapture,
                finishedOrder = updatedFinished,
                remainingDieIndices = remainingAfterDie,
                pendingBonusSteps = runnableQueue,
                phase = TurnPhase.SELECTING_PAWN,
                movablePawnKeys = bonusMovable.map { it.color to it.id }.toSet(),
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = bonusBanner,
                    accentColor = mover.color,
                    isCapture = isCapture
                )
            )
            if (isBot) {
                delay(380)
                val botChoice = GameEngine.chooseBestBotPawn(bonusState) ?: bonusMovable.first()
                performOnlineMove(match, bonusState, botChoice, isBot = true)
            } else {
                syncOnlineState(match, bonusState, null)
            }
            return
        }

        val bonusExtraRoll = state.pendingBonusTurn
        val nextPlayableIdx = GameEngine.choosePlayableDieIndex(
            pawns = pawnsAfterCapture,
            color = mover.color,
            dice1 = state.diceValue,
            dice2 = state.diceValue2,
            remainingDieIndices = remainingAfterDie,
            preferredIndex = remainingAfterDie.firstOrNull() ?: 0,
            rules = state.rules
        )

        if (nextPlayableIdx != null) {
            val nextDieVal = if (nextPlayableIdx == 1) state.diceValue2 else state.diceValue
            val nextMovable = GameEngine.getMovablePawns(pawnsAfterCapture, mover.color, nextDieVal, state.rules)
            val midTurnState = state.copy(
                pawns = pawnsAfterCapture,
                finishedOrder = updatedFinished,
                remainingDieIndices = remainingAfterDie,
                selectedDieIndex = nextPlayableIdx,
                pendingBonusTurn = bonusExtraRoll,
                pendingBonusSteps = emptyList(),
                phase = TurnPhase.SELECTING_PAWN,
                movablePawnKeys = nextMovable.map { it.color to it.id }.toSet(),
                eventBanner = com.example.game.EventBanner(
                    id = System.nanoTime(),
                    message = bannerMsg,
                    accentColor = mover.color,
                    isCapture = isCapture
                )
            )
            if (isBot) {
                delay(380)
                val botChoice = GameEngine.chooseBestBotPawn(midTurnState) ?: nextMovable.first()
                performOnlineMove(match, midTurnState, botChoice, isBot = true)
            } else {
                syncOnlineState(match, midTurnState, null)
            }
            return
        }

        val nextTurnIdx = if (bonusExtraRoll) state.currentTurnIndex else GameEngine.nextActiveTurnIndex(state)
        val nextSixes = if (bonusExtraRoll) state.consecutiveSixes else 0

        if (bonusExtraRoll && !isCapture && !reachedGoal) {
            bannerMsg = "${mover.name} ganhou jogada extra!"
        }

        val syncedState = state.copy(
            pawns = pawnsAfterCapture,
            finishedOrder = updatedFinished,
            currentTurnIndex = nextTurnIdx,
            consecutiveSixes = nextSixes,
            remainingDieIndices = emptyList(),
            selectedDieIndex = 0,
            pendingBonusTurn = false,
            pendingBonusSteps = emptyList(),
            phase = TurnPhase.WAITING_FOR_ROLL,
            movablePawnKeys = emptySet(),
            eventBanner = com.example.game.EventBanner(
                id = System.nanoTime(),
                message = bannerMsg,
                accentColor = mover.color,
                isCapture = isCapture
            )
        )
        syncOnlineState(match, syncedState, null)
    }

    private suspend fun syncOnlineState(expected: OnlineMatch, next: GameState, winnerUid: String?) {
        repository.syncGameState(expected.id, next, winnerUid, expectedMatch = expected).onFailure {
            _errorMessage.value = it.localizedMessage ?: "A partida foi atualizada. Confirma a jogada novamente."
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    override fun onCleared() {
        roomProfileJob?.cancel()
        liveVoiceManager?.release()
        soundManager.release()
        voiceManager.release()
        super.onCleared()
    }

    private companion object {
        const val TAG = "OnlineVM"
    }
}
