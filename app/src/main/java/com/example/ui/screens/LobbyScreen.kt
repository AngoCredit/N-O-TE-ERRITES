package com.example.ui.screens

import com.example.ui.components.NteDuelStakeField
import com.example.ui.components.NteDuelSelector
import com.example.ui.components.NteCoinSettings
import com.example.data.isDuel
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.share.ApkShareHelper
import kotlinx.coroutines.launch
import com.example.data.Friendship
import com.example.data.GameInvite
import com.example.data.OnlineMatch
import com.example.data.PersistentOverview
import com.example.data.PlayerDirectoryEntry
import com.example.data.UserProfile
import com.example.game.GameRules
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.ui.LobbyPreset
import com.example.ui.UiState
import com.example.ui.components.AdminChipsDialog
import com.example.ui.components.FriendsTabContent
import com.example.ui.components.IncomingGameInvitesBanner
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.RulesDialog
import com.example.ui.components.StakeSelectorSection
import com.example.ui.components.VirtualChipsWalletCard
import com.example.ui.components.formatChips
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import com.example.ui.theme.FeltEmeraldLight
import com.example.ui.theme.MutedTanText
import com.example.ui.theme.RedLight
import com.example.ui.theme.RedPrimary
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated
import com.example.ui.theme.WoodSurface

@Composable
fun LobbyScreen(
    currentUserId: String,
    userName: String,
    isAdmin: Boolean,
    userProfileState: UiState<UserProfile?>,
    myPlayerProfile: PlayerDirectoryEntry?,
    friendProfilesMap: Map<String, PlayerDirectoryEntry>,
    onlinePlayersCount: Int,
    isUpdatingPhoto: Boolean,
    waitingPublicRoomsState: UiState<List<OnlineMatch>>,
    myMatchesState: UiState<List<OnlineMatch>>,
    friendshipsState: UiState<List<Friendship>>,
    incomingInvitesState: UiState<List<GameInvite>>,
    recentPlayers: List<PlayerDirectoryEntry>,
    searchQuery: String,
    searchResults: List<PlayerDirectoryEntry>,
    isSearchingPlayers: Boolean,
    selectedStakeChips: Long,
    adminSearchQuery: String,
    adminPlayers: List<PlayerDirectoryEntry>,
    isAdminBusy: Boolean,
    onlineBusy: Boolean,
    onlineError: String?,
    socialNotice: String?,
    onDismissOnlineError: () -> Unit,
    onDismissSocialNotice: () -> Unit,
    onUpdateProfilePhoto: (Uri) -> Unit,
    onSelectStakeChips: (Long) -> Unit,
    onClaimDailyBonus: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onAdminSearchQueryChange: (String) -> Unit,
    onAdminAdjustChips: (PlayerDirectoryEntry, Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendFriendRequest: (PlayerDirectoryEntry) -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onRemoveFriendship: (String) -> Unit,
    onInviteFriendToPlay: (friendUid: String, friendName: String) -> Unit,
    onRespondGameInvite: (GameInvite, Boolean) -> Unit,
    onCreateOnlineRoom: (publicRoom: Boolean, stake: Long, duel: Boolean, hostColor: PlayerColor) -> Unit,
    onJoinByCode: (String) -> Unit,
    onJoinPublicRoom: (OnlineMatch) -> Unit,
    onOpenMyMatch: (String) -> Unit,
    onSignOut: () -> Unit,
    players: List<PlayerConfig>,
    rules: GameRules,
    soundEnabled: Boolean,
    overview: PersistentOverview,
    onUpdateControl: (PlayerColor, PlayerControl) -> Unit,
    onUpdateName: (PlayerColor, String) -> Unit,
    onApplyPreset: (LobbyPreset) -> Unit,
    onUpdateRules: ((GameRules) -> GameRules) -> Unit,
    onToggleSound: () -> Unit,
    onStartLocalMatch: () -> Unit,
    notificationControl: @Composable () -> Unit = {}
) {
    var showRules by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Mesas, 1 = Amigos, 2 = Local
    var inviteCodeInput by remember { mutableStateOf("") }
    var duelMode by remember { mutableStateOf(false) }
    var duelColor by remember { mutableStateOf(PlayerColor.RED) }
    var duelStake by remember { mutableStateOf("0") }
    val pendingFriendReqCount = ((friendshipsState as? UiState.Success)?.data ?: emptyList())
        .count { it.status == "PENDING" && it.recipientUid == currentUserId }
    val pendingInvites = (incomingInvitesState as? UiState.Success)?.data.orEmpty()
    val socialBadgeCount = pendingFriendReqCount + pendingInvites.size
    val loadedProfile = (userProfileState as? UiState.Success)?.data
    val myChips = loadedProfile?.chips ?: myPlayerProfile?.chips ?: 1000L
    val myPhotoUrl = loadedProfile?.photoUrl
        ?.takeIf { it.isNotBlank() }
        ?: myPlayerProfile?.photoUrl

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateProfilePhoto(uri)
        }
    }
    val launchPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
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
                .background(
                    Brush.verticalGradient(
                        listOf(
                            WoodDark.copy(alpha = 0.72f),
                            WoodDark.copy(alpha = 0.88f),
                            WoodDark.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with user greeting + actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clickable(enabled = !isUpdatingPhoto, onClick = launchPhotoPicker)
                            .testTag("profile_photo_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerAvatar(
                            photoUrl = myPhotoUrl,
                            displayName = userName,
                            size = 46.dp,
                            borderColor = BrassGold,
                            borderWidth = 2.dp
                        )
                        if (isUpdatingPhoto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = BrassGold,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(BrassGold)
                                    .border(1.dp, WoodDark, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddAPhoto,
                                    contentDescription = "Alterar fotografia de perfil",
                                    tint = WoodDark,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = CreamText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Olá, $userName",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrassGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            // The presence count has its own horizontal space, independent of action icons.
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FeltEmerald.copy(alpha = 0.85f))
                    .border(1.dp, FeltEmeraldLight.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("online_players_count_badge"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF4ADE80)))
                Spacer(Modifier.width(8.dp))
                Text("Jogadores online", color = CreamText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f), maxLines = 1)
                Text(onlinePlayersCount.coerceAtLeast(0).toString(), color = Color(0xFF9AF0B4),
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, softWrap = false)
            }
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (isAdmin) {
                        IconButton(
                            onClick = {
                                onOpenAdminPanel()
                                showAdminDialog = true
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("admin_chips_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = "Painel Admin de Fichas",
                                tint = BrassGold
                            )
                        }
                    }
                    IconButton(
                        onClick = { showRules = true },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("lobby_rules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = stringResource(R.string.cd_rules),
                            tint = BrassGold
                        )
                    }
                    IconButton(
                        onClick = onToggleSound,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("lobby_sound_button")
                    ) {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            tint = if (soundEnabled) CreamText else MutedTanText
                        )
                    }
                    NteLegalMenu(compact = true)
                    notificationControl()
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Terminar sessão",
                            tint = MutedTanText
                        )
                    }
                }
            }


            // Mode Tabs: Mesas vs Amigos vs Local
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(WoodSurface)
                    .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LobbyTabPill(
                    label = "Mesas",
                    icon = Icons.Filled.Public,
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f).testTag("tab_online")
                )
                LobbyTabPill(
                    label = if (socialBadgeCount > 0) "Amigos ($socialBadgeCount)" else "Amigos",
                    icon = Icons.Filled.Group,
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f).testTag("tab_friends")
                )
                LobbyTabPill(
                    label = "Local",
                    icon = Icons.Filled.SportsEsports,
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(1f).testTag("tab_local")
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Incoming game invites alert right at top
                    if (pendingInvites.isNotEmpty()) {
                        item {
                            IncomingGameInvitesBanner(
                                invites = pendingInvites,
                                isBusy = onlineBusy,
                                onAccept = { onRespondGameInvite(it, true) },
                                onDecline = { onRespondGameInvite(it, false) }
                            )
                        }
                    }

                    // Hero banner
                    item { LobbyHeroCard() }

                    // Online profile card + stats
                    item {
                        val profile = (userProfileState as? UiState.Success)?.data
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(WoodCard.copy(alpha = 0.92f))
                                .border(1.dp, WoodElevated, RoundedCornerShape(18.dp))
                                .padding(vertical = 12.dp, horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    PlayerAvatar(
                                        photoUrl = myPhotoUrl,
                                        displayName = userName,
                                        size = 44.dp,
                                        onClick = launchPhotoPicker
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = userName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CreamText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (myPhotoUrl.isNullOrBlank()) "Adiciona uma foto de perfil" else "Perfil ativo na mesa",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedTanText
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = launchPhotoPicker,
                                    enabled = !isUpdatingPhoto,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("change_profile_photo_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, tint = BrassGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isUpdatingPhoto) "A enviar…" else "Foto", color = CreamText)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                StatBadge("Partidas", (profile?.matchesPlayed ?: 0L).toString())
                                StatBadge("Vitórias", (profile?.wins ?: 0L).toString())
                                StatBadge("Comidas", (profile?.captures ?: 0L).toString())
                                StatBadge("Seis", overview.totalSixes.toString())
                            }
                        }
                    }

                    // Virtual chips wallet & daily free bonus
                    item {
                        NteCoinSettings()
                        VirtualChipsWalletCard(
                            chips = myChips,
                            lastDailyBonusAt = loadedProfile?.lastDailyBonusAt,
                            isBusy = onlineBusy,
                            onClaimDailyBonus = onClaimDailyBonus
                        )
                    }

                    // Share APK option
                    item { ShareApkCard() }

                    // Social notice banner if any
                    if (socialNotice != null) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FeltEmerald.copy(alpha = 0.28f))
                                    .border(1.dp, FeltEmeraldLight.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = socialNotice,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CreamText,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissSocialNotice,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = CreamText)
                                }
                            }
                        }
                    }

                    // Error banner if any
                    if (onlineError != null) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(RedPrimary.copy(alpha = 0.22f))
                                    .border(1.dp, RedPrimary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = onlineError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CreamText,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissOnlineError,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = CreamText)
                                }
                            }
                        }
                    }

                    // Join by invite code card
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(WoodCard.copy(alpha = 0.94f))
                                .border(1.dp, BrassGold.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.VpnKey, contentDescription = null, tint = BrassGold, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Entrar por Convite",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CreamText
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = inviteCodeInput,
                                    onValueChange = { raw ->
                                        inviteCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                                    },
                                    singleLine = true,
                                    placeholder = {
                                        Text("Código (ex: ABC123)", color = MutedTanText.copy(alpha = 0.6f))
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = CreamText,
                                        unfocusedTextColor = CreamText,
                                        focusedBorderColor = BrassGold,
                                        unfocusedBorderColor = WoodElevated,
                                        cursorColor = BrassGold
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("invite_code_input")
                                )
                                Button(
                                    onClick = { onJoinByCode(inviteCodeInput) },
                                    enabled = inviteCodeInput.length >= 4 && !onlineBusy,
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("join_by_code_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrassGold,
                                        contentColor = WoodDark
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Entrar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Create online rooms
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Criar Nova Mesa Online",
                                style = MaterialTheme.typography.titleLarge,
                                color = CreamText
                            )
                            NteDuelSelector(duelMode, duelColor, { duelMode = it }, { duelColor = it })
                            if (duelMode) NteDuelStakeField(myChips, duelStake, { duelStake = it })
                            else StakeSelectorSection(selectedStakeChips, myChips, onSelectStakeChips)
                            val chosenStake = if (duelMode) duelStake.toLongOrNull() ?: -1L else selectedStakeChips
                            val canAffordStake = chosenStake in 0L..myChips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onCreateOnlineRoom(false, chosenStake, duelMode, duelColor) },
                                    enabled = !onlineBusy && canAffordStake,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("create_private_room_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrassGold,
                                        contentColor = WoodDark
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Por Convite", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onCreateOnlineRoom(true, chosenStake, duelMode, duelColor) },
                                    enabled = !onlineBusy && canAffordStake,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("create_public_room_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FeltEmerald,
                                        contentColor = CreamText
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, tint = BrassGold, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sala Pública", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Active user matches
                    when (myMatchesState) {
                        is UiState.Success -> {
                            val activeRooms = myMatchesState.data.filter { it.status == "WAITING" || it.status == "PLAYING" }
                            if (activeRooms.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "As Tuas Salas Ativas",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = BrassGold
                                    )
                                }
                                items(activeRooms, key = { "my_${it.id}" }) { match ->
                                    OnlineRoomListItem(
                                        match = match,
                                        actionLabel = if (match.status == "PLAYING") "Retomar" else "Abrir",
                                        accent = BrassGold,
                                        onClick = { onOpenMyMatch(match.id) }
                                    )
                                }
                            }
                        }
                        is UiState.Loading -> Unit
                        is UiState.Error -> {
                            item {
                                Text(
                                    text = myMatchesState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RedLight
                                )
                            }
                        }
                    }

                    // Public waiting rooms
                    item {
                        Text(
                            text = "Salas Públicas Abertas",
                            style = MaterialTheme.typography.titleLarge,
                            color = CreamText
                        )
                    }
                    when (waitingPublicRoomsState) {
                        is UiState.Loading -> {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(color = BrassGold, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                        is UiState.Error -> {
                            item {
                                Text(
                                    text = waitingPublicRoomsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RedLight
                                )
                            }
                        }
                        is UiState.Success -> {
                            if (waitingPublicRoomsState.data.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(WoodCard.copy(alpha = 0.7f))
                                            .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Sem salas públicas abertas neste momento. Cria uma acima!",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MutedTanText
                                        )
                                    }
                                }
                            } else {
                                items(waitingPublicRoomsState.data.filter { !it.isDuel || it.memberUids.size < 2 }, key = { "pub_${it.id}" }) { match ->
                                    OnlineRoomListItem(
                                        match = match,
                                        actionLabel = "Entrar",
                                        accent = FeltEmeraldLight,
                                        onClick = { onJoinPublicRoom(match) }
                                    )
                                }
                            }
                        }
                    }

                    // Online rules configuration
                    item {
                        RulesConfigCard(rules = rules, onUpdateRules = onUpdateRules)
                    }

                    item { Spacer(modifier = Modifier.height(10.dp)) }
                }
            } else if (selectedTab == 1) {
                FriendsTabContent(
                    currentUserId = currentUserId,
                    myPlayerProfile = myPlayerProfile,
                    friendProfilesMap = friendProfilesMap,
                    friendshipsState = friendshipsState,
                    incomingInvitesState = incomingInvitesState,
                    recentPlayers = recentPlayers,
                    searchQuery = searchQuery,
                    searchResults = searchResults,
                    isSearchingPlayers = isSearchingPlayers,
                    isBusy = onlineBusy,
                    socialNotice = socialNotice ?: onlineError,
                    onDismissNotice = {
                        onDismissSocialNotice()
                        onDismissOnlineError()
                    },
                    onSearchQueryChange = onSearchQueryChange,
                    onSendFriendRequest = onSendFriendRequest,
                    onRespondFriendRequest = onRespondFriendRequest,
                    onRemoveFriendship = onRemoveFriendship,
                    onInviteFriendToPlay = onInviteFriendToPlay,
                    onRespondGameInvite = onRespondGameInvite,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                )
            } else {
                // Local Offline Tabletop Tab
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item { LobbyHeroCard() }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(WoodCard.copy(alpha = 0.92f))
                                .border(1.dp, WoodElevated, RoundedCornerShape(18.dp))
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatBadge(stringResource(R.string.matches_played), overview.matchesPlayed.toString())
                            StatBadge(stringResource(R.string.total_wins), overview.totalWins.toString())
                            StatBadge(stringResource(R.string.total_captures), overview.totalCaptures.toString())
                            StatBadge(stringResource(R.string.total_sixes), overview.totalSixes.toString())
                        }
                    }

                    item { ShareApkCard() }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.configure_match),
                                style = MaterialTheme.typography.titleLarge,
                                color = CreamText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PresetPill(
                                    label = "Solo vs Bots",
                                    icon = Icons.Filled.SportsEsports,
                                    onClick = { onApplyPreset(LobbyPreset.SOLO_VS_BOTS) },
                                    modifier = Modifier.weight(1f).testTag("preset_solo")
                                )
                                PresetPill(
                                    label = "Duelo 1v1",
                                    icon = Icons.Filled.EmojiEvents,
                                    onClick = { onApplyPreset(LobbyPreset.DUEL_1V1) },
                                    modifier = Modifier.weight(1f).testTag("preset_duel")
                                )
                                PresetPill(
                                    label = "4 Amigos",
                                    icon = Icons.Filled.Group,
                                    onClick = { onApplyPreset(LobbyPreset.FOUR_FRIENDS) },
                                    modifier = Modifier.weight(1f).testTag("preset_friends")
                                )
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            players.forEach { player ->
                                PlayerConfigCard(
                                    player = player,
                                    onControlChange = { onUpdateControl(player.color, it) },
                                    onNameChange = { onUpdateName(player.color, it) }
                                )
                            }
                        }
                    }

                    item {
                        RulesConfigCard(rules = rules, onUpdateRules = onUpdateRules)
                    }

                    item { Spacer(modifier = Modifier.height(6.dp)) }
                }

                // Bottom Start Local Match CTA
                val activeCount = players.count { it.control != PlayerControl.OFF }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .background(WoodSurface.copy(alpha = 0.95f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = onStartLocalMatch,
                        enabled = activeCount >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_game_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrassGold,
                            contentColor = WoodDark
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (activeCount >= 2) stringResource(R.string.play_now) else stringResource(R.string.need_two_players),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showRules) {
        RulesDialog(onDismiss = { showRules = false })
    }

    if (showAdminDialog && isAdmin) {
        AdminChipsDialog(
            searchQuery = adminSearchQuery,
            players = adminPlayers,
            isBusy = isAdminBusy,
            socialNotice = socialNotice,
            errorMessage = onlineError,
            onSearchQueryChange = onAdminSearchQueryChange,
            onRefresh = onOpenAdminPanel,
            onAdjustChips = onAdminAdjustChips,
            onDismiss = { showAdminDialog = false }
        )
    }
}

@Composable
private fun LobbyHeroCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.5.dp, BrassGold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_lobby_hero),
            contentDescription = stringResource(R.string.cd_lobby_hero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            WoodDark.copy(alpha = 0.88f)
                        )
                    )
                )
                .padding(16.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_app_icon),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayMedium,
                        color = BrassGold
                    )
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CreamText
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareApkCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSharing by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WoodCard.copy(alpha = 0.92f))
            .border(1.dp, BrassGold.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(FeltEmerald),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    tint = BrassGold,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.share_apk_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = CreamText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.share_apk_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = MutedTanText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Button(
            onClick = {
                if (isSharing) return@Button
                isSharing = true
                scope.launch {
                    val result = ApkShareHelper.shareAppApk(context)
                    isSharing = false
                    result.onFailure {
                        Toast.makeText(
                            context,
                            context.getString(R.string.share_apk_error),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            enabled = !isSharing,
            modifier = Modifier
                .height(48.dp)
                .testTag("share_apk_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = FeltEmerald,
                contentColor = CreamText
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isSharing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = BrassGold,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = "Enviar APK",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrassGold,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LobbyTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BrassGold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) WoodDark else MutedTanText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) WoodDark else MutedTanText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OnlineRoomListItem(
    match: OnlineMatch,
    actionLabel: String,
    accent: Color,
    onClick: () -> Unit
) {
    val slots = match.parsedSlots()
    val hostName = slots.firstOrNull { it.uid == match.hostUid }?.name ?: "Anfitrião"
    val occupied = slots.count { it.control == PlayerControl.HUMAN }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WoodCard.copy(alpha = 0.94f))
            .border(1.dp, WoodElevated, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Mesa de $hostName",
                style = MaterialTheme.typography.titleMedium,
                color = CreamText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Código ${match.inviteCode} • $occupied/${if (match.isDuel) 2 else 4} jogadores • ${if (match.status == "PLAYING") "Em jogo" else "A aguardar"}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MutedTanText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (match.stakeChips > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrassGold.copy(alpha = 0.16f))
                        .border(1.dp, BrassGold.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MonetizationOn,
                        contentDescription = null,
                        tint = BrassGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${formatChips(match.stakeChips)} • Pote ${formatChips(match.potChips)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrassGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(actionLabel, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RulesConfigCard(
    rules: GameRules,
    onUpdateRules: ((GameRules) -> GameRules) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(WoodCard.copy(alpha = 0.94f))
            .border(1.dp, WoodElevated, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Regras da Mesa",
            style = MaterialTheme.typography.titleLarge,
            color = BrassGold
        )

        RuleToggleRow(
            title = stringResource(R.string.rule_six_only),
            subtitle = stringResource(R.string.rule_six_only_desc),
            checked = rules.exitOnlyOnSix,
            onCheckedChange = { checked -> onUpdateRules { it.copy(exitOnlyOnSix = checked) } }
        )
        RuleToggleRow(
            title = stringResource(R.string.rule_capture_bonus),
            subtitle = stringResource(R.string.rule_capture_bonus_desc),
            checked = rules.bonusOnCapture,
            onCheckedChange = { checked -> onUpdateRules { it.copy(bonusOnCapture = checked) } }
        )
        RuleToggleRow(
            title = stringResource(R.string.rule_safe_stars),
            subtitle = stringResource(R.string.rule_safe_stars_desc),
            checked = rules.safeStarsEnabled,
            onCheckedChange = { checked -> onUpdateRules { it.copy(safeStarsEnabled = checked) } }
        )
        RuleToggleRow(
            title = stringResource(R.string.rule_dice_cup),
            subtitle = stringResource(R.string.rule_dice_cup_desc),
            checked = rules.diceCupMode,
            onCheckedChange = { checked -> onUpdateRules { it.copy(diceCupMode = checked) } }
        )
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = BrassGold,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedTanText
        )
    }
}

@Composable
private fun PresetPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(FeltEmerald)
            .border(1.dp, FeltEmeraldLight, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrassGold,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = CreamText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayerConfigCard(
    player: PlayerConfig,
    onControlChange: (PlayerControl) -> Unit,
    onNameChange: (String) -> Unit
) {
    val isActive = player.control != PlayerControl.OFF
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isActive) WoodCard else WoodSurface.copy(alpha = 0.6f))
            .border(
                width = 1.5.dp,
                color = if (isActive) player.color.primaryColor.copy(alpha = 0.7f) else WoodElevated,
                shape = RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(player.color.primaryColor.copy(alpha = if (isActive) 1f else 0.35f))
                .border(2.dp, Color.White.copy(alpha = if (isActive) 0.8f else 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (player.control) {
                    PlayerControl.HUMAN -> Icons.Filled.Person
                    PlayerControl.BOT -> Icons.Filled.Computer
                    PlayerControl.OFF -> Icons.Filled.Person
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            if (isActive) {
                BasicTextField(
                    value = player.name,
                    onValueChange = onNameChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = CreamText),
                    cursorBrush = SolidColor(BrassGold),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = player.color.defaultName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MutedTanText.copy(alpha = 0.6f)
                )
            }
            Text(
                text = player.color.defaultName,
                style = MaterialTheme.typography.labelSmall,
                color = player.color.lightColor.copy(alpha = if (isActive) 0.9f else 0.4f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ControlChip(
                label = "Eu",
                selected = player.control == PlayerControl.HUMAN,
                accent = player.color.primaryColor,
                onClick = { onControlChange(PlayerControl.HUMAN) }
            )
            ControlChip(
                label = "Bot",
                selected = player.control == PlayerControl.BOT,
                accent = player.color.primaryColor,
                onClick = { onControlChange(PlayerControl.BOT) }
            )
            ControlChip(
                label = "Off",
                selected = player.control == PlayerControl.OFF,
                accent = WoodElevated,
                onClick = { onControlChange(PlayerControl.OFF) }
            )
        }
    }
}

@Composable
private fun ControlChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent,
            selectedLabelColor = Color.White,
            containerColor = WoodSurface,
            labelColor = MutedTanText
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = WoodElevated,
            selectedBorderColor = accent
        )
    )
}

@Composable
private fun RuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = CreamText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedTanText
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = WoodDark,
                checkedTrackColor = BrassGold,
                uncheckedThumbColor = MutedTanText,
                uncheckedTrackColor = WoodElevated
            )
        )
    }
}
