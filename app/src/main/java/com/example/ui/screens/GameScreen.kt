// NTE_VISUAL_131
package com.example.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.ui.components.NteMatchWallet
import com.example.ui.components.NteVictoryMedallion
import com.example.ui.components.VictoryReactionBadge
import com.example.ui.components.nteResultGradient
import com.example.ui.components.nteTableGradient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.example.ui.components.BoardWithModernEffects
import com.example.ui.components.DiceCupControl
import com.example.ui.components.rememberTableDieSelection
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.LudoBoardView
import com.example.ui.components.RulesDialog
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import com.example.ui.theme.MutedTanText
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated

@Composable
fun GameScreen(
    state: GameState,
    soundEnabled: Boolean,
    onRollClick: () -> Unit,
    onSelectDie: (Int) -> Unit,
    onPawnClick: (Pawn, Int?) -> Unit,
    onToggleSound: () -> Unit,
    onRestartMatch: () -> Unit,
    onExitToLobby: () -> Unit,
    localPhotoUrl: String? = null,
    walletChips: Long? = null
) {
    // An already-finished game reopened after rotation/navigation must not replay its victory sound.
    var observedPlaying by remember { mutableStateOf(state.phase != TurnPhase.GAME_OVER) }
    SideEffect { if (state.phase != TurnPhase.GAME_OVER) observedPlaying = true }
    var showRules by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    val diceSelection = rememberTableDieSelection(state, state.currentPlayer.control == PlayerControl.HUMAN)
    val soloHumanPhoto = localPhotoUrl.takeIf { state.activePlayers.count { it.control == PlayerControl.HUMAN } == 1 }


    BackHandler {
        if (state.phase == TurnPhase.GAME_OVER) {
            onExitToLobby()
        } else {
            showExitConfirm = true
        }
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

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val isWideLandscape = maxWidth > maxHeight && maxWidth >= 600.dp

            if (isWideLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BoardWithModernEffects(
                        state = state,
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f, fill = false)
                    ) {
                        LudoBoardView(
                            state = state,
                            onPawnClick = onPawnClick,
                            canSelectPawn = state.currentPlayer.control == PlayerControl.HUMAN,
                            chosenDieIndex = diceSelection.selected,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        TopGameBar(
                            onBackClick = {
                                if (state.phase == TurnPhase.GAME_OVER) onExitToLobby()
                                else showExitConfirm = true
                            },
                            onRulesClick = { showRules = true },
                            onSoundClick = onToggleSound,
                            onRestartClick = onRestartMatch,
                            soundEnabled = soundEnabled
                        )
                        NteMatchWallet(chips = walletChips)
                        EventCalloutBanner(state)
                        PlayerScoreStrip(state, soloHumanPhoto = soloHumanPhoto)
                        DiceCupControl(
                            diceValue = state.diceValue,
                            diceValue2 = state.diceValue2,
                            remainingDieIndices = state.remainingDieIndices,
                            selectedDieIndex = diceSelection.selected,
                        playableDieIndices = diceSelection.playable,
                            phase = state.phase,
                            currentColor = state.currentPlayer.color,
                            playerName = state.currentPlayer.name,
                            playerPhotoUrl = soloHumanPhoto.takeIf { state.currentPlayer.control == PlayerControl.HUMAN },
                            isHumanTurn = state.currentPlayer.control == PlayerControl.HUMAN,
                            diceCupMode = state.rules.diceCupMode,
                            onRollClick = onRollClick,
                            onSelectDie = diceSelection.select,
                            activeBonusStep = state.activeBonusStep,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    TopGameBar(
                        onBackClick = {
                            if (state.phase == TurnPhase.GAME_OVER) onExitToLobby()
                            else showExitConfirm = true
                        },
                        onRulesClick = { showRules = true },
                        onSoundClick = onToggleSound,
                        onRestartClick = onRestartMatch,
                        soundEnabled = soundEnabled,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                    )

                    NteMatchWallet(chips = walletChips, modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp))
                    EventCalloutBanner(
                        state = state,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                    )

                    PlayerScoreStrip(
                        state = state,
                        soloHumanPhoto = soloHumanPhoto,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                    )

                    BoardWithModernEffects(
                        state = state,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .weight(1f, fill = false)
                            .padding(vertical = 6.dp)
                    ) {
                        LudoBoardView(
                            state = state,
                            onPawnClick = onPawnClick,
                            canSelectPawn = state.currentPlayer.control == PlayerControl.HUMAN,
                            chosenDieIndex = diceSelection.selected,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    DiceCupControl(
                        diceValue = state.diceValue,
                        diceValue2 = state.diceValue2,
                        remainingDieIndices = state.remainingDieIndices,
                        selectedDieIndex = diceSelection.selected,
                        playableDieIndices = diceSelection.playable,
                        phase = state.phase,
                        currentColor = state.currentPlayer.color,
                        playerName = state.currentPlayer.name,
                            playerPhotoUrl = soloHumanPhoto.takeIf { state.currentPlayer.control == PlayerControl.HUMAN },
                        isHumanTurn = state.currentPlayer.control == PlayerControl.HUMAN,
                        diceCupMode = state.rules.diceCupMode,
                        onRollClick = onRollClick,
                        onSelectDie = diceSelection.select,
                        activeBonusStep = state.activeBonusStep,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
                    )
                }
            }
        }
    }

    if (showRules) {
        RulesDialog(onDismiss = { showRules = false })
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = WoodCard,
            titleContentColor = CreamText,
            textContentColor = MutedTanText,
            title = { Text(stringResource(R.string.confirm_exit_title)) },
            text = { Text(stringResource(R.string.confirm_exit_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        onExitToLobby()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark)
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = CreamText)
                }
            }
        )
    }

    if (state.phase == TurnPhase.GAME_OVER) {
        VictoryPodiumDialog(
            state = state,
            soundAllowed = observedPlaying,
            onPlayAgain = onRestartMatch,
            onExit = onExitToLobby
        )
    }
}

@Composable
private fun TopGameBar(
    onBackClick: () -> Unit,
    onRulesClick: () -> Unit,
    onSoundClick: () -> Unit,
    onRestartClick: () -> Unit,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.size(48.dp).testTag("game_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = CreamText
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = BrassGold
            )
        }

        Row {
            IconButton(
                onClick = onRulesClick,
                modifier = Modifier.size(48.dp).testTag("game_rules_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MenuBook,
                    contentDescription = stringResource(R.string.cd_rules),
                    tint = CreamText
                )
            }
            IconButton(
                onClick = onSoundClick,
                modifier = Modifier.size(48.dp).testTag("game_sound_button")
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.cd_sound_toggle),
                    tint = if (soundEnabled) CreamText else MutedTanText
                )
            }
            IconButton(
                onClick = onRestartClick,
                modifier = Modifier.size(48.dp).testTag("game_restart_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.cd_restart),
                    tint = CreamText
                )
            }
        }
    }
}

@Composable
private fun EventCalloutBanner(
    state: GameState,
    modifier: Modifier = Modifier
) {
    val banner = state.eventBanner ?: return
    AnimatedContent(
        targetState = banner,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "event_banner",
        modifier = modifier
    ) { currentBanner ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (currentBanner.isCapture) {
                        currentBanner.accentColor.primaryColor.copy(alpha = 0.28f)
                    } else {
                        WoodCard.copy(alpha = 0.88f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = currentBanner.accentColor.primaryColor.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = currentBanner.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (currentBanner.isCapture) FontWeight.Bold else FontWeight.Medium,
                color = CreamText,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlayerScoreStrip(
    state: GameState,
    modifier: Modifier = Modifier,
    soloHumanPhoto: String? = null
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.activePlayers.forEach { player ->
            val isTurn = player.color == state.currentPlayer.color && state.phase != TurnPhase.GAME_OVER
            val finishedCount = state.pawns.count { it.color == player.color && it.isFinished }
            PlayerMiniCard(
                player = player,
                photoUrl = soloHumanPhoto.takeIf { player.control == PlayerControl.HUMAN },
                finishedCount = finishedCount,
                isTurn = isTurn,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PlayerMiniCard(
    player: PlayerConfig,
    photoUrl: String?,
    finishedCount: Int,
    isTurn: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                        if (isTurn) listOf(player.color.darkColor, Color(0xFF202C30))
                        else listOf(Color(0xFF30423F), Color(0xFF18252C))
                    ))
            .border(
                width = if (isTurn) 2.dp else 1.dp,
                color = if (isTurn) BrassGold else WoodElevated,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlayerAvatar(photoUrl = photoUrl, displayName = player.name, size = 34.dp,
            borderColor = if (isTurn) BrassGold else player.color.primaryColor, fallbackColor = player.color.darkColor)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = player.name,
            style = MaterialTheme.typography.labelSmall,
            color = CreamText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { idx ->
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (idx < finishedCount) BrassGold else player.color.primaryColor.copy(alpha = 0.45f)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun VictoryPodiumDialog(
    state: GameState,
    soundAllowed: Boolean,
    onPlayAgain: () -> Unit,
    onExit: () -> Unit
) {
    val winnerColor = state.finishedOrder.firstOrNull() ?: state.currentPlayer.color
    val winner = state.activePlayers.firstOrNull { it.color == winnerColor } ?: state.currentPlayer

    // Rank all active players by finish order then total pawn progress
    val rankedPlayers = state.activePlayers.sortedWith(
        compareBy<PlayerConfig> { p ->
            val idx = state.finishedOrder.indexOf(p.color)
            if (idx >= 0) idx else Int.MAX_VALUE
        }.thenByDescending { p ->
            state.pawns.filter { it.color == p.color }.sumOf { it.progress.coerceAtLeast(0) }
        }
    )

    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF18252C),
            tonalElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(2.dp, BrassGold, RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier.background(nteResultGradient()).verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    NteVictoryMedallion()
                    VictoryReactionBadge(soundAllowed = soundAllowed)
                }

                Text(
                    text = stringResource(R.string.victory_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = BrassGold
                )
                Text(
                    text = stringResource(R.string.victory_subtitle, winner.name),
                    style = MaterialTheme.typography.titleMedium,
                    color = CreamText,
                    textAlign = TextAlign.Center
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rankedPlayers.forEachIndexed { index, player ->
                        val stats = state.matchStats[player.color]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF2A3D3C))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${index + 1}º",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (index == 0) BrassGold else MutedTanText
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(player.color.primaryColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CreamText
                                )
                            }
                            Text(
                                text = "Comidas: ${stats?.captures ?: 0} • 6s: ${stats?.sixesRolled ?: 0}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedTanText
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("victory_play_again_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = WoodDark),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.play_again),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("victory_exit_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.back_to_lobby),
                        color = CreamText
                    )
                }
            }
        }
    }
}
