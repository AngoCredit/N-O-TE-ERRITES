// NTE_DICE_152 — escolha direta, com identidade visual própria.
package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.PlayerColor
import com.example.game.TurnPhase
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodElevated

@Composable
fun DiceCupControl(
    diceValue: Int,
    diceValue2: Int,
    remainingDieIndices: List<Int>,
    selectedDieIndex: Int?,
    phase: TurnPhase,
    currentColor: PlayerColor,
    playerName: String,
    isHumanTurn: Boolean,
    diceCupMode: Boolean,
    onRollClick: () -> Unit,
    onSelectDie: (Int) -> Unit = {},
    activeBonusStep: Int? = null,
    modifier: Modifier = Modifier,
    playableDieIndices: Set<Int> = remainingDieIndices.toSet(),
    playerPhotoUrl: String? = null,
    interactionEnabled: Boolean = true,
    waitingForRoll: Boolean = phase == TurnPhase.WAITING_FOR_ROLL
) {
    val selecting = phase == TurnPhase.SELECTING_PAWN
    val rolling = phase == TurnPhase.ROLLING_DICE
    val canRoll = isHumanTurn && waitingForRoll && interactionEnabled
    val selectedValue = when (selectedDieIndex) { 0 -> diceValue; 1 -> diceValue2; else -> null }
    val actionLabel = when {
        phase == TurnPhase.GAME_OVER -> "Partida terminada"
        rolling -> "A lançar dados…"
        !isHumanTurn -> "Aguarda a tua vez"
        selecting && activeBonusStep != null -> "Bónus +$activeBonusStep · toca num peão"
        selecting && playableDieIndices.isEmpty() -> "Sem jogada disponível"
        selecting && selectedValue != null -> "$selectedValue casas · toca num peão"
        selecting -> "Toca no dado que queres usar"
        !interactionEnabled -> "A confirmar jogada…"
        waitingForRoll -> if (diceCupMode) "Toca nos dados para lançar" else "Lançar dados"
        else -> "A aguardar"
    }
    val shape = RoundedCornerShape(18.dp)
    BoxWithConstraints(
        modifier = modifier.clip(shape)
            .background(Brush.horizontalGradient(listOf(WoodCard, WoodElevated)))
            .border(1.5.dp, if (isHumanTurn) BrassGold else currentColor.primaryColor.copy(alpha = .6f), shape)
            .clickable(enabled = canRoll, onClick = onRollClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("roll_dice_button")
    ) {
        val compact = maxWidth < 310.dp
        val faceSize = if (compact) 48.dp else 56.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerAvatar(photoUrl = playerPhotoUrl, displayName = playerName,
                size = if (compact) 36.dp else 44.dp, borderColor = currentColor.primaryColor,
                borderWidth = 2.dp, fallbackColor = currentColor.darkColor)
            Column(Modifier.weight(1f)) {
                Text(playerName, color = CreamText, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(actionLabel, color = if (isHumanTurn) BrassGold else CreamText.copy(alpha = .8f),
                    style = MaterialTheme.typography.labelMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (selecting && activeBonusStep != null) {
                Box(Modifier.height(faceSize).clip(RoundedCornerShape(10.dp)).background(BrassGold)
                    .padding(horizontal = 12.dp).testTag("bonus_step_badge"), contentAlignment = Alignment.Center) {
                    Text("+$activeBonusStep", color = Color(0xFF34221A), fontWeight = FontWeight.ExtraBold)
                }
            } else {
                listOf(diceValue, diceValue2).forEachIndexed { idx, value ->
                    val available = !selecting || idx in remainingDieIndices
                    val legal = !selecting || idx in playableDieIndices
                    val highlighted = selecting && isHumanTurn && available && legal && selectedDieIndex == idx
                    val canChoose = selecting && isHumanTurn && interactionEnabled && available && legal
                    val description = when {
                        !available -> "Dado ${idx + 1}: já utilizado"
                        selecting && !legal && isHumanTurn -> "Dado ${idx + 1}: $value, sem movimento legal"
                        canRoll -> "Lançar os dois dados"
                        else -> "Dado ${idx + 1}: $value casas"
                    }
                    val slotShape = RoundedCornerShape(11.dp)
                    Box(Modifier.size(faceSize).alpha(if (!available) .32f else if (selecting && isHumanTurn && !legal) .54f else 1f)
                        .clip(slotShape).background(if (highlighted) BrassGold else Color(0xFF856846))
                        .border(if (highlighted) 2.5.dp else 1.dp, if (highlighted) Color(0xFFFFF0AA) else Color(0xFFC49B64), slotShape)
                        .clickable(enabled = canChoose || canRoll, role = Role.Button) {
                            if (canRoll) onRollClick() else onSelectDie(idx)
                        }
                        .semantics { contentDescription = description; selected = highlighted }
                        .testTag("die_slot_$idx").padding(3.dp), contentAlignment = Alignment.Center) {
                        if (rolling) {
                            Dice3DCube(value = value, accentColor = currentColor.primaryColor,
                                isRolling = true, isSelected = false, dimmed = false, spinSeed = idx,
                                modifier = Modifier.fillMaxSize())
                        } else {
                            DiceFace(value = value, selected = highlighted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiceFace(value: Int, selected: Boolean) {
    val positions = when (value.coerceIn(1, 6)) {
        1 -> listOf(4)
        2 -> listOf(0, 8)
        3 -> listOf(0, 4, 8)
        4 -> listOf(0, 2, 6, 8)
        5 -> listOf(0, 2, 4, 6, 8)
        else -> listOf(0, 2, 3, 5, 6, 8)
    }
    val radiusShape = RoundedCornerShape(8.dp)
    Box(Modifier.fillMaxSize().clip(radiusShape).background(
        Brush.verticalGradient(if (selected) listOf(Color(0xFFFFF5D5), Color(0xFFF4D38D))
        else listOf(Color(0xFFFFFBF2), Color(0xFFD3C5B2)))
    ).border(1.dp, Color(0xFFB6A284), radiusShape)) {
        Canvas(Modifier.fillMaxSize()) {
            val side = size.minDimension
            val r = side * .075f
            for (position in positions) {
                val center = Offset(size.width*(.24f + .26f*(position%3)),
                    size.height*(.24f + .26f*(position/3)))
                drawCircle(Color.White.copy(alpha = .75f), r*1.12f, center + Offset(0f, 1.2f))
                drawCircle(if (selected) Color(0xFF663B25) else Color(0xFF282B31), r, center)
            }
        }
    }
}
