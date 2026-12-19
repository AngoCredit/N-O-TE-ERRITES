// NTE_VISUAL_131
package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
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
    selectedDieIndex: Int,
    phase: TurnPhase,
    currentColor: PlayerColor,
    playerName: String,
    isHumanTurn: Boolean,
    diceCupMode: Boolean,
    onRollClick: () -> Unit,
    onSelectDie: (Int) -> Unit = {},
    activeBonusStep: Int? = null,
    modifier: Modifier = Modifier
) {
    val canRoll = isHumanTurn && phase == TurnPhase.WAITING_FOR_ROLL
    val isRolling = phase == TurnPhase.ROLLING_DICE
    val isSelecting = phase == TurnPhase.SELECTING_PAWN

    val infiniteTransition = rememberInfiniteTransition(label = "dice_roll")
    val readyPulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ready_pulse"
    )

    val diceScale by animateFloatAsState(
        targetValue = if (isRolling) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 350f),
        label = "dice_scale"
    )

    val activeDieVal = if (selectedDieIndex == 1) diceValue2 else diceValue
    val actionLabel = when {
        isRolling && diceCupMode -> "A agitar os dados…"
        isRolling -> "A rodar…"
        isSelecting && activeBonusStep != null && isHumanTurn ->
            "Bónus +$activeBonusStep! Escolhe um peão"
        isSelecting && activeBonusStep != null ->
            "$playerName: Bónus +$activeBonusStep…"
        isSelecting && isHumanTurn && remainingDieIndices.size > 1 ->
            "Toca num dado ($activeDieVal) ou peão"
        isSelecting && isHumanTurn ->
            "Move um peão ($activeDieVal)"
        !isHumanTurn -> "$playerName: ${stringResource(R.string.bot_thinking)}"
        diceCupMode -> stringResource(R.string.shake_cup)
        else -> stringResource(R.string.roll_dice)
    }

    Row(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF1F3633), Color(0xFF17242E))
                )
            )
            .border(
                width = 2.dp,
                color = if (canRoll) BrassGold else currentColor.primaryColor.copy(alpha = 0.65f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(
                enabled = canRoll,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = BrassGold),
                onClick = onRollClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("roll_dice_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Two True 3D Perspective Ivory Dice side-by-side (or Bonus badge when +20/+10 active)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelecting && activeBonusStep != null) {
                Box(
                    modifier = Modifier
                        .height(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BrassGold)
                        .border(2.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp)
                        .testTag("bonus_step_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+$activeBonusStep",
                        style = MaterialTheme.typography.headlineMedium,
                        color = com.example.ui.theme.WoodDark,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                listOf(0 to diceValue, 1 to diceValue2).forEach { (slotIdx, value) ->
                    val isAvailable = !isSelecting || slotIdx in remainingDieIndices
                    val isSelected = isSelecting && isAvailable && selectedDieIndex == slotIdx
                    val canSwitchThisDie = isSelecting && isHumanTurn && isAvailable && remainingDieIndices.size > 1
                    val slotScale = when {
                        isSelected -> 1.07f
                        canRoll -> readyPulse
                        isRolling -> diceScale
                        !isAvailable -> 0.88f
                        else -> 1f
                    }

                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .scale(slotScale)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (isSelected) {
                                    Modifier.background(BrassGold.copy(alpha = 0.14f))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(enabled = canSwitchThisDie) { onSelectDie(slotIdx) }
                            .testTag("die_slot_$slotIdx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Dice3DCube(
                            value = value,
                            accentColor = currentColor.primaryColor,
                            isRolling = isRolling,
                            isSelected = isSelected,
                            dimmed = !isAvailable,
                            spinSeed = slotIdx,
                            modifier = Modifier.size(58.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right: Turn prompt & action button pill
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(currentColor.primaryColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.turn_of, playerName),
                    style = MaterialTheme.typography.titleMedium,
                    color = CreamText,
                    maxLines = 1
                )
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (canRoll || isSelecting) BrassGold else CreamText.copy(alpha = 0.85f),
                maxLines = 1
            )
        }

        if (canRoll) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(currentColor.primaryColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Casino,
                    contentDescription = stringResource(R.string.roll_dice),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}
