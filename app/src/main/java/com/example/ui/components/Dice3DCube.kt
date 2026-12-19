// NTE_VISUAL_131
package com.example.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BrassGold
import com.example.ui.theme.IvoryBoard
import com.example.ui.theme.IvoryCell
import com.example.ui.theme.WoodDark
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
}

private data class CubeFaceSpec(
    val value: Int,
    val normal: Vec3,
    val uAxis: Vec3,
    val vAxis: Vec3
)

private val CUBE_FACES = listOf(
    CubeFaceSpec(1, Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f)),
    CubeFaceSpec(6, Vec3(0f, 0f, -1f), Vec3(-1f, 0f, 0f), Vec3(0f, 1f, 0f)),
    CubeFaceSpec(2, Vec3(0f, -1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f)),
    CubeFaceSpec(5, Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f)),
    CubeFaceSpec(3, Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), Vec3(0f, 1f, 0f)),
    CubeFaceSpec(4, Vec3(-1f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 1f, 0f))
)

private val LIGHT_DIR = Vec3(-0.42f, -0.58f, 0.70f)

private fun facePipCoords(value: Int): List<Pair<Float, Float>> {
    val q = 0.50f
    return when (value) {
        1 -> listOf(0f to 0f)
        2 -> listOf(-q to -q, q to q)
        3 -> listOf(-q to -q, 0f to 0f, q to q)
        4 -> listOf(-q to -q, q to -q, -q to q, q to q)
        5 -> listOf(-q to -q, q to -q, 0f to 0f, -q to q, q to q)
        else -> listOf(-q to -q, q to -q, -q to 0f, q to 0f, -q to q, q to q)
    }
}

private fun faceTargetAngles(value: Int): Pair<Float, Float> = when (value) {
    1 -> 0f to 0f
    2 -> -90f to 0f
    3 -> 0f to -90f
    4 -> 0f to 90f
    5 -> 90f to 0f
    else -> 0f to 180f
}

private fun rotateVec3(v: Vec3, rxDeg: Float, ryDeg: Float, rzDeg: Float): Vec3 {
    val rx = (rxDeg * PI / 180.0).toFloat()
    val ry = (ryDeg * PI / 180.0).toFloat()
    val rz = (rzDeg * PI / 180.0).toFloat()

    // Rotate around X
    val cx = cos(rx)
    val sx = sin(rx)
    val y1 = v.y * cx - v.z * sx
    val z1 = v.y * sx + v.z * cx
    val x1 = v.x

    // Rotate around Y
    val cy = cos(ry)
    val sy = sin(ry)
    val x2 = x1 * cy + z1 * sy
    val z2 = -x1 * sy + z1 * cy
    val y2 = y1

    // Rotate around Z
    val cz = cos(rz)
    val sz = sin(rz)
    val x3 = x2 * cz - y2 * sz
    val y3 = x2 * sz + y2 * cz
    return Vec3(x3, y3, z2)
}

@Composable
fun Dice3DCube(
    value: Int,
    accentColor: Color,
    isRolling: Boolean,
    isSelected: Boolean,
    dimmed: Boolean,
    spinSeed: Int = 0,
    modifier: Modifier = Modifier
) {
    val (baseRx, baseRy) = faceTargetAngles(value)
    val settleRx by animateFloatAsState(
        targetValue = baseRx,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "die_rx_$spinSeed"
    )
    val settleRy by animateFloatAsState(
        targetValue = baseRy,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "die_ry_$spinSeed"
    )

    val tumbleX = remember { Animatable(0f) }
    val tumbleY = remember { Animatable(0f) }
    val tumbleZ = remember { Animatable(0f) }

    LaunchedEffect(isRolling) {
        if (isRolling) {
            coroutineScope {
                val xStep = if (spinSeed % 2 == 0) 360f else -360f
                val yStep = if (spinSeed % 2 == 0) 360f else 360f
                val zStep = if (spinSeed % 2 == 0) 180f else -180f
                launch {
                    while (isActive) {
                        tumbleX.animateTo(
                            tumbleX.value + xStep,
                            animationSpec = tween(320, easing = LinearEasing)
                        )
                    }
                }
                launch {
                    while (isActive) {
                        tumbleY.animateTo(
                            tumbleY.value + yStep,
                            animationSpec = tween(260, easing = LinearEasing)
                        )
                    }
                }
                launch {
                    while (isActive) {
                        tumbleZ.animateTo(
                            tumbleZ.value + zStep,
                            animationSpec = tween(360, easing = LinearEasing)
                        )
                    }
                }
            }
        } else {
            val normX = ((tumbleX.value % 360f) + 360f) % 360f
            val normY = ((tumbleY.value % 360f) + 360f) % 360f
            val normZ = ((tumbleZ.value % 360f) + 360f) % 360f
            tumbleX.snapTo(normX)
            tumbleY.snapTo(normY)
            tumbleZ.snapTo(normZ)
            coroutineScope {
                launch {
                    tumbleX.animateTo(
                        if (normX > 180f) 360f else 0f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f)
                    )
                }
                launch {
                    tumbleY.animateTo(
                        if (normY > 180f) 360f else 0f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f)
                    )
                }
                launch {
                    tumbleZ.animateTo(
                        if (normZ > 180f) 360f else 0f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f)
                    )
                }
            }
        }
    }

    // Subtle 3/4 isometric tilt so adjacent 3D cube faces remain visible at rest
    val tiltX = if (spinSeed % 2 == 0) -15f else -15f
    val tiltY = if (spinSeed % 2 == 0) 19f else -19f

    Canvas(modifier = modifier) {
        val contentAlpha = if (dimmed) 0.36f else 1f
        val half = size.minDimension * 0.31f
        val camDist = 4.4f
        val cx = size.width / 2f
        val cy = size.height / 2f

        fun transformPoint(p: Vec3): Vec3 {
            val f1 = rotateVec3(p, settleRx, settleRy, 0f)
            val f2 = rotateVec3(f1, tumbleX.value, tumbleY.value, tumbleZ.value)
            return rotateVec3(f2, tiltX, tiltY, 0f)
        }

        fun transformNormal(n: Vec3): Vec3 = transformPoint(n)

        fun project(p: Vec3): Offset {
            val scale = camDist / (camDist - p.z)
            return Offset(cx + p.x * half * scale, cy + p.y * half * scale)
        }

        // Soft 3D cast drop-shadow on table felt
        drawOval(
            color = Color.Black.copy(alpha = if (dimmed) 0.14f else 0.38f),
            topLeft = Offset(cx - half * 1.10f, cy + half * 0.72f),
            size = androidx.compose.ui.geometry.Size(half * 2.20f, half * 0.65f)
        )

        data class VisibleFace(
            val spec: CubeFaceSpec,
            val depth: Float,
            val lightFactor: Float,
            val corners: List<Offset>
        )

        val visibleFaces = CUBE_FACES.mapNotNull { spec ->
            val rotN = transformNormal(spec.normal)
            if (rotN.z <= 0.01f) return@mapNotNull null

            val center3D = transformPoint(spec.normal)
            val cornerOffsets = listOf(
                -1f to -1f,
                1f to -1f,
                1f to 1f,
                -1f to 1f
            ).map { (u, v) ->
                val p3d = spec.normal + (spec.uAxis * u) + (spec.vAxis * v)
                project(transformPoint(p3d))
            }
            val light = ((rotN.dot(LIGHT_DIR) + 1f) * 0.5f).coerceIn(0f, 1f)
            VisibleFace(spec, center3D.z, light, cornerOffsets)
        }.sortedBy { it.depth }

        val edgeStrokeColor = when {
            isSelected -> BrassGold
            else -> accentColor.copy(alpha = if (dimmed) 0.30f else 0.75f)
        }
        val edgeWidth = if (isSelected) 2.2.dp.toPx() else 1.25.dp.toPx()

        visibleFaces.forEach { face ->
            val facePath = Path().apply {
                moveTo(face.corners[0].x, face.corners[0].y)
                lineTo(face.corners[1].x, face.corners[1].y)
                lineTo(face.corners[2].x, face.corners[2].y)
                lineTo(face.corners[3].x, face.corners[3].y)
                close()
            }

            // 3D directional ivory shading across cube faces
            val shadeColor = lerp(
                Color(0xFFCBB894),
                IvoryBoard,
                0.28f + face.lightFactor * 0.72f
            ).let { base ->
                lerp(base, IvoryCell, 0.15f)
            }.copy(alpha = contentAlpha)

            drawPath(
                path = facePath,
                brush = Brush.linearGradient(
                    listOf(lerp(shadeColor, Color.White.copy(alpha = contentAlpha), 0.32f),
                        shadeColor, lerp(shadeColor, Color(0xFFBA9565).copy(alpha = contentAlpha), 0.21f)),
                    start = face.corners[0], end = face.corners[2]
                )
            )
            drawPath(
                path = facePath,
                color = edgeStrokeColor,
                style = Stroke(
                    width = edgeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Draw true 3D perspective-projected pips on each visible face
            val pipColor = (if (face.spec.value == 6) accentColor else WoodDark)
                .copy(alpha = contentAlpha)
            drawProjectedPips(
                spec = face.spec,
                pipColor = pipColor,
                transformPoint = ::transformPoint,
                project = ::project
            )
        }
    }
}

private fun DrawScope.drawProjectedPips(
    spec: CubeFaceSpec,
    pipColor: Color,
    transformPoint: (Vec3) -> Vec3,
    project: (Vec3) -> Offset
) {
    val pipRadius = 0.165f
    val segments = 12
    facePipCoords(spec.value).forEach { (pu, pv) ->
        val path = Path()
        for (i in 0 until segments) {
            val angle = (2.0 * PI * i / segments).toFloat()
            val u = pu + cos(angle) * pipRadius
            val v = pv + sin(angle) * pipRadius
            val p3d = spec.normal + (spec.uAxis * u) + (spec.vAxis * v)
            val pt = project(transformPoint(p3d))
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
        drawPath(path = path, color = pipColor)
    }
}
