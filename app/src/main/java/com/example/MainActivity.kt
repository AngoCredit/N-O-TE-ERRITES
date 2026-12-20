package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.notifications.GameNotifications
import com.example.notifications.NotificationPreference
import com.example.campaigns.LobbyCampaigns
import com.example.challenge.ChallengeScreen
import com.example.ui.components.EmojiSoundHost
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
// NTE_CAMPAIGNS_140
import com.example.data.OnlineMatchRepository
import com.example.data.PlayerDirectoryEntry
import com.example.ui.GameViewModel
import com.example.ui.OnlineViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.NteAccountGate
import com.example.ui.screens.GameScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.OnlineRoomScreen
import com.example.ui.screens.PromoVideoScreen
import com.example.ui.theme.BrassGold
import com.example.ui.theme.NaoTeErritesTheme
import com.example.ui.theme.WoodDark
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ROUTE_CHALLENGE = "challenge_151"
const val ROUTE_LOBBY = "lobby"
const val ROUTE_GAME = "game"
const val ROUTE_ONLINE_ROOM = "online_room"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NaoTeErritesTheme {
                NaoTeErritesRoot()
            }
        }
    }
}

@Composable
fun NaoTeErritesRoot() {
    val authStateFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authStateFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            NteAccountGate(user) { readyUser -> AuthenticatedApp(user = readyUser) }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    user: FirebaseUser,
    gameViewModel: GameViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val displayName = remember(user.uid, user.displayName, user.email) {
        (user.displayName ?: user.email?.substringBefore("@") ?: "Jogador")
            .trim()
            .ifBlank { "Jogador" }
            .take(14)
    }

    val isAdmin = remember(user.uid, user.email, user.isEmailVerified) {
        user.email.equals(OnlineMatchRepository.ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    val onlineViewModel: OnlineViewModel = viewModel(
        key = "${user.uid}_$isAdmin",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                OnlineViewModel(
                    repository = OnlineMatchRepository(FirebaseFirestore.getInstance(dbId)),
                    currentUserId = user.uid,
                    currentUserName = displayName,
                    isAdmin = isAdmin,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val lobbyPlayers by gameViewModel.lobbyPlayers.collectAsStateWithLifecycle()
    val lobbyRules by gameViewModel.lobbyRules.collectAsStateWithLifecycle()
    val soundEnabled by gameViewModel.soundEnabled.collectAsStateWithLifecycle()
    val overview by gameViewModel.persistentOverview.collectAsStateWithLifecycle()
    val promoSeenUids by gameViewModel.promoSeenUids.collectAsStateWithLifecycle()
    val gameState by gameViewModel.gameState.collectAsStateWithLifecycle()

    val userProfileState by onlineViewModel.userProfile.collectAsStateWithLifecycle()
    // Reuse the signed-in user's existing live profile; never use the room pot
    // or an opponent's public profile as this player's wallet.
    val matchWalletChips = (userProfileState as? com.example.ui.UiState.Success)?.data?.chips?.takeIf { it >= 0L }
    val myPlayerProfile by onlineViewModel.myPlayerProfile.collectAsStateWithLifecycle()
    val friendProfilesMap by onlineViewModel.friendProfilesMap.collectAsStateWithLifecycle()
    val onlinePlayersCount by onlineViewModel.onlinePlayersCount.collectAsStateWithLifecycle()
    val isUpdatingPhoto by onlineViewModel.isUpdatingPhoto.collectAsStateWithLifecycle()
    val waitingPublicRoomsState by onlineViewModel.waitingPublicRooms.collectAsStateWithLifecycle()
    val myMatchesState by onlineViewModel.myMatches.collectAsStateWithLifecycle()
    val friendshipsState by onlineViewModel.friendships.collectAsStateWithLifecycle()
    val incomingInvitesState by onlineViewModel.incomingInvites.collectAsStateWithLifecycle()
    val sentInvites by onlineViewModel.sentInvites.collectAsStateWithLifecycle()
    val recentPlayers by onlineViewModel.recentPlayers.collectAsStateWithLifecycle()
    val searchQuery by onlineViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by onlineViewModel.playerSearchResults.collectAsStateWithLifecycle()
    val isSearchingPlayers by onlineViewModel.isSearchingPlayers.collectAsStateWithLifecycle()
    val activeMatch by onlineViewModel.activeMatch.collectAsStateWithLifecycle()
    val roomMemberProfiles by onlineViewModel.roomMemberProfiles.collectAsStateWithLifecycle()
    val roomMessages by onlineViewModel.roomMessages.collectAsStateWithLifecycle()
    val activeEmojiBursts by onlineViewModel.activeEmojiBursts.collectAsStateWithLifecycle()
    val isMicRecording by onlineViewModel.isMicRecording.collectAsStateWithLifecycle()
    val micLevel by onlineViewModel.micLevel.collectAsStateWithLifecycle()
    val activeSpeakerUid by onlineViewModel.activeSpeakerUid.collectAsStateWithLifecycle()
    val activeSpeakerName by onlineViewModel.activeSpeakerName.collectAsStateWithLifecycle()
    val voiceSpeakerEnabled by onlineViewModel.voiceSpeakerEnabled.collectAsStateWithLifecycle()
    val selectedStakeChips by onlineViewModel.selectedStakeChips.collectAsStateWithLifecycle()
    val adminSearchQuery by onlineViewModel.adminSearchQuery.collectAsStateWithLifecycle()
    val adminPlayers by onlineViewModel.adminPlayers.collectAsStateWithLifecycle()
    val isAdminBusy by onlineViewModel.isAdminBusy.collectAsStateWithLifecycle()
    val onlineBusy by onlineViewModel.isBusy.collectAsStateWithLifecycle()
    val onlineError by onlineViewModel.errorMessage.collectAsStateWithLifecycle()
    val socialNotice by onlineViewModel.socialNotice.collectAsStateWithLifecycle()

    LaunchedEffect(user.uid) {
        onlineViewModel.syncUserProfile(user)
        while (true) {
            delay(45_000L)
            onlineViewModel.sendPresenceHeartbeat(true)
        }
    }

    LaunchedEffect(soundEnabled) {
        onlineViewModel.setSoundEnabled(soundEnabled)
    }

    val seenSet = promoSeenUids
    if (seenSet == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WoodDark),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = BrassGold)
        }
        return
    }

    if (user.uid !in seenSet) {
        PromoVideoScreen(
            onPromoCompleted = {
                gameViewModel.markPromoSeen(user.uid)
            }
        )
        return
    }

    val navController = rememberNavController()

    EmojiSoundHost(enabled = soundEnabled) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_LOBBY
    ) {
        composable(ROUTE_LOBBY) {
            Column(Modifier.fillMaxSize()) {
              LobbyCampaigns(user.uid)
              Button(onClick = { navController.navigate(ROUTE_CHALLENGE) },
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                  Text("⏱ Tempo é dinheiro · teste privado")
              }
              Box(Modifier.weight(1f)) {
                LobbyScreen(
                currentUserId = user.uid,
                userName = displayName,
                isAdmin = isAdmin,
                userProfileState = userProfileState,
                myPlayerProfile = myPlayerProfile,
                friendProfilesMap = friendProfilesMap,
                onlinePlayersCount = onlinePlayersCount,
                isUpdatingPhoto = isUpdatingPhoto,
                waitingPublicRoomsState = waitingPublicRoomsState,
                myMatchesState = myMatchesState,
                friendshipsState = friendshipsState,
                incomingInvitesState = incomingInvitesState,
                recentPlayers = recentPlayers,
                searchQuery = searchQuery,
                searchResults = searchResults,
                isSearchingPlayers = isSearchingPlayers,
                selectedStakeChips = selectedStakeChips,
                adminSearchQuery = adminSearchQuery,
                adminPlayers = adminPlayers,
                isAdminBusy = isAdminBusy,
                onlineBusy = onlineBusy,
                onlineError = onlineError,
                socialNotice = socialNotice,
                onDismissOnlineError = onlineViewModel::clearError,
                onDismissSocialNotice = onlineViewModel::clearSocialNotice,
                onUpdateProfilePhoto = onlineViewModel::updateProfilePhoto,
                onSelectStakeChips = onlineViewModel::setSelectedStakeChips,
                onClaimDailyBonus = onlineViewModel::claimDailyFreeChips,
                onOpenAdminPanel = { onlineViewModel.loadAdminPlayers() },
                onAdminSearchQueryChange = onlineViewModel::onAdminSearchQueryChange,
                onAdminAdjustChips = onlineViewModel::adminAdjustPlayerChips,
                onSearchQueryChange = onlineViewModel::onPlayerSearchQueryChange,
                onSendFriendRequest = onlineViewModel::sendFriendRequest,
                onRespondFriendRequest = onlineViewModel::respondToFriendRequest,
                onRemoveFriendship = onlineViewModel::removeFriendship,
                onInviteFriendToPlay = { friendUid, friendName ->
                    onlineViewModel.inviteFriendWithQuickRoom(friendUid, friendName, lobbyRules) {
                        navController.navigate(ROUTE_ONLINE_ROOM)
                    }
                },
                onRespondGameInvite = { invite, accept ->
                    onlineViewModel.respondToGameInvite(invite, accept) {
                        navController.navigate(ROUTE_ONLINE_ROOM)
                    }
                },
                onCreateOnlineRoom = { publicRoom, stake, duel, hostColor ->
                    onlineViewModel.createRoom(publicRoom, lobbyRules, stake, duel, hostColor) {
                        navController.navigate(ROUTE_ONLINE_ROOM)
                    }
                },
                onJoinByCode = { code ->
                    onlineViewModel.joinByCode(code) {
                        navController.navigate(ROUTE_ONLINE_ROOM)
                    }
                },
                onJoinPublicRoom = { match ->
                    onlineViewModel.joinPublicRoom(match) {
                        navController.navigate(ROUTE_ONLINE_ROOM)
                    }
                },
                onOpenMyMatch = { matchId ->
                    onlineViewModel.openMatch(matchId)
                    navController.navigate(ROUTE_ONLINE_ROOM)
                },
                onSignOut = {
                    scope.launch {
                        GameNotifications.disable(context.applicationContext, user.uid)
                        onlineViewModel.markOfflineBeforeSignOut()
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                },
                players = lobbyPlayers,
                rules = lobbyRules,
                soundEnabled = soundEnabled,
                overview = overview,
                onUpdateControl = gameViewModel::updatePlayerControl,
                onUpdateName = gameViewModel::updatePlayerName,
                onApplyPreset = gameViewModel::applyQuickPreset,
                onUpdateRules = gameViewModel::updateRules,
                onToggleSound = gameViewModel::toggleSound,
                onStartLocalMatch = {
                    gameViewModel.startNewMatch()
                    navController.navigate(ROUTE_GAME)
                },
                notificationControl = { NotificationPreference(user.uid, user.isEmailVerified, compact = true) }
                )
              }
            }
        }

        composable(ROUTE_CHALLENGE) {
            ChallengeScreen(user = user, onBack = { navController.popBackStack(ROUTE_LOBBY, inclusive = false) },
                soundEnabled = soundEnabled, onToggleSound = gameViewModel::toggleSound, walletChips = matchWalletChips)
        }

        composable(ROUTE_GAME) {
            GameScreen(
                state = gameState,
                walletChips = matchWalletChips,
                localPhotoUrl = com.example.ui.components.safeAvatarPhoto(
                    (userProfileState as? com.example.ui.UiState.Success)?.data?.photoUrl
                ) ?: com.example.ui.components.safeAvatarPhoto(myPlayerProfile?.photoUrl) ?: user.photoUrl?.toString(),
                soundEnabled = soundEnabled,
                onRollClick = gameViewModel::onHumanRollClicked,
                onSelectDie = gameViewModel::onHumanDieSelected,
                onPawnClick = gameViewModel::onHumanPawnClicked,
                onToggleSound = gameViewModel::toggleSound,
                onRestartMatch = gameViewModel::startNewMatch,
                onExitToLobby = {
                    gameViewModel.stopTensionMusic()
                    navController.popBackStack(ROUTE_LOBBY, inclusive = false)
                }
            )
        }

        composable(ROUTE_ONLINE_ROOM) {
            val owner = LocalLifecycleOwner.current
            DisposableEffect(onlineViewModel, owner) {
                val lifecycle = owner.lifecycle
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> onlineViewModel.setVoiceForeground(true)
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY ->
                            onlineViewModel.setVoiceForeground(false)
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onlineViewModel.setVoiceForeground(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                onDispose {
                    lifecycle.removeObserver(observer)
                    onlineViewModel.setVoiceForeground(false)
                }
            }
            val boardState = activeMatch?.let { onlineViewModel.effectiveBoardState(it) }
            val savedOwnPhoto = (userProfileState as? com.example.ui.UiState.Success)?.data?.photoUrl
            val ownEntry = roomMemberProfiles[user.uid] ?: myPlayerProfile
                ?: PlayerDirectoryEntry(userId = user.uid, displayName = displayName)
            val ownPhoto = com.example.ui.components.safeAvatarPhoto(savedOwnPhoto)
                ?: com.example.ui.components.safeAvatarPhoto(ownEntry.photoUrl) ?: user.photoUrl?.toString()
            val visibleRoomProfiles = roomMemberProfiles + (user.uid to ownEntry.copy(photoUrl = ownPhoto))

            OnlineRoomScreen(
                match = activeMatch,
                walletChips = matchWalletChips,
                duelHistoryMatches = (myMatchesState as? com.example.ui.UiState.Success)?.data,
                boardState = boardState,
                currentUserId = user.uid,
                friendshipsState = friendshipsState,
                friendProfilesMap = friendProfilesMap,
                roomMemberProfiles = visibleRoomProfiles,
                roomMessages = roomMessages,
                activeEmojiBursts = activeEmojiBursts,
                sentInvites = sentInvites,
                socialNotice = socialNotice,
                soundEnabled = soundEnabled,
                isBusy = onlineBusy,
                errorMessage = onlineError,
                isMicRecording = isMicRecording,
                micLevel = micLevel,
                activeSpeakerUid = activeSpeakerUid,
                activeSpeakerName = activeSpeakerName,
                voiceSpeakerEnabled = voiceSpeakerEnabled,
                onInviteFriend = onlineViewModel::inviteFriendToActiveMatch,
                onSendFriendRequestToPlayer = onlineViewModel::sendFriendRequestToTablePlayer,
                onRespondFriendRequest = onlineViewModel::respondToFriendRequest,
                onSendEmoji = onlineViewModel::sendEmojiReaction,
                onRequestRematch = onlineViewModel::requestRematch,
                onToggleSeat = onlineViewModel::toggleSeat,
                onStartMatch = onlineViewModel::startOnlineMatch,
                onLeaveWaitingRoom = {
                    onlineViewModel.leaveWaitingRoom {
                        navController.popBackStack(ROUTE_LOBBY, inclusive = false)
                    }
                },
                onRollClick = onlineViewModel::onOnlineRollClicked,
                onSelectDie = onlineViewModel::onOnlineDieSelected,
                onPawnClick = onlineViewModel::onOnlinePawnClicked,
                onToggleSound = gameViewModel::toggleSound,
                onSendChatMessage = onlineViewModel::sendChatMessage,
                onStartVoiceRecording = onlineViewModel::startVoiceRecording,
                onStopAndSendVoiceRecording = onlineViewModel::stopAndSendVoiceRecording,
                onCancelVoiceRecording = onlineViewModel::cancelVoiceRecording,
                onToggleVoiceSpeaker = onlineViewModel::toggleVoiceSpeaker,
                onBackToLobby = {
                    onlineViewModel.closeMatchView()
                    navController.popBackStack(ROUTE_LOBBY, inclusive = false)
                }
            )
        }
    }
    } // EmojiSoundHost
}
