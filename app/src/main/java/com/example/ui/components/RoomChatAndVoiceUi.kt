package com.example.ui.components

import android.Manifest
import com.example.BuildConfig
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.HeadsetOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.PlayerDirectoryEntry
import com.example.data.RoomChatMessage
import com.example.game.PlayerColor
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
fun RoomChatIconButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("room_chat_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = "Abrir chat da sala",
                tint = if (unreadCount > 0) BrassGold else CreamText
            )
        }
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 5.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(RedPrimary)
                    .border(1.dp, CreamText, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun RoomVoiceBar(
    isRecording: Boolean,
    micLevel: Float,
    activeSpeakerName: String?,
    speakerEnabled: Boolean,
    onStartRecording: () -> Unit,
    onStopAndSendRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenChat: (() -> Unit)? = null,
    unreadChatCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPermissionRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartRecording()
        } else {
            showPermissionRationale = true
        }
    }

    val micButtonColor by animateColorAsState(
        targetValue = if (isRecording) RedPrimary else FeltEmerald,
        animationSpec = tween(220),
        label = "mic_bg"
    )
    val animatedLevelScale by animateFloatAsState(
        targetValue = if (isRecording) 1f + (micLevel * 0.24f) else 1f,
        animationSpec = tween(90),
        label = "mic_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(WoodCard.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                color = if (isRecording) RedLight else BrassGold.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mic talk button (tap to start recording, tap again to send voice message)
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(micButtonColor)
                .clickable {
                    if (isRecording) {
                        onStopAndSendRecording()
                    } else {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            onStartRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
                .padding(horizontal = 12.dp)
                .testTag("room_mic_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .scale(animatedLevelScale)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (isRecording) 0.25f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (BuildConfig.VOICE_LIVE_ENABLED) {
                        if (isRecording) "Fechar microfone" else "Abrir microfone"
                    } else if (isRecording) "Enviar áudio" else "Falar no microfone",
                    tint = if (isRecording) Color.White else BrassGold,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    isRecording -> if (BuildConfig.VOICE_LIVE_ENABLED) "Microfone aberto · Em direto" else "A gravar… Toca p/ enviar"
                    activeSpeakerName != null -> "$activeSpeakerName está a falar…"
                    else -> if (BuildConfig.VOICE_LIVE_ENABLED) "Microfone desligado" else "Microfone da Mesa"
                },
                style = MaterialTheme.typography.labelLarge,
                color = CreamText,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isRecording && !BuildConfig.VOICE_LIVE_ENABLED) {
            IconButton(
                onClick = onCancelRecording,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(WoodSurface)
                    .testTag("room_mic_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cancelar gravação",
                    tint = RedLight
                )
            }
        } else {
            if (activeSpeakerName != null) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = "A reproduzir voz",
                    tint = FeltEmeraldLight,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onToggleSpeaker,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(WoodSurface)
                    .testTag("room_speaker_toggle")
            ) {
                Icon(
                    imageVector = if (speakerEnabled) Icons.Filled.Headset else Icons.Filled.HeadsetOff,
                    contentDescription = if (speakerEnabled) "Silenciar voz da mesa" else "Ativar voz da mesa",
                    tint = if (speakerEnabled) BrassGold else MutedTanText
                )
            }
            if (onOpenChat != null) {
                RoomChatIconButton(
                    unreadCount = unreadChatCount,
                    onClick = onOpenChat,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(WoodSurface)
                )
            }
        }
    }

    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            containerColor = WoodCard,
            titleContentColor = BrassGold,
            textContentColor = CreamText,
            title = { Text("Permissão de Microfone") },
            text = {
                Text(
                    "Para conversares por áudio na mesa do jogo, autoriza o acesso ao microfone do teu aparelho."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionRationale = false
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark)
                ) {
                    Text("Definições")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) {
                    Text("Agora não", color = MutedTanText)
                }
            }
        )
    }
}

@Composable
fun RoomChatDialog(
    messages: List<RoomChatMessage>,
    currentUserId: String,
    memberProfiles: Map<String, PlayerDirectoryEntry>,
    onSendMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val quickPhrases = remember {
        listOf("Boa jogada! 👏", "Não te errites! 😄", "Cuidado! 👀", "Estou na ficha! 🛡️", "GG! 🏆")
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WoodCard,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.76f)
                .border(1.5.dp, BrassGold.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = BrassGold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Chat da Mesa",
                            style = MaterialTheme.typography.titleLarge,
                            color = BrassGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_room_chat_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar chat", tint = CreamText)
                    }
                }

                // Messages list
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(WoodDark.copy(alpha = 0.65f))
                        .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                ) {
                    if (messages.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Nenhuma mensagem ainda.\nEnvia um olá ou usa os atalhos abaixo!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedTanText
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(messages, key = { it.id.ifBlank { "${it.senderUid}_${it.text}_${it.createdAt?.nanoseconds}" } }) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                val color = PlayerColor.entries.firstOrNull { it.name == msg.senderColor } ?: PlayerColor.RED
                                val avatarUrl = memberProfiles[msg.senderUid]?.photoUrl
                                ChatMessageRow(
                                    message = msg,
                                    isMine = isMine,
                                    accentColor = color.primaryColor,
                                    avatarUrl = avatarUrl
                                )
                            }
                        }
                    }
                }

                // Quick reaction chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPhrases.forEach { phrase ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(FeltEmerald.copy(alpha = 0.85f))
                                .border(1.dp, BrassGold.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .clickable { onSendMessage(phrase) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = phrase,
                                style = MaterialTheme.typography.labelMedium,
                                color = CreamText
                            )
                        }
                    }
                }

                // Message composer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 280) draft = it },
                        singleLine = true,
                        placeholder = {
                            Text("Escreve na sala…", color = MutedTanText.copy(alpha = 0.7f))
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
                            .testTag("room_chat_input")
                    )
                    Button(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotEmpty()) {
                                onSendMessage(clean)
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("room_chat_send_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrassGold,
                            contentColor = WoodDark
                        ),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Enviar mensagem"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: RoomChatMessage,
    isMine: Boolean,
    accentColor: Color,
    avatarUrl: String?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            PlayerAvatar(
                photoUrl = avatarUrl,
                displayName = message.senderName,
                size = 30.dp,
                borderColor = accentColor,
                fallbackColor = accentColor.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isMine) 14.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 14.dp
                    )
                )
                .background(if (isMine) FeltEmerald else WoodSurface)
                .border(
                    width = 1.dp,
                    color = if (isMine) BrassGold.copy(alpha = 0.55f) else accentColor.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isMine) 14.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 14.dp
                    )
                )
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            if (!isMine) {
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelSmall,
                    color = BrassGold,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = CreamText
            )
        }
    }
}
