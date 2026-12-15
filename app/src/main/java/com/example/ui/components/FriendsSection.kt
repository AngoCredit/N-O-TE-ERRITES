package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Friendship
import com.example.data.GameInvite
import com.example.data.OnlineMatch
import com.example.data.OnlineMatchRepository
import com.example.data.PlayerDirectoryEntry
import com.example.ui.UiState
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
fun IncomingGameInvitesBanner(
    invites: List<GameInvite>,
    isBusy: Boolean,
    onAccept: (GameInvite) -> Unit,
    onDecline: (GameInvite) -> Unit,
    modifier: Modifier = Modifier
) {
    if (invites.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FeltEmerald.copy(alpha = 0.92f))
            .border(1.5.dp, BrassGold, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = null,
                tint = BrassGold,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (invites.size == 1) "Convite para Jogar!" else "${invites.size} Convites para Jogar!",
                style = MaterialTheme.typography.titleMedium,
                color = BrassGold,
                fontWeight = FontWeight.Bold
            )
        }

        invites.forEach { invite ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(WoodDark.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${invite.fromName} convidou-te!",
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Sala ${invite.inviteCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrassGold
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { onDecline(invite) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("decline_game_invite_${invite.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Recusar convite",
                            tint = RedLight
                        )
                    }
                    Button(
                        onClick = { onAccept(invite) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("accept_game_invite_${invite.id}"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrassGold,
                            contentColor = WoodDark
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Entrar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun FriendsTabContent(
    currentUserId: String,
    myPlayerProfile: PlayerDirectoryEntry?,
    friendProfilesMap: Map<String, PlayerDirectoryEntry>,
    friendshipsState: UiState<List<Friendship>>,
    incomingInvitesState: UiState<List<GameInvite>>,
    recentPlayers: List<PlayerDirectoryEntry>,
    searchQuery: String,
    searchResults: List<PlayerDirectoryEntry>,
    isSearchingPlayers: Boolean,
    isBusy: Boolean,
    socialNotice: String?,
    onDismissNotice: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendFriendRequest: (PlayerDirectoryEntry) -> Unit,
    onRespondFriendRequest: (Friendship, Boolean) -> Unit,
    onRemoveFriendship: (String) -> Unit,
    onInviteFriendToPlay: (friendUid: String, friendName: String) -> Unit,
    onRespondGameInvite: (GameInvite, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val myFriendCode = myPlayerProfile?.friendCode?.takeIf { it.isNotBlank() }
        ?: remember(currentUserId) { OnlineMatchRepository.friendCodeForUid(currentUserId) }
    var codeCopied by remember { mutableStateOf(false) }

    val friendships = (friendshipsState as? UiState.Success)?.data.orEmpty()
    val incomingFriendRequests = remember(friendships, currentUserId) {
        friendships.filter { it.status == "PENDING" && it.recipientUid == currentUserId }
    }
    val outgoingFriendRequests = remember(friendships, currentUserId) {
        friendships.filter { it.status == "PENDING" && it.requesterUid == currentUserId }
    }
    val acceptedFriends = remember(friendships) {
        friendships.filter { it.status == "ACCEPTED" }
    }
    val friendshipByOtherUid = remember(friendships, currentUserId) {
        friendships.associateBy { it.otherUserId(currentUserId) }
    }
    val pendingInvites = (incomingInvitesState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Social feedback banner
        if (socialNotice != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FeltEmerald.copy(alpha = 0.85f))
                        .border(1.dp, BrassGold.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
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
                    IconButton(onClick = onDismissNotice, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar aviso", tint = CreamText)
                    }
                }
            }
        }

        // My friend code card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(WoodCard.copy(alpha = 0.94f))
                    .border(1.dp, BrassGold.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PlayerAvatar(
                    photoUrl = myPlayerProfile?.photoUrl,
                    displayName = myPlayerProfile?.displayName ?: "Eu",
                    size = 48.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "O TEU CÓDIGO DE JOGADOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedTanText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = myFriendCode,
                        style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 3.sp),
                        color = BrassGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Partilha este código para receberes pedidos de amizade",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = MutedTanText
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Código de Jogador", myFriendCode))
                        codeCopied = true
                        Toast.makeText(context, "Código $myFriendCode copiado!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("copy_friend_code_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = BrassGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (codeCopied) "Copiado!" else "Copiar", color = CreamText)
                }
            }
        }

        // Incoming match invites inside Friends tab as well
        if (pendingInvites.isNotEmpty()) {
            item {
                IncomingGameInvitesBanner(
                    invites = pendingInvites,
                    isBusy = isBusy,
                    onAccept = { onRespondGameInvite(it, true) },
                    onDecline = { onRespondGameInvite(it, false) }
                )
            }
        }

        // Incoming Friend Requests
        if (incomingFriendRequests.isNotEmpty()) {
            item {
                Text(
                    text = "Solicitações de Amizade (${incomingFriendRequests.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = BrassGold
                )
            }
            items(incomingFriendRequests, key = { "freq_in_${it.id}" }) { req ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(WoodCard.copy(alpha = 0.94f))
                        .border(1.dp, BrassGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(FeltEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = BrassGold, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = req.requesterName,
                                style = MaterialTheme.typography.titleMedium,
                                color = CreamText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Quer ser teu amigo",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = MutedTanText
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { onRespondFriendRequest(req, false) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("decline_friend_${req.id}")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Recusar solicitação", tint = RedLight)
                        }
                        Button(
                            onClick = { onRespondFriendRequest(req, true) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("accept_friend_${req.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Aceitar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Accepted Friends list
        item {
            Text(
                text = "Meus Amigos (${acceptedFriends.size})",
                style = MaterialTheme.typography.titleLarge,
                color = CreamText
            )
        }
        when (friendshipsState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrassGold, modifier = Modifier.size(28.dp))
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(text = friendshipsState.message, color = RedLight, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Success -> {
                if (acceptedFriends.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(WoodCard.copy(alpha = 0.72f))
                                .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Ainda não tens amigos adicionados. Procura jogadores abaixo pelo nome ou código!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedTanText
                            )
                        }
                    }
                } else {
                    items(acceptedFriends, key = { "friend_${it.id}" }) { friendship ->
                        val friendUid = friendship.otherUserId(currentUserId)
                        val friendName = friendship.otherUserName(currentUserId)
                        val friendProfile = friendProfilesMap[friendUid]
                        val isFriendOnline = friendProfile?.let {
                            val lastSec = it.lastSeenAt?.seconds ?: it.updatedAt?.seconds ?: 0L
                            it.onlineNow && (System.currentTimeMillis() / 1000L - lastSec) <= 150L
                        } == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(WoodCard.copy(alpha = 0.94f))
                                .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box {
                                    PlayerAvatar(
                                        photoUrl = friendProfile?.photoUrl,
                                        displayName = friendName,
                                        size = 42.dp,
                                        borderColor = if (isFriendOnline) FeltEmeraldLight else BrassGold
                                    )
                                    if (isFriendOnline) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(FeltEmeraldLight)
                                                .border(1.5.dp, WoodCard, CircleShape)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = friendName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = CreamText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isFriendOnline) "Online agora" else "Amigo conectado",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isFriendOnline) FeltEmeraldLight else MutedTanText
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { onInviteFriendToPlay(friendUid, friendName) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("invite_friend_play_$friendUid"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FeltEmerald, contentColor = CreamText),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = BrassGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Convidar", fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { onRemoveFriendship(friendship.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("remove_friend_${friendship.id}")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remover amigo", tint = MutedTanText)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Player discovery & search
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(WoodCard.copy(alpha = 0.94f))
                    .border(1.dp, WoodElevated, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Procurar Jogadores",
                    style = MaterialTheme.typography.titleLarge,
                    color = BrassGold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = BrassGold)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpar pesquisa", tint = MutedTanText)
                            }
                        }
                    },
                    placeholder = {
                        Text("Nome ou código de 6 dígitos", color = MutedTanText.copy(alpha = 0.65f))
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
                        .fillMaxWidth()
                        .testTag("player_search_input")
                )

                val displayedPlayers = if (searchQuery.isNotBlank()) searchResults else recentPlayers
                if (isSearchingPlayers) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrassGold, modifier = Modifier.size(24.dp))
                    }
                } else if (displayedPlayers.isEmpty()) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "Nenhum jogador encontrado para \"$searchQuery\"." else "Outros jogadores online aparecerão aqui.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedTanText
                    )
                } else {
                    Text(
                        text = if (searchQuery.isNotBlank()) "Resultados" else "Jogadores Recentes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedTanText
                    )
                    displayedPlayers.forEach { player ->
                        val relation = friendshipByOtherUid[player.userId]
                        PlayerDirectoryRow(
                            player = player,
                            currentUserId = currentUserId,
                            relation = relation,
                            onAddFriend = { onSendFriendRequest(player) },
                            onAcceptRequest = { relation?.let { onRespondFriendRequest(it, true) } },
                            onCancelOrRemove = { relation?.let { onRemoveFriendship(it.id) } }
                        )
                    }
                }
            }
        }

        // Outgoing pending friend requests
        if (outgoingFriendRequests.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Solicitações Enviadas (${outgoingFriendRequests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MutedTanText
                    )
                    outgoingFriendRequests.forEach { req ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(WoodSurface)
                                .border(1.dp, WoodElevated, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.recipientName, style = MaterialTheme.typography.titleMedium, color = CreamText)
                                Text("A aguardar resposta…", style = MaterialTheme.typography.labelSmall, color = MutedTanText)
                            }
                            OutlinedButton(
                                onClick = { onRemoveFriendship(req.id) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancelar", color = RedLight)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun PlayerDirectoryRow(
    player: PlayerDirectoryEntry,
    currentUserId: String,
    relation: Friendship?,
    onAddFriend: () -> Unit,
    onAcceptRequest: () -> Unit,
    onCancelOrRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WoodSurface)
            .border(1.dp, WoodElevated, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            val isOnline = run {
                val lastSec = player.lastSeenAt?.seconds ?: player.updatedAt?.seconds ?: 0L
                player.onlineNow && (System.currentTimeMillis() / 1000L - lastSec) <= 150L
            }
            Box {
                PlayerAvatar(
                    photoUrl = player.photoUrl,
                    displayName = player.displayName,
                    size = 38.dp,
                    borderColor = if (isOnline) FeltEmeraldLight else WoodElevated
                )
                if (isOnline) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(FeltEmeraldLight)
                            .border(1.5.dp, WoodSurface, CircleShape)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = player.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = CreamText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = (if (isOnline) "Online • " else "") + "Cód. ${player.friendCode} • ${player.wins} vitórias",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOnline) FeltEmeraldLight else MutedTanText
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))

        when {
            relation?.status == "ACCEPTED" -> {
                Text(
                    text = "Amigo ✓",
                    style = MaterialTheme.typography.labelLarge,
                    color = FeltEmeraldLight,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            relation?.status == "PENDING" && relation.requesterUid == currentUserId -> {
                OutlinedButton(
                    onClick = onCancelOrRemove,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Enviado", color = MutedTanText)
                }
            }
            relation?.status == "PENDING" && relation.recipientUid == currentUserId -> {
                Button(
                    onClick = onAcceptRequest,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Aceitar", fontWeight = FontWeight.Bold)
                }
            }
            else -> {
                Button(
                    onClick = onAddFriend,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_friend_${player.userId}"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Adicionar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun InviteFriendsRoomCard(
    match: OnlineMatch,
    currentUserId: String,
    friendshipsState: UiState<List<Friendship>>,
    friendProfilesMap: Map<String, PlayerDirectoryEntry>,
    sentInvites: List<GameInvite>,
    onInviteFriend: (friendUid: String, friendName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val acceptedFriends = remember(friendshipsState) {
        (friendshipsState as? UiState.Success)?.data
            ?.filter { it.status == "ACCEPTED" }
            .orEmpty()
    }
    val inviteStatusByUid = remember(sentInvites, match.id) {
        sentInvites
            .filter { it.matchId == match.id }
            .associate { it.toUid to it.status }
    }
    val availableFriends = remember(acceptedFriends, match.memberUids, currentUserId) {
        acceptedFriends.filter { it.otherUserId(currentUserId) !in match.memberUids }
    }

    if (availableFriends.isEmpty() || match.memberUids.size >= 4) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WoodCard.copy(alpha = 0.94f))
            .border(1.dp, FeltEmeraldLight.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Group, contentDescription = null, tint = BrassGold, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Convidar Amigos para esta Sala",
                style = MaterialTheme.typography.titleMedium,
                color = BrassGold
            )
        }

        availableFriends.forEach { friendship ->
            val friendUid = friendship.otherUserId(currentUserId)
            val friendName = friendship.otherUserName(currentUserId)
            val invStatus = inviteStatusByUid[friendUid]
            val friendPhoto = friendProfilesMap[friendUid]?.photoUrl

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(WoodSurface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    PlayerAvatar(
                        photoUrl = friendPhoto,
                        displayName = friendName,
                        size = 34.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = friendName,
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                when (invStatus) {
                    "PENDING" -> {
                        Text(
                            text = "Convidado ✓",
                            style = MaterialTheme.typography.labelLarge,
                            color = FeltEmeraldLight,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    "ACCEPTED" -> {
                        Text(
                            text = "Aceite ✓",
                            style = MaterialTheme.typography.labelLarge,
                            color = BrassGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    else -> {
                        Button(
                            onClick = { onInviteFriend(friendUid, friendName) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("room_invite_friend_$friendUid"),
                            colors = ButtonDefaults.buttonColors(containerColor = FeltEmerald, contentColor = CreamText),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = BrassGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Convidar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
