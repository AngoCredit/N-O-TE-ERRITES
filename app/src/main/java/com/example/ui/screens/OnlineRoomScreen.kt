// NTE_VISUAL_131
package com.example.ui.screens

import com.example.ui.components.NteMatchWallet
import com.example.ui.components.NteVictoryMedallion
import com.example.ui.components.VictoryReactionBadge
import com.example.ui.components.nteResultGradient
import com.example.ui.components.nteTableGradient
import com.example.ui.components.NteDuelConnection
import com.example.ui.components.NteDuelHistory
import com.example.ui.components.NteDuelColorPicker
import com.example.data.isDuel
import com.example.data.serverManagedRoom
import com.example.ui.components.nteRoomPresenceNotice
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.Friendship
import com.example.data.GameInvite
import com.example.data.OnlineMatch
import com.example.data.PlayerDirectoryEntry
import com.example.data.RoomChatMessage
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.example.share.ApkShareHelper
import com.example.ui.UiState
import com.example.ui.components.ActiveEmojiBurst
import com.example.ui.components.BoardEmojiBurstOverlay
import com.example.ui.components.BoardWithModernEffects
import com.example.ui.components.DiceCupControl
import com.example.ui.components.rememberTableDieSelection
import com.example.ui.components.EmojiPickerToggleButton
import com.example.ui.components.InviteFriendsRoomCard
import com.example.ui.components.LudoBoardView
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.RoomChatDialog
import com.example.ui.components.RoomChatIconButton
import com.example.ui.components.RoomEmojiPickerBar
import com.example.ui.components.RoomVoiceBar
import com.example.ui.components.RulesDialog
import com.example.ui.components.TableEmojiReaction
import com.example.ui.components.formatChips
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import com.example.ui.theme.FeltEmeraldLight
import com.example.ui.theme.MutedTanText
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated
import com.example.ui.theme.WoodSurface
import kotlinx.coroutines.launch

@Composable
fun OnlineRoomScreen(
    match: OnlineMatch?,
    duelHistoryMatches: List<OnlineMatch>?,
    boardState: GameState?,
    currentUserId: String,
    friendshipsState: UiState<List<Friendship>>,
    friendProfilesMap: Map<String, PlayerDirectoryEntry>,
    roomMemberProfiles: Map<String, PlayerDirectoryEntry>,
    roomMessages: List<RoomChatMessage>,
    activeEmojiBursts: List<ActiveEmojiBurst>,
    sentInvites: List<GameInvite>,
    socialNotice: String?,
    soundEnabled: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    isMicRecording: Boolean,
    micLevel: Float,
    activeSpeakerUid: String?,
    activeSpeakerName: String?,
    voiceSpeakerEnabled: Boolean,
    onInviteFriend: (friendUid: String, friendName: String) -> Unit,
    onSendFriendRequestToPlayer: (uid: String, name: String) -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onSendEmoji: (TableEmojiReaction) -> Unit,
    onRequestRematch: () -> Unit,
    onToggleSeat: (PlayerColor) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveWaitingRoom: () -> Unit,
    onRollClick: () -> Unit,
    onSelectDie: (Int) -> Unit,
    onPawnClick: (Pawn, Int?) -> Unit,
    onToggleSound: () -> Unit,
    onSendChatMessage: (String) -> Unit,
    onStartVoiceRecording: () -> Unit,
    onStopAndSendVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onToggleVoiceSpeaker: () -> Unit,
    onBackToLobby: () -> Unit,
    walletChips: Long? = null
) {
    var showRules by remember { mutableStateOf(false) }
    var showChat by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var seenMessagesCount by remember(match?.id) { mutableIntStateOf(0) }

    LaunchedEffect(showChat, roomMessages.size) {
        if (showChat) {
            seenMessagesCount = roomMessages.size
        }
    }
    val unreadChatCount = if (showChat) 0 else (roomMessages.size - seenMessagesCount).coerceAtLeast(0)

    BackHandler {
        if (showChat) {
            showChat = false
        } else if (showEmojiPicker) {
            showEmojiPicker = false
        } else if (match?.status == "WAITING") {
            onLeaveWaitingRoom()
        } else {
            onBackToLobby()
        }
    }

    val presenceNotice = if (match != null && match.serverManagedRoom && currentUserId in match.memberUids && match.status in listOf("WAITING", "PLAYING")) nteRoomPresenceNotice(match,currentUserId) else null
    if (match != null && !match.serverManagedRoom && match.isDuel && currentUserId in match.memberUids && match.status in listOf("WAITING", "PLAYING")) {
        NteDuelConnection(match, currentUserId, onBackToLobby)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_wood_table),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(nteTableGradient())
        )

        if (match == null || boardState == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = BrassGold)
                    Text(errorMessage ?: "A ligar à sala online…", color = CreamText)
                    OutlinedButton(onClick = onBackToLobby) {
                        Text("Voltar", color = CreamText)
                    }
                }
            }
            return
        }

        if (match.status == "WAITING") {
            WaitingRoomView(
                match = match,
                duelHistoryMatches = duelHistoryMatches,
                currentUserId = currentUserId,
                friendshipsState = friendshipsState,
                friendProfilesMap = friendProfilesMap,
                roomMemberProfiles = roomMemberProfiles,
                sentInvites = sentInvites,
                socialNotice = presenceNotice ?: socialNotice,
                isBusy = isBusy,
                errorMessage = errorMessage,
                isMicRecording = isMicRecording,
                micLevel = micLevel,
                activeSpeakerUid = activeSpeakerUid,
                activeSpeakerName = activeSpeakerName,
                voiceSpeakerEnabled = voiceSpeakerEnabled,
                unreadChatCount = unreadChatCount,
                showEmojiPicker = showEmojiPicker,
                activeEmojiBursts = activeEmojiBursts,
                onToggleEmojiPicker = { showEmojiPicker = !showEmojiPicker },
                onSendEmoji = { emoji ->
                    onSendEmoji(emoji)
                    showEmojiPicker = false
                },
                onOpenChat = { showChat = true },
                onStartVoiceRecording = onStartVoiceRecording,
                onStopAndSendVoiceRecording = onStopAndSendVoiceRecording,
                onCancelVoiceRecording = onCancelVoiceRecording,
                onToggleVoiceSpeaker = onToggleVoiceSpeaker,
                onInviteFriend = onInviteFriend,
                onSendFriendRequestToPlayer = onSendFriendRequestToPlayer,
                onRespondFriendRequest = onRespondFriendRequest,
                onToggleSeat = onToggleSeat,
                onStartMatch = onStartMatch,
                onLeave = onLeaveWaitingRoom
            )
        } else {
            OnlinePlayingBoardView(
                match = match,
                walletChips = walletChips,
                state = boardState,
                currentUserId = currentUserId,
                friendshipsState = friendshipsState,
                roomMemberProfiles = roomMemberProfiles,
                socialNotice = presenceNotice ?: socialNotice,
                isBusy = isBusy,
                errorMessage = errorMessage,
                soundEnabled = soundEnabled,
                isMicRecording = isMicRecording,
                micLevel = micLevel,
                activeSpeakerUid = activeSpeakerUid,
                activeSpeakerName = activeSpeakerName,
                voiceSpeakerEnabled = voiceSpeakerEnabled,
                unreadChatCount = unreadChatCount,
                showEmojiPicker = showEmojiPicker,
                activeEmojiBursts = activeEmojiBursts,
                onToggleEmojiPicker = { showEmojiPicker = !showEmojiPicker },
                onSendEmoji = { emoji ->
                    onSendEmoji(emoji)
                    showEmojiPicker = false
                },
                onSendFriendRequestToPlayer = onSendFriendRequestToPlayer,
                onRespondFriendRequest = onRespondFriendRequest,
                onRequestRematch = onRequestRematch,
                onOpenChat = { showChat = true },
                onStartVoiceRecording = onStartVoiceRecording,
                onStopAndSendVoiceRecording = onStopAndSendVoiceRecording,
                onCancelVoiceRecording = onCancelVoiceRecording,
                onToggleVoiceSpeaker = onToggleVoiceSpeaker,
                onRollClick = onRollClick,
                onSelectDie = onSelectDie,
                onPawnClick = onPawnClick,
                onToggleSound = onToggleSound,
                onShowRules = { showRules = true },
                onBackClick = onBackToLobby
            )
        }
    }

    if (showRules) {
        RulesDialog(onDismiss = { showRules = false })
    }

    if (showChat && match != null) {
        RoomChatDialog(
            messages = roomMessages,
            currentUserId = currentUserId,
            memberProfiles = roomMemberProfiles,
            onSendMessage = onSendChatMessage,
            onDismiss = { showChat = false }
        )
    }
}

@Composable
private fun WaitingRoomView(
    match: OnlineMatch,
    duelHistoryMatches: List<OnlineMatch>?,
    currentUserId: String,
    friendshipsState: UiState<List<Friendship>>,
    friendProfilesMap: Map<String, PlayerDirectoryEntry>,
    roomMemberProfiles: Map<String, PlayerDirectoryEntry>,
    sentInvites: List<GameInvite>,
    socialNotice: String?,
    isBusy: Boolean,
    errorMessage: String?,
    isMicRecording: Boolean,
    micLevel: Float,
    activeSpeakerUid: String?,
    activeSpeakerName: String?,
    voiceSpeakerEnabled: Boolean,
    unreadChatCount: Int,
    showEmojiPicker: Boolean,
    activeEmojiBursts: List<ActiveEmojiBurst>,
    onToggleEmojiPicker: () -> Unit,
    onSendEmoji: (TableEmojiReaction) -> Unit,
    onOpenChat: () -> Unit,
    onStartVoiceRecording: () -> Unit,
    onStopAndSendVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onToggleVoiceSpeaker: () -> Unit,
    onInviteFriend: (friendUid: String, friendName: String) -> Unit,
    onSendFriendRequestToPlayer: (uid: String, name: String) -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onToggleSeat: (PlayerColor) -> Unit,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHost = match.hostUid == currentUserId
    val seats = match.parsedSlots()
    val activeCount = seats.count { it.control != PlayerControl.OFF }
    var copiedNotice by remember { mutableStateOf(false) }
    var isSharingApk by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onLeave, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Sair da sala", tint = CreamText)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (match.publicRoom) "Sala Online Aberta" else "Sala Privada (Convite)",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BrassGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmojiPickerToggleButton(
                        expanded = showEmojiPicker,
                        onClick = onToggleEmojiPicker
                    )
                    RoomChatIconButton(
                        unreadCount = unreadChatCount,
                        onClick = onOpenChat
                    )
                }
            }

        // Invite code & Share card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = WoodCard,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .border(1.5.dp, BrassGold.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CÓDIGO DE CONVITE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedTanText
                )
                Text(
                    text = match.inviteCode,
                    style = MaterialTheme.typography.displayLarge.copy(letterSpacing = 4.sp),
                    color = BrassGold,
                    fontWeight = FontWeight.Bold
                )
                if (match.stakeChips > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(BrassGold.copy(alpha = 0.16f))
                            .border(1.dp, BrassGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("room_stake_badge")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = null,
                            tint = BrassGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Entrada: ${formatChips(match.stakeChips)} • Pote: ${formatChips(match.potChips)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = BrassGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Código Não te errites", match.inviteCode))
                            copiedNotice = true
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, tint = CreamText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copiedNotice) "Copiado!" else "Copiar", color = CreamText)
                    }
                    Button(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Vem jogar Não te errites comigo! Entra na minha sala online com o código: ${match.inviteCode}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Convidar amigos"))
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_invite_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = FeltEmerald, contentColor = CreamText),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Share, null, tint = BrassGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Convidar")
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (isSharingApk) return@OutlinedButton
                        isSharingApk = true
                        scope.launch {
                            val res = ApkShareHelper.shareAppApk(context)
                            isSharingApk = false
                            res.onFailure {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.share_apk_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isSharingApk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("room_share_apk_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSharingApk) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = BrassGold, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Share, null, tint = BrassGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_apk_button), color = CreamText)
                    }
                }
            }
        }

        // 4 Seats list + Invite Friends section (scrollable)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (match.isDuel) "Duelo · 2 jogadores" else if (isHost) "Lugares da Mesa (toca num lugar vazio para alternar Bot/Vago)" else "Jogadores na Sala",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedTanText
            )

            if (match.isDuel) {
                NteDuelHistory(match, currentUserId, duelHistoryMatches)
                NteDuelColorPicker(match, currentUserId, onToggleSeat, !isBusy)
            }
            val visibleSeats = if (match.isDuel) seats.filter { it.control == PlayerControl.HUMAN } else seats
            visibleSeats.forEach { seat ->
                val isHuman = seat.control == PlayerControl.HUMAN
                val isBot = seat.control == PlayerControl.BOT
                val isSpeaking = isHuman && seat.uid.isNotBlank() && seat.uid == activeSpeakerUid
                val seatAvatar = if (isHuman && seat.uid.isNotBlank()) roomMemberProfiles[seat.uid]?.photoUrl else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(WoodCard)
                        .border(
                            if (isSpeaking) 2.dp else 1.5.dp,
                            when {
                                isSpeaking -> FeltEmeraldLight
                                seat.control != PlayerControl.OFF -> seat.color.primaryColor
                                else -> WoodElevated
                            },
                            RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = !match.isDuel && isHost && !isHuman) { onToggleSeat(seat.color) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isHuman) {
                            PlayerAvatar(
                                photoUrl = seatAvatar,
                                displayName = seat.name,
                                size = 38.dp,
                                borderColor = if (isSpeaking) FeltEmeraldLight else seat.color.primaryColor,
                                borderWidth = 2.dp,
                                fallbackColor = seat.color.primaryColor
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(seat.color.primaryColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isBot) Icons.Filled.Computer else Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = seat.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (seat.control == PlayerControl.OFF) MutedTanText else CreamText
                            )
                            Text(
                                text = if (isSpeaking) "A falar agora…" else seat.color.defaultName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSpeaking) FeltEmeraldLight else seat.color.lightColor
                            )
                        }
                    }

                    val seatFriendship = if (isHuman && seat.uid.isNotBlank() && seat.uid != currentUserId) {
                        findFriendshipForUser(friendshipsState, seat.uid)
                    } else null

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (seat.control) {
                                PlayerControl.HUMAN -> if (seat.uid == match.hostUid) "Anfitrião" else "Conectado"
                                PlayerControl.BOT -> "Bot (CPU)"
                                PlayerControl.OFF -> "Lugar Aberto"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isHuman) BrassGold else MutedTanText
                        )
                        if (isHuman && seat.uid.isNotBlank() && seat.uid != currentUserId) {
                            when (seatFriendship?.status) {
                                "ACCEPTED" -> {
                                    Text(
                                        text = "Amigo ✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FeltEmeraldLight,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                "PENDING" -> {
                                    if (seatFriendship.recipientUid == currentUserId) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = FeltEmerald,
                                            modifier = Modifier
                                                .clickable { onRespondFriendRequest(seatFriendship, true) }
                                                .padding(1.dp)
                                                .testTag("accept_friend_seat_${seat.color.name}")
                                        ) {
                                            Text(
                                                text = "Aceitar",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CreamText,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "Enviado",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedTanText
                                        )
                                    }
                                }
                                else -> {
                                    IconButton(
                                        onClick = { onSendFriendRequestToPlayer(seat.uid, seat.name) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("add_friend_seat_${seat.color.name}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PersonAdd,
                                            contentDescription = "Adicionar ${seat.name} como amigo",
                                            tint = BrassGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            InviteFriendsRoomCard(
                match = match,
                currentUserId = currentUserId,
                friendshipsState = friendshipsState,
                friendProfilesMap = friendProfilesMap,
                sentInvites = sentInvites,
                onInviteFriend = onInviteFriend
            )

            socialNotice?.let {
                Text(text = it, color = FeltEmeraldLight, style = MaterialTheme.typography.bodyMedium)
            }

            errorMessage?.let {
                Text(text = it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodyMedium)
            }
        }

        RoomEmojiPickerBar(
            visible = showEmojiPicker,
            onSelectEmoji = onSendEmoji,
            modifier = Modifier.widthIn(max = 560.dp)
        )

        RoomVoiceBar(
            isRecording = isMicRecording,
            micLevel = micLevel,
            activeSpeakerName = activeSpeakerName,
            speakerEnabled = voiceSpeakerEnabled,
            onStartRecording = onStartVoiceRecording,
            onStopAndSendRecording = onStopAndSendVoiceRecording,
            onCancelRecording = onCancelVoiceRecording,
            onToggleSpeaker = onToggleVoiceSpeaker,
            onOpenChat = onOpenChat,
            unreadChatCount = unreadChatCount,
            modifier = Modifier.widthIn(max = 560.dp)
        )

        if (isHost) {
            Button(
                onClick = onStartMatch,
                enabled = activeCount >= 2 && !isBusy && (!match.isDuel || match.duelReadyUids.toSet() == match.memberUids.toSet()),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .height(54.dp)
                    .testTag("start_online_match_button"),
                colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (match.isDuel && match.duelReadyUids.size < 2) "Aguarda o adversário" else if (activeCount >= 2) "Iniciar Partida Online" else "Aguarda ou ativa um Bot",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Text(
                text = "A aguardar que o anfitrião inicie a partida…",
                style = MaterialTheme.typography.titleMedium,
                color = BrassGold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        }

        BoardEmojiBurstOverlay(bursts = activeEmojiBursts)
    }
}

@Composable
private fun OnlinePlayingBoardView(
    match: OnlineMatch,
    walletChips: Long?,
    state: GameState,
    currentUserId: String,
    friendshipsState: UiState<List<Friendship>>,
    roomMemberProfiles: Map<String, PlayerDirectoryEntry>,
    socialNotice: String?,
    isBusy: Boolean,
    errorMessage: String?,
    soundEnabled: Boolean,
    isMicRecording: Boolean,
    micLevel: Float,
    activeSpeakerUid: String?,
    activeSpeakerName: String?,
    voiceSpeakerEnabled: Boolean,
    unreadChatCount: Int,
    showEmojiPicker: Boolean,
    activeEmojiBursts: List<ActiveEmojiBurst>,
    onToggleEmojiPicker: () -> Unit,
    onSendEmoji: (TableEmojiReaction) -> Unit,
    onSendFriendRequestToPlayer: (uid: String, name: String) -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onRequestRematch: () -> Unit,
    onOpenChat: () -> Unit,
    onStartVoiceRecording: () -> Unit,
    onStopAndSendVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onToggleVoiceSpeaker: () -> Unit,
    onRollClick: () -> Unit,
    onSelectDie: (Int) -> Unit,
    onPawnClick: (Pawn, Int?) -> Unit,
    onToggleSound: () -> Unit,
    onShowRules: () -> Unit,
    onBackClick: () -> Unit
) {
    var observedPlaying by remember(match.id) { mutableStateOf(match.status == "PLAYING") }
    SideEffect { if (match.status == "PLAYING") observedPlaying = true }
    val isMyTurn = state.currentPlayer.uid == currentUserId && state.currentPlayer.control == PlayerControl.HUMAN
    val diceSelection = rememberTableDieSelection(state, isMyTurn, roundKey = match.id)
    var inspectedPlayer by remember { mutableStateOf<PlayerConfig?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        val isWide = maxWidth > maxHeight && maxWidth >= 600.dp

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BoardWithModernEffects(
                    state = state,
                    modifier = Modifier.fillMaxHeight().weight(1f, fill = false)
                ) {
                    LudoBoardView(
                        state = state,
                        onPawnClick = onPawnClick,
                        canSelectPawn = isMyTurn,
                        chosenDieIndex = diceSelection.selected,
                        reactionMatchKey = match.id,
                        modifier = Modifier.fillMaxSize()
                    )
                    BoardEmojiBurstOverlay(bursts = activeEmojiBursts)
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    OnlineTopBar(
                        inviteCode = match.inviteCode,
                        potChips = match.potChips,
                        soundEnabled = soundEnabled,
                        unreadChatCount = unreadChatCount,
                        showEmojiPicker = showEmojiPicker,
                        onBackClick = onBackClick,
                        onToggleEmojiPicker = onToggleEmojiPicker,
                        onOpenChat = onOpenChat,
                        onShowRules = onShowRules,
                        onToggleSound = onToggleSound
                    )
                    NteMatchWallet(chips = walletChips)
                    OnlineBanner(state, socialNotice, errorMessage)
                    OnlinePlayerStrip(
                        state = state,
                        currentUserId = currentUserId,
                        friendshipsState = friendshipsState,
                        memberProfiles = roomMemberProfiles,
                        activeSpeakerUid = activeSpeakerUid,
                        onPlayerCardClick = { inspectedPlayer = it }
                    )
                    RoomEmojiPickerBar(
                        visible = showEmojiPicker,
                        onSelectEmoji = onSendEmoji,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RoomVoiceBar(
                        isRecording = isMicRecording,
                        micLevel = micLevel,
                        activeSpeakerName = activeSpeakerName,
                        speakerEnabled = voiceSpeakerEnabled,
                        onStartRecording = onStartVoiceRecording,
                        onStopAndSendRecording = onStopAndSendVoiceRecording,
                        onCancelRecording = onCancelVoiceRecording,
                        onToggleSpeaker = onToggleVoiceSpeaker,
                        onOpenChat = onOpenChat,
                        unreadChatCount = unreadChatCount,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DiceCupControl(
                        diceValue = state.diceValue,
                        diceValue2 = state.diceValue2,
                        remainingDieIndices = state.remainingDieIndices,
                        selectedDieIndex = diceSelection.selected,
                        playableDieIndices = diceSelection.playable,
                        phase = state.phase,
                        currentColor = state.currentPlayer.color,
                        playerName = if (isMyTurn) "${state.currentPlayer.name} (Tu)" else state.currentPlayer.name,
                        playerPhotoUrl = roomMemberProfiles[state.currentPlayer.uid]?.photoUrl,
                        isHumanTurn = isMyTurn,
                        diceCupMode = state.rules.diceCupMode,
                        activeBonusStep = state.activeBonusStep,
                        onRollClick = onRollClick,
                        onSelectDie = diceSelection.select,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                OnlineTopBar(
                    inviteCode = match.inviteCode,
                    potChips = match.potChips,
                    soundEnabled = soundEnabled,
                    unreadChatCount = unreadChatCount,
                    showEmojiPicker = showEmojiPicker,
                    onBackClick = onBackClick,
                    onToggleEmojiPicker = onToggleEmojiPicker,
                    onOpenChat = onOpenChat,
                    onShowRules = onShowRules,
                    onToggleSound = onToggleSound,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                )
                NteMatchWallet(chips = walletChips, modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp))
                OnlineBanner(state, socialNotice, errorMessage, modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp))
                OnlinePlayerStrip(
                    state = state,
                    currentUserId = currentUserId,
                    friendshipsState = friendshipsState,
                    memberProfiles = roomMemberProfiles,
                    activeSpeakerUid = activeSpeakerUid,
                    onPlayerCardClick = { inspectedPlayer = it },
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                )
                BoardWithModernEffects(
                    state = state,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .weight(1f, fill = false)
                        .padding(vertical = 3.dp)
                ) {
                    LudoBoardView(
                        state = state,
                        onPawnClick = onPawnClick,
                        canSelectPawn = isMyTurn,
                        chosenDieIndex = diceSelection.selected,
                        reactionMatchKey = match.id,
                        modifier = Modifier.fillMaxSize()
                    )
                    BoardEmojiBurstOverlay(bursts = activeEmojiBursts)
                }
                RoomEmojiPickerBar(
                    visible = showEmojiPicker,
                    onSelectEmoji = onSendEmoji,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(bottom = 4.dp)
                )
                RoomVoiceBar(
                    isRecording = isMicRecording,
                    micLevel = micLevel,
                    activeSpeakerName = activeSpeakerName,
                    speakerEnabled = voiceSpeakerEnabled,
                    onStartRecording = onStartVoiceRecording,
                    onStopAndSendRecording = onStopAndSendVoiceRecording,
                    onCancelRecording = onCancelVoiceRecording,
                    onToggleSpeaker = onToggleVoiceSpeaker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(bottom = 3.dp)
                )
                DiceCupControl(
                    diceValue = state.diceValue,
                    diceValue2 = state.diceValue2,
                    remainingDieIndices = state.remainingDieIndices,
                    selectedDieIndex = diceSelection.selected,
                        playableDieIndices = diceSelection.playable,
                    phase = state.phase,
                    currentColor = state.currentPlayer.color,
                    playerName = if (isMyTurn) "${state.currentPlayer.name} (Tu)" else state.currentPlayer.name,
                        playerPhotoUrl = roomMemberProfiles[state.currentPlayer.uid]?.photoUrl,
                    isHumanTurn = isMyTurn,
                    diceCupMode = state.rules.diceCupMode,
                    activeBonusStep = state.activeBonusStep,
                    onRollClick = onRollClick,
                    onSelectDie = diceSelection.select,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                )
            }
        }
    }

    inspectedPlayer?.let { target ->
        TablePlayerActionDialog(
            player = target,
            profile = roomMemberProfiles[target.uid],
            friendship = findFriendshipForUser(friendshipsState, target.uid),
            currentUserId = currentUserId,
            onSendFriendRequest = {
                onSendFriendRequestToPlayer(target.uid, target.name)
            },
            onRespondFriendRequest = { f, accept ->
                onRespondFriendRequest(f, accept)
            },
            onDismiss = { inspectedPlayer = null }
        )
    }

    if (state.phase == TurnPhase.GAME_OVER) {
        val winnerColor = state.finishedOrder.firstOrNull() ?: state.currentPlayer.color
        val winner = state.activePlayers.firstOrNull { it.color == winnerColor } ?: state.currentPlayer
        val rematchReady = !match.rematchMatchId.isNullOrBlank()
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF18252C),
                modifier = Modifier.fillMaxWidth().border(2.dp, BrassGold, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.background(nteResultGradient()).verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (match.duelEndReason != "BOTH_OFFLINE") {
                        Box(contentAlignment = Alignment.Center) {
                    NteVictoryMedallion()
                    VictoryReactionBadge(soundAllowed = observedPlaying)
                }
                        PlayerAvatar(
                            photoUrl = roomMemberProfiles[winner.uid]?.photoUrl,
                            displayName = winner.name,
                            size = 56.dp,
                            borderColor = BrassGold,
                            borderWidth = 2.dp,
                            fallbackColor = winner.color.primaryColor
                        )
                    }
                    Text(if (match.duelEndReason == "BOTH_OFFLINE") "Partida cancelada" else stringResource(R.string.victory_title), style = MaterialTheme.typography.displayMedium, color = BrassGold)
                    Text(
                        text = when (match.duelEndReason) { "BOTH_OFFLINE" -> "Ambos perderam a ligação. Entradas devolvidas."; "FORFEIT" -> "${winner.name} venceu por abandono."; else -> stringResource(R.string.victory_subtitle, winner.name) },
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamText,
                        textAlign = TextAlign.Center
                    )
                    if (match.potChips > 0L && match.duelEndReason != "BOTH_OFFLINE") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(BrassGold.copy(alpha = 0.16f))
                                .border(1.dp, BrassGold, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MonetizationOn,
                                contentDescription = null,
                                tint = BrassGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Prémio da mesa: +${formatChips(match.potChips)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = BrassGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    errorMessage?.let {
                        Text(text = it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                    Button(
                        onClick = onRequestRematch,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("rematch_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (rematchReady) FeltEmerald else BrassGold,
                            contentColor = if (rematchReady) CreamText else WoodDark
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = if (rematchReady) BrassGold else WoodDark,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (rematchReady) "Entrar na Revanche!" else "Repetir o Jogo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onBackClick,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("back_to_lobby_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Voltar ao Lobby", style = MaterialTheme.typography.titleMedium, color = CreamText)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineTopBar(
    inviteCode: String,
    potChips: Long,
    soundEnabled: Boolean,
    unreadChatCount: Int,
    showEmojiPicker: Boolean,
    onBackClick: () -> Unit,
    onToggleEmojiPicker: () -> Unit,
    onOpenChat: () -> Unit,
    onShowRules: () -> Unit,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = CreamText)
            }
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = BrassGold)
                Text(
                    text = if (potChips > 0L) "Sala $inviteCode • Pote ${formatChips(potChips)}" else "Sala $inviteCode",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (potChips > 0L) BrassGold else MutedTanText
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiPickerToggleButton(
                expanded = showEmojiPicker,
                onClick = onToggleEmojiPicker
            )
            RoomChatIconButton(
                unreadCount = unreadChatCount,
                onClick = onOpenChat
            )
            IconButton(onClick = onShowRules, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.MenuBook, contentDescription = stringResource(R.string.cd_rules), tint = CreamText)
            }
            IconButton(onClick = onToggleSound, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.cd_sound_toggle),
                    tint = CreamText
                )
            }
        }
    }
}

@Composable
private fun OnlineBanner(
    state: GameState,
    socialNotice: String?,
    errorMessage: String?,
    modifier: Modifier = Modifier
) {
    val text = errorMessage ?: socialNotice ?: state.eventBanner?.message ?: return
    val isCapture = errorMessage == null && socialNotice == null && (state.eventBanner?.isCapture == true)
    val accent = when {
        errorMessage != null -> Color(0xFFFF6E6E)
        socialNotice != null -> FeltEmeraldLight
        else -> state.eventBanner?.accentColor?.primaryColor ?: BrassGold
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCapture) accent.copy(alpha = 0.28f) else WoodCard.copy(alpha = 0.88f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = CreamText,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OnlinePlayerStrip(
    state: GameState,
    currentUserId: String,
    friendshipsState: UiState<List<Friendship>>,
    memberProfiles: Map<String, PlayerDirectoryEntry>,
    activeSpeakerUid: String?,
    onPlayerCardClick: (PlayerConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.activePlayers.forEach { player: PlayerConfig ->
            val isTurn = player.color == state.currentPlayer.color && state.phase != TurnPhase.GAME_OVER
            val isSpeaking = player.uid.isNotBlank() && player.uid == activeSpeakerUid
            val finishedCount = state.pawns.count { it.color == player.color && it.isFinished }
            val isOpponentHuman = player.control == PlayerControl.HUMAN &&
                player.uid.isNotBlank() &&
                player.uid != currentUserId
            val friendship = if (isOpponentHuman) findFriendshipForUser(friendshipsState, player.uid) else null
            val tag = if (player.uid == currentUserId) " (Tu)" else ""
            val avatarUrl = if (player.uid.isNotBlank()) memberProfiles[player.uid]?.photoUrl else null
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                        if (isTurn) listOf(player.color.darkColor, Color(0xFF202C30))
                        else listOf(Color(0xFF30423F), Color(0xFF18252C))
                    ))
                    .border(
                        if (isSpeaking || isTurn) 2.dp else 1.dp,
                        when {
                            isSpeaking -> FeltEmeraldLight
                            isTurn -> BrassGold
                            else -> WoodElevated
                        },
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = isOpponentHuman) { onPlayerCardClick(player) }
                    .padding(horizontal = 5.dp, vertical = 5.dp)
                    .testTag("player_card_${player.color.name}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PlayerAvatar(
                    photoUrl = avatarUrl,
                    displayName = player.name,
                    size = if (state.activePlayers.size > 2) 36.dp else 46.dp,
                    borderColor = when {
                        isSpeaking -> FeltEmeraldLight
                        isTurn -> BrassGold
                        else -> player.color.primaryColor
                    },
                    borderWidth = if (isTurn || isSpeaking) 2.dp else 1.5.dp,
                    fallbackColor = player.color.darkColor
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(
                        text = "${player.name}$tag",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isOpponentHuman) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = if (friendship?.status == "ACCEPTED") Icons.Filled.Check else Icons.Filled.PersonAdd,
                            contentDescription = "Perfil / Amizade",
                            tint = if (friendship?.status == "ACCEPTED") FeltEmeraldLight else BrassGold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { idx ->
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (idx < finishedCount) BrassGold else player.color.primaryColor.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TablePlayerActionDialog(
    player: PlayerConfig,
    profile: PlayerDirectoryEntry?,
    friendship: Friendship?,
    currentUserId: String,
    onSendFriendRequest: () -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = WoodCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, player.color.primaryColor, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlayerAvatar(
                    photoUrl = profile?.photoUrl,
                    displayName = player.name,
                    size = 64.dp,
                    borderColor = player.color.primaryColor,
                    borderWidth = 2.5.dp,
                    fallbackColor = player.color.primaryColor
                )
                Text(
                    text = player.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = CreamText,
                    fontWeight = FontWeight.Bold
                )
                if (profile != null) {
                    Text(
                        text = "${profile.wins} vitórias • ${profile.matchesPlayed} partidas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedTanText
                    )
                }
                when (friendship?.status) {
                    "ACCEPTED" -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FeltEmerald.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Check, null, tint = FeltEmeraldLight, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Já são amigos!", color = FeltEmeraldLight, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    "PENDING" -> {
                        if (friendship.recipientUid == currentUserId) {
                            Button(
                                onClick = {
                                    onRespondFriendRequest(friendship, true)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("table_accept_friend_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = FeltEmerald, contentColor = CreamText),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Filled.Check, null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Aceitar Amizade", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = WoodSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Solicitação de amizade enviada",
                                    color = BrassGold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                onSendFriendRequest()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("table_add_friend_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.PersonAdd, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Solicitar Amizade", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Fechar", color = MutedTanText)
                }
            }
        }
    }
}

private fun findFriendshipForUser(
    friendshipsState: UiState<List<Friendship>>,
    targetUid: String
): Friendship? {
    val list = (friendshipsState as? UiState.Success)?.data ?: return null
    return list.firstOrNull { targetUid in it.userIds }
}
