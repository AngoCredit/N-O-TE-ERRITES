package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.game.GameEngine
import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.TurnPhase
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.RedLight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private data class SparkParticle(
    val angleRad: Float,
    val speedNorm: Float,
    val radiusDp: Float,
    val color: Color,
    val isStar: Boolean
)

@Composable
fun BoardWithModernEffects(
    state: GameState,
    modifier: Modifier = Modifier,
    boardContent: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "board_ambient_fx")
    val ambientPulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_pulse"
    )

    val shakeAnim = remember { Animatable(0f) }
    val captureProgress = remember { Animatable(1f) }
    val goalProgress = remember { Animatable(1f) }
    val rollFlashProgress = remember { Animatable(1f) }

    var lastCaptureBannerId by remember { mutableLongStateOf(-1L) }
    var lastGoalCount by remember { mutableIntStateOf(state.pawns.count { it.isFinished }) }
    var wasSelectingWithHighRoll by remember { mutableStateOf(false) }

    val captureParticles = remember {
        val palette = listOf(BrassGold, RedLight, Color(0xFFFFD54F), Color.White)
        List(22) { idx ->
            SparkParticle(
                angleRad = (idx / 22f) * (2f * PI.toFloat()) + Random.nextFloat() * 0.25f,
                speedNorm = 0.16f + Random.nextFloat() * 0.28f,
                radiusDp = 3f + Random.nextFloat() * 4.5f,
                color = palette[idx % palette.size],
                isStar = idx % 3 == 0
            )
        }
    }

    val goalParticles = remember {
        val palette = listOf(
            BrassGold,
            PlayerColor.RED.lightColor,
            PlayerColor.BLUE.lightColor,
            PlayerColor.GREEN.lightColor,
            PlayerColor.PURPLE.lightColor,
            CreamText
        )
        List(28) { idx ->
            SparkParticle(
                angleRad = (idx / 28f) * (2f * PI.toFloat()) + Random.nextFloat() * 0.2f,
                speedNorm = 0.20f + Random.nextFloat() * 0.30f,
                radiusDp = 3.5f + Random.nextFloat() * 4.5f,
                color = palette[idx % palette.size],
                isStar = idx % 2 == 0
            )
        }
    }

    // 1. Trigger capture shockwave & damped micro-shake
    val banner = state.eventBanner
    LaunchedEffect(banner?.id, banner?.isCapture) {
        if (banner != null && banner.isCapture && banner.id != lastCaptureBannerId) {
            lastCaptureBannerId = banner.id
            captureProgress.snapTo(0f)
            // Damped board impact shake
            shakeAnim.snapTo(0f)
            val offsets = listOf(10f, -9f, 7f, -5f, 3f, 0f)
            for (v in offsets) {
                shakeAnim.animateTo(v, tween(38, easing = FastOutLinearInEasing))
            }
        }
    }
    LaunchedEffect(lastCaptureBannerId) {
        if (lastCaptureBannerId > 0L) {
            captureProgress.animateTo(1f, tween(780, easing = FastOutSlowInEasing))
        }
    }

    // 2. Trigger celebratory burst whenever a pawn reaches the center goal
    val currentGoalCount = state.pawns.count { it.isFinished }
    LaunchedEffect(currentGoalCount) {
        if (currentGoalCount > lastGoalCount) {
            lastGoalCount = currentGoalCount
            goalProgress.snapTo(0f)
            goalProgress.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
        } else if (currentGoalCount < lastGoalCount) {
            lastGoalCount = currentGoalCount
        }
    }

    // 3. Trigger golden shimmer pulse on doubles or 6 rolled
    val isHighRoll = state.phase == TurnPhase.SELECTING_PAWN &&
        (state.diceValue == 6 || state.diceValue2 == 6 || state.diceValue == state.diceValue2)
    LaunchedEffect(isHighRoll, state.currentTurnIndex, state.diceValue, state.diceValue2) {
        if (isHighRoll && !wasSelectingWithHighRoll) {
            rollFlashProgress.snapTo(0f)
            rollFlashProgress.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
        wasSelectingWithHighRoll = isHighRoll
    }

    val isTensionActive = state.phase != TurnPhase.GAME_OVER &&
        GameEngine.isFinalStretchTensionActive(state)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                translationX = shakeAnim.value
                translationY = shakeAnim.value * 0.35f
            }
    ) {
        boardContent()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.5f)
            val minDim = min(w, h)

            // Final-stretch pulsing perimeter halo
            if (isTensionActive) {
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        listOf(
                            BrassGold.copy(alpha = ambientPulse * 0.55f),
                            RedLight.copy(alpha = ambientPulse * 0.50f),
                            BrassGold.copy(alpha = ambientPulse * 0.55f)
                        )
                    ),
                    cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                    style = Stroke(width = 4.dp.toPx())
                )
            }

            // High roll / doubles golden shimmer
            val rollP = rollFlashProgress.value
            if (rollP < 0.99f) {
                val alpha = (1f - rollP) * 0.65f
                drawRoundRect(
                    color = BrassGold.copy(alpha = alpha),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = Size(w - 6.dp.toPx(), h - 6.dp.toPx()),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = Stroke(width = (6.dp.toPx() * (1f - rollP * 0.5f)))
                )
            }

            // Capture shockwave & sparks
            val capP = captureProgress.value
            if (capP < 0.99f) {
                val ringAlpha = (1f - capP) * 0.85f
                val accent = banner?.accentColor?.primaryColor ?: RedLight
                drawCircle(
                    color = accent.copy(alpha = ringAlpha),
                    radius = minDim * (0.08f + capP * 0.42f),
                    center = center,
                    style = Stroke(width = (8.dp.toPx() * (1f - capP)).coerceAtLeast(1.5f))
                )
                drawCircle(
                    color = BrassGold.copy(alpha = ringAlpha * 0.7f),
                    radius = minDim * (0.04f + capP * 0.28f),
                    center = center,
                    style = Stroke(width = (4.dp.toPx() * (1f - capP)).coerceAtLeast(1f))
                )
                captureParticles.forEach { p ->
                    val dist = minDim * p.speedNorm * capP
                    val px = center.x + cos(p.angleRad) * dist
                    val py = center.y + sin(p.angleRad) * dist
                    val r = p.radiusDp.dp.toPx() * (1f - capP * 0.45f)
                    if (p.isStar) {
                        drawMiniStar(Offset(px, py), r * 1.4f, p.color.copy(alpha = ringAlpha))
                    } else {
                        drawCircle(color = p.color.copy(alpha = ringAlpha), radius = r, center = Offset(px, py))
                    }
                }
            }

            // Goal confetti & crown sparkles
            val goalP = goalProgress.value
            if (goalP < 0.99f) {
                val alpha = (1f - goalP) * 0.92f
                drawCircle(
                    color = BrassGold.copy(alpha = alpha * 0.45f),
                    radius = minDim * (0.06f + goalP * 0.34f),
                    center = center,
                    style = Stroke(width = 5.dp.toPx() * (1f - goalP * 0.6f))
                )
                goalParticles.forEach { p ->
                    val dist = minDim * p.speedNorm * goalP
                    val px = center.x + cos(p.angleRad) * dist
                    val py = center.y + sin(p.angleRad) * dist
                    val r = p.radiusDp.dp.toPx() * (1f - goalP * 0.35f)
                    if (p.isStar) {
                        drawMiniStar(Offset(px, py), r * 1.5f, p.color.copy(alpha = alpha))
                    } else {
                        drawCircle(color = p.color.copy(alpha = alpha), radius = r, center = Offset(px, py))
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMiniStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    val inner = radius * 0.44f
    for (i in 0 until 8) {
        val angle = -PI / 2.0 + i * PI / 4.0
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}
