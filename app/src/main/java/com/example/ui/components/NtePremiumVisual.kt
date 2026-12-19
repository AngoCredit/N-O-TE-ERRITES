package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Night = Color(0xFF101621)
private val DeepTeal = Color(0xFF12352F)
private val Copper = Color(0xFFB36C38)
private val Gold = Color(0xFFF3C465)

fun nteTableGradient(): Brush = Brush.radialGradient(
    colors = listOf(DeepTeal.copy(alpha = 0.90f), Night.copy(alpha = 0.96f))
)

fun nteResultGradient(): Brush = Brush.verticalGradient(
    listOf(Color(0xFF263B38), Color(0xFF18252C), Night)
)

/** Original brass medallion. Finite, decorative animation; does not award prizes. */
@Composable
fun NteVictoryMedallion() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1150, easing = FastOutSlowInEasing))
    }
    Box(modifier = Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val p = progress.value
            drawCircle(
                brush = Brush.radialGradient(listOf(Gold.copy(alpha = 0.26f), Color.Transparent),
                    center = center, radius = r),
                radius = r
            )
            for (i in 0 until 12) {
                val angle = i * (2.0 * PI / 12.0)
                val d = r * (0.62f + p * 0.27f)
                val pos = Offset(center.x + cos(angle).toFloat() * d,
                    center.y + sin(angle).toFloat() * d)
                val s = r * if (i % 3 == 0) 0.075f else 0.04f
                val path = Path().apply {
                    moveTo(pos.x, pos.y - s)
                    lineTo(pos.x + s * 0.40f, pos.y)
                    lineTo(pos.x, pos.y + s)
                    lineTo(pos.x - s * 0.40f, pos.y)
                    close()
                }
                drawPath(path, Gold.copy(alpha = (1f - p) * 0.7f + 0.25f))
            }
            drawCircle(Gold.copy(alpha = 0.65f), radius = r * 0.73f,
                style = Stroke(width = 1.5.dp.toPx()))
        }
        Box(
            modifier = Modifier.size(74.dp)
                .background(Brush.linearGradient(listOf(Color(0xFFFFE6A4), Copper, Gold)), CircleShape)
                .border(2.dp, Color(0xFFFFE6B5), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null,
                tint = Color(0xFF35220F), modifier = Modifier.size(43.dp))
        }
    }
}
