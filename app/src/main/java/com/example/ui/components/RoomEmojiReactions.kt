package com.example.ui.components

import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.game.PlayerColor
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated
import com.example.ui.theme.WoodSurface
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class TableEmojiReaction(
    val id: String,
    val label: String,
    val fallbackGlyph: String,
    @RawRes val rawResId: Int,
    val glowColor: Color
) {
    LAUGH("LAUGH", "Risos", "😂", R.raw.lottie_emoji_laugh, Color(0xFFFFD54F)),
    HEART("HEART", "Amor", "😍", R.raw.lottie_emoji_heart, Color(0xFFFF4D6D)),
    FIRE("FIRE", "Fogo", "🔥", R.raw.lottie_emoji_fire, Color(0xFFFF7A22)),
    PARTY("PARTY", "Festa", "🥳", R.raw.lottie_emoji_party, Color(0xFF4DD0E1)),
    CLAP("CLAP", "Palmas", "👏", R.raw.lottie_emoji_clap, Color(0xFFFFCA28)),
    ANGRY("ANGRY", "Irritado", "😡", R.raw.lottie_emoji_angry, Color(0xFFFF5252)),
    SHOCK("SHOCK", "Choque", "😱", R.raw.lottie_emoji_shock, Color(0xFF40C4FF)),
    TROPHY("TROPHY", "Troféu", "🏆", R.raw.lottie_emoji_trophy, Color(0xFFFFD740));

    companion object {
        fun fromId(id: String): TableEmojiReaction? = entries.firstOrNull { it.id == id }
    }
}

data class ActiveEmojiBurst(
    val key: String,
    val emoji: TableEmojiReaction,
    val senderName: String,
    val senderColor: PlayerColor,
    val horizontalBias: Float = 0f
)

@Composable
fun LottieEmojiIcon(
    emoji: TableEmojiReaction,
    size: Dp,
    iterations: Int = LottieConstants.IterateForever,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(emoji.rawResId))
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (composition != null) {
            LottieAnimation(
                composition = composition,
                iterations = iterations,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = emoji.fallbackGlyph,
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}

@Composable
fun EmojiPickerToggleButton(
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (expanded) BrassGold.copy(alpha = 0.22f) else WoodSurface)
            .border(
                width = 1.dp,
                color = if (expanded) BrassGold else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .testTag("emoji_picker_toggle")
    ) {
        Icon(
            imageVector = Icons.Filled.EmojiEmotions,
            contentDescription = "Enviar emoji animado",
            tint = BrassGold
        )
    }
}

@Composable
fun RoomEmojiPickerBar(
    visible: Boolean,
    onSelectEmoji: (TableEmojiReaction) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WoodCard.copy(alpha = 0.96f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, BrassGold.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableEmojiReaction.entries.forEach { emoji ->
                    Column(
                        modifier = Modifier
                            .size(width = 56.dp, height = 60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(WoodElevated.copy(alpha = 0.72f))
                            .border(1.dp, emoji.glowColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable { onSelectEmoji(emoji) }
                            .padding(4.dp)
                            .testTag("send_emoji_${emoji.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LottieEmojiIcon(emoji = emoji, size = 34.dp)
                        Text(
                            text = emoji.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = CreamText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BoardEmojiBurstOverlay(
    bursts: List<ActiveEmojiBurst>,
    modifier: Modifier = Modifier
) {
    if (bursts.isEmpty()) return
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        bursts.forEach { burst ->
            androidx.compose.runtime.key(burst.key) {
                SingleEmojiBurstItem(burst = burst)
            }
        }
    }
}

@Composable
private fun SingleEmojiBurstItem(
    burst: ActiveEmojiBurst
) {
    val popScale = remember(burst.key) { Animatable(0.25f) }
    val driftY = remember(burst.key) { Animatable(48f) }
    val alphaAnim = remember(burst.key) { Animatable(1f) }
    val sparkProgress = remember(burst.key) { Animatable(0f) }

    LaunchedEffect(burst.key) {
        launch {
            popScale.animateTo(
                targetValue = 1.08f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            driftY.animateTo(
                targetValue = -110f,
                animationSpec = tween(durationMillis = 2300, easing = FastOutSlowInEasing)
            )
        }
        launch {
            sparkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
            )
        }
        kotlinx.coroutines.delay(1750L)
        alphaAnim.animateTo(0f, animationSpec = tween(550))
    }

    val xShiftDp = (burst.horizontalBias * 64f).dp

    Box(
        modifier = Modifier
            .offset(x = xShiftDp)
            .offset { IntOffset(0, driftY.value.roundToInt()) }
            .scale(popScale.value)
            .alpha(alphaAnim.value),
        contentAlignment = Alignment.Center
    ) {
        // Particle burst halo
        Canvas(modifier = Modifier.size(168.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.48f
            val p = sparkProgress.value
            val glowAlpha = (1f - p * 0.7f).coerceIn(0f, 1f) * 0.45f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        burst.emoji.glowColor.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            val particleAlpha = (1f - p).coerceIn(0f, 1f)
            if (particleAlpha > 0.02f) {
                val count = 12
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i) / count
                    val dist = maxR * (0.28f + p * 0.68f)
                    val px = center.x + (cos(angle) * dist).toFloat()
                    val py = center.y + (sin(angle) * dist).toFloat()
                    val r = (6.dp.toPx() * (1f - p * 0.6f)).coerceAtLeast(1.5f)
                    drawCircle(
                        color = (if (i % 2 == 0) burst.emoji.glowColor else BrassGold).copy(alpha = particleAlpha),
                        radius = r,
                        center = Offset(px, py)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LottieEmojiIcon(
                emoji = burst.emoji,
                size = 116.dp,
                iterations = 2
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(WoodDark.copy(alpha = 0.88f))
                    .border(1.2.dp, burst.senderColor.primaryColor, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(burst.senderColor.primaryColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = burst.senderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = CreamText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
