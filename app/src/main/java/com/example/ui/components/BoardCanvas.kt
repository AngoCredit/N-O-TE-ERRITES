// NTE_VISUAL_131
package com.example.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.CornerRadius
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.game.BoardGeometry
import com.example.game.BoardPoint
import com.example.game.GameState
import com.example.game.NormalizedCell
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.ui.theme.BoardBorder
import com.example.ui.theme.BrassGold
import com.example.ui.theme.IvoryBoard
import com.example.ui.theme.WoodCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun LudoBoardView(
    state: GameState,
    onPawnClick: (Pawn) -> Unit,
    modifier: Modifier = Modifier
) {
    var boardPx by remember { mutableStateOf(IntSize.Zero) }

    val infiniteTransition = rememberInfiniteTransition(label = "pawn_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val groupedOffsets = remember(state.pawns) {
        computeStackOffsets(state.pawns)
    }

    val animatedPositions = state.pawns.associate { pawn ->
        val basePt = BoardGeometry.getPawnBoardPoint(pawn)
        val stackDelta = groupedOffsets[pawn.color to pawn.id] ?: Pair(0f, 0f)
        val targetX = basePt.xF + stackDelta.first
        val targetY = basePt.yF + stackDelta.second

        val animX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "x_${pawn.color}_${pawn.id}"
        )
        val animY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "y_${pawn.color}_${pawn.id}"
        )
        (pawn.color to pawn.id) to Pair(BoardPoint(animX, animY), stackDelta != Pair(0f, 0f))
    }

    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(18.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFFFFD998), Color(0xFF995329),
                    Color(0xFFEAB875), Color(0xFF673A23)))
            )
            .border(1.5.dp, Color(0xFFF6D695), RoundedCornerShape(16.dp))
            .padding(4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(IvoryBoard)
            .testTag("ludo_board")
            .onSizeChanged { boardPx = it }
            .pointerInput(state.pawns, state.movablePawnKeys, boardPx) {
                detectTapGestures { tapOffset ->
                    if (boardPx.width <= 0 || boardPx.height <= 0) return@detectTapGestures
                    val normX = tapOffset.x / boardPx.width
                    val normY = tapOffset.y / boardPx.height

                    val hitPawn = state.pawns
                        .filter { (it.color to it.id) in state.movablePawnKeys }
                        .minByOrNull { pawn ->
                            val pt = animatedPositions[pawn.color to pawn.id]?.first
                                ?: BoardGeometry.getPawnBoardPoint(pawn)
                            hypot((pt.xF - normX).toDouble(), (pt.yF - normY).toDouble())
                        }

                    if (hitPawn != null) {
                        val pt = animatedPositions[hitPawn.color to hitPawn.id]?.first
                            ?: BoardGeometry.getPawnBoardPoint(hitPawn)
                        val dist = hypot((pt.xF - normX).toDouble(), (pt.yF - normY).toDouble())
                        if (dist <= 0.068) {
                            onPawnClick(hitPawn)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Original track geometry, warm enamel finish.
            drawRect(color = Color(0xFFFFF8E9))

            // 2. Draw 4 styled corner yards matching the attachment layout
            drawStyledCornerYard(PlayerColor.RED, 0f, 0f, BoardGeometry.YARD_SIZE, w, h, textPaint)
            drawStyledCornerYard(PlayerColor.BLUE, 1f - BoardGeometry.YARD_SIZE, 0f, BoardGeometry.YARD_SIZE, w, h, textPaint)
            drawStyledCornerYard(PlayerColor.GREEN, 1f - BoardGeometry.YARD_SIZE, 1f - BoardGeometry.YARD_SIZE, BoardGeometry.YARD_SIZE, w, h, textPaint)
            drawStyledCornerYard(PlayerColor.PURPLE, 0f, 1f - BoardGeometry.YARD_SIZE, BoardGeometry.YARD_SIZE, w, h, textPaint)

            // 2b. Animated inner glow on the active player's corner yard
            if (state.phase != com.example.game.TurnPhase.GAME_OVER) {
                val activeColor = state.currentPlayer.color
                val (yxNorm, yyNorm) = when (activeColor) {
                    PlayerColor.RED -> 0f to 0f
                    PlayerColor.BLUE -> (1f - BoardGeometry.YARD_SIZE) to 0f
                    PlayerColor.GREEN -> (1f - BoardGeometry.YARD_SIZE) to (1f - BoardGeometry.YARD_SIZE)
                    PlayerColor.PURPLE -> 0f to (1f - BoardGeometry.YARD_SIZE)
                }
                val yardAlpha = ((pulseScale - 0.90f) / 0.32f).coerceIn(0.25f, 0.95f)
                drawRect(
                    color = BrassGold.copy(alpha = 0.72f * yardAlpha),
                    topLeft = Offset(yxNorm * w + 2.dp.toPx(), yyNorm * h + 2.dp.toPx()),
                    size = Size(BoardGeometry.YARD_SIZE * w - 4.dp.toPx(), BoardGeometry.YARD_SIZE * h - 4.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            // 3. Draw 80 outer track cells (1..19, F, FICHA)
            BoardGeometry.OUTER_TRACK.forEach { cell ->
                drawNormalizedCell(cell, w, h, textPaint)
            }

            // 4. Draw 4x9 Roman numeral home corridors (I..IX)
            BoardGeometry.HOME_CORRIDORS.values.forEach { corridor ->
                corridor.forEach { cell ->
                    drawNormalizedCell(cell, w, h, textPaint)
                }
            }

            // 5. Draw center white goal box
            val centerLeft = BoardGeometry.ARM_END * w
            val centerTop = (BoardGeometry.ARM_END + BoardGeometry.OUTER_THICK) * h
            val centerW = (BoardGeometry.ARM_FAR - BoardGeometry.ARM_END) * w
            val centerH = BoardGeometry.MID_THICK * h
            drawRect(
                color = IvoryBoard,
                topLeft = Offset(centerLeft, centerTop),
                size = Size(centerW, centerH)
            )
            drawRect(
                color = BoardBorder,
                topLeft = Offset(centerLeft, centerTop),
                size = Size(centerW, centerH),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Subtle crown medallion in center
            drawCircle(
                color = BrassGold.copy(alpha = 0.28f),
                radius = min(centerW, centerH) * 0.25f,
                center = Offset(centerLeft + centerW / 2f, centerTop + centerH / 2f)
            )

            // 6. Highlight active player's start 'F' cell subtly so entry point is unmistakable
            val activeStart = BoardGeometry.OUTER_TRACK[state.currentPlayer.color.startIndex]
            drawRect(
                color = state.currentPlayer.color.lightColor.copy(alpha = 0.35f),
                topLeft = Offset(activeStart.left * w, activeStart.top * h),
                size = Size(activeStart.width * w, activeStart.height * h)
            )

            // 6b. Highlight any outer track square where 2+ pawns of the same player form a blockade
            val blockedSquares = BoardGeometry.getBlockedTrackIndices(state.pawns)
            val blockPulseAlpha = ((pulseScale - 0.90f) / 0.32f).coerceIn(0.45f, 1f)
            blockedSquares.forEach { blockIdx ->
                val cell = BoardGeometry.OUTER_TRACK[blockIdx]
                drawRect(
                    color = BrassGold.copy(alpha = 0.28f * blockPulseAlpha),
                    topLeft = Offset(cell.left * w, cell.top * h),
                    size = Size(cell.width * w, cell.height * h)
                )
                drawRect(
                    color = BrassGold.copy(alpha = blockPulseAlpha),
                    topLeft = Offset(cell.left * w, cell.top * h),
                    size = Size(cell.width * w, cell.height * h),
                    style = Stroke(width = (2.2f + 1.2f * blockPulseAlpha).dp.toPx())
                )
            }

            // 7. Draw all pawns (movable pawns last so they stay on top)
            val orderedPawns = state.pawns.sortedBy {
                if ((it.color to it.id) in state.movablePawnKeys) 1 else 0
            }

            orderedPawns.forEach { pawn ->
                val (pos, isStacked) = animatedPositions[pawn.color to pawn.id]
                    ?: Pair(BoardGeometry.getPawnBoardPoint(pawn), false)
                val center = Offset(pos.xF * w, pos.yF * h)
                val isMovable = (pawn.color to pawn.id) in state.movablePawnKeys

                val baseRadius = w * when {
                    pawn.isInBase -> 0.020f
                    pawn.isFinished -> 0.015f
                    isStacked -> 0.016f
                    else -> 0.021f
                }

                if (isMovable) {
                    drawCircle(
                        color = pawn.color.primaryColor.copy(alpha = 0.32f),
                        radius = baseRadius * 1.55f * pulseScale,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = baseRadius * 1.24f * pulseScale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                drawTactilePawn(
                    center = center,
                    radius = if (isMovable) baseRadius * 1.12f else baseRadius,
                    color = pawn.color
                )
            }
        }
    }
}

private fun DrawScope.drawNormalizedCell(
    cell: NormalizedCell,
    w: Float,
    h: Float,
    textPaint: Paint
) {
    val left = cell.left * w
    val top = cell.top * h
    val width = cell.width * w
    val height = cell.height * h

    val fill = cell.fillColor ?: IvoryBoard
    drawRect(
        brush = Brush.verticalGradient(
            listOf(lerp(fill, Color.White, 0.13f), fill, lerp(fill, Color(0xFFB6A37B), 0.12f)),
            startY = top, endY = top + height
        ),
        topLeft = Offset(left, top),
        size = Size(width, height)
    )
    drawRect(
        color = Color(0xFF605444),
        topLeft = Offset(left, top),
        size = Size(width, height),
        style = Stroke(width = 0.85.dp.toPx())
    )

    val minDim = min(width, height)
    val fontSizePx = if (cell.label == "FICHA") {
        minDim * 0.44f
    } else {
        minDim * 0.56f
    }

    textPaint.color = cell.textColor.toArgb()
    textPaint.textSize = fontSizePx.coerceIn(7f, 34f)

    val cx = left + width / 2f
    val cy = top + height / 2f
    val fm = textPaint.fontMetrics
    val baselineOffset = -(fm.ascent + fm.descent) / 2f

    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.translate(cx, cy)
    if (cell.rotationDeg != 0f) {
        canvas.rotate(cell.rotationDeg)
    }
    canvas.drawText(cell.label, 0f, baselineOffset, textPaint)
    canvas.restore()
}

private fun DrawScope.drawStyledCornerYard(
    color: PlayerColor,
    xNorm: Float,
    yNorm: Float,
    sizeNorm: Float,
    w: Float,
    h: Float,
    textPaint: Paint
) {
    val left = xNorm * w
    val top = yNorm * h
    val boxW = sizeNorm * w
    val boxH = sizeNorm * h

    // Base textured gradient matching the attachment corner panels
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(lerp(color.primaryColor, Color.White, 0.14f),
                color.primaryColor, color.darkColor),
            start = Offset(left, top),
            end = Offset(left + boxW, top + boxH)
        ),
        topLeft = Offset(left, top),
        size = Size(boxW, boxH)
    )

    // Inset lacquered panel; leave all 4 original sockets in place.
    val inset = boxW * 0.035f
    drawRoundRect(
        color = color.darkColor.copy(alpha = 0.24f),
        topLeft = Offset(left + inset, top + inset),
        size = Size(boxW - inset * 2f, boxH - inset * 2f),
        cornerRadius = CornerRadius(boxW * 0.075f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.22f),
        topLeft = Offset(left + inset, top + inset),
        size = Size(boxW - inset * 2f, boxH - inset * 2f),
        cornerRadius = CornerRadius(boxW * 0.075f),
        style = Stroke(width = 1.2.dp.toPx())
    )
    // Soft glass sheen
    val sheenPath = Path().apply {
        moveTo(left, top + boxH * 0.35f)
        lineTo(left + boxW * 0.65f, top)
        lineTo(left + boxW, top)
        lineTo(left, top + boxH * 0.72f)
        close()
    }
    drawPath(sheenPath, color = Color.White.copy(alpha = 0.08f))

    drawRect(
        color = BoardBorder,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        style = Stroke(width = 1.5.dp.toPx())
    )

    // Center stylized crest emblem inspired by the 4 team badges in the attachment
    val emblemCenter = Offset(left + boxW * 0.50f, top + boxH * 0.52f)
    val emblemRadius = boxW * 0.25f

    drawCircle(
        brush = Brush.linearGradient(listOf(Color(0xFFFFE7AC), Color(0xFF9B5B2B), BrassGold),
            start = emblemCenter - Offset(emblemRadius, emblemRadius),
            end = emblemCenter + Offset(emblemRadius, emblemRadius)),
        radius = emblemRadius,
        center = emblemCenter
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(color.lightColor, color.primaryColor, color.darkColor),
            center = emblemCenter - Offset(emblemRadius * 0.2f, emblemRadius * 0.25f),
            radius = emblemRadius * 1.15f),
        radius = emblemRadius * 0.84f,
        center = emblemCenter
    )
    drawCircle(
        color = BrassGold,
        radius = emblemRadius * 0.84f,
        center = emblemCenter,
        style = Stroke(width = 2.dp.toPx())
    )

    // Inner heraldic star/crown motif
    drawCrestStar(emblemCenter, emblemRadius * 0.48f, Color.White)

    // Subtle team label underneath emblem
    textPaint.color = Color.White.copy(alpha = 0.88f).toArgb()
    textPaint.textSize = (boxW * 0.085f).coerceIn(10f, 26f)
    drawContext.canvas.nativeCanvas.drawText(
        color.defaultName.uppercase(),
        emblemCenter.x,
        emblemCenter.y + emblemRadius * 1.25f,
        textPaint
    )

    // 4 crisp white pawn sockets
    val slotRadius = w * 0.022f
    BoardGeometry.BASE_SLOTS[color]?.forEach { pt ->
        val c = Offset(pt.xF * w, pt.yF * h)
        drawCircle(color = color.darkColor, radius = slotRadius, center = c)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFF201D20), color.darkColor, color.primaryColor),
                center = c - Offset(slotRadius * 0.15f, slotRadius * 0.3f), radius = slotRadius),
            radius = slotRadius * 0.92f, center = c
        )
        drawCircle(
            color = BoardBorder.copy(alpha = 0.45f),
            radius = slotRadius,
            center = c,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

private fun DrawScope.drawCrestStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    val inner = radius * 0.46f
    for (i in 0 until 10) {
        val angle = -PI / 2.0 + i * PI / 5.0
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

private fun computeStackOffsets(pawns: List<Pawn>): Map<Pair<PlayerColor, Int>, Pair<Float, Float>> {
    val result = mutableMapOf<Pair<PlayerColor, Int>, Pair<Float, Float>>()
    val byCell = pawns.filter { !it.isInBase && !it.isFinished }.groupBy { pawn ->
        val pt = BoardGeometry.getPawnBoardPoint(pawn)
        Pair((pt.xF * 100).toInt(), (pt.yF * 100).toInt())
    }
    val deltas = listOf(
        Pair(-0.008f, -0.008f),
        Pair(0.008f, -0.008f),
        Pair(-0.008f, 0.008f),
        Pair(0.008f, 0.008f)
    )
    byCell.values.forEach { group ->
        if (group.size > 1) {
            group.forEachIndexed { idx, pawn ->
                result[pawn.color to pawn.id] = deltas[idx % deltas.size]
            }
        }
    }
    return result
}

private fun DrawScope.drawTactilePawn(center: Offset, radius: Float, color: PlayerColor) {
    drawCircle(
        color = Color.Black.copy(alpha = 0.36f),
        radius = radius,
        center = Offset(center.x, center.y + radius * 0.22f)
    )
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color(0xFFFFE8B4), Color(0xFF9A5A2F), BrassGold),
            start = center - Offset(radius, radius), end = center + Offset(radius, radius)
        ), radius = radius, center = center
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.lightColor, color.primaryColor, color.darkColor),
            center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
            radius = radius * 1.3f
        ),
        radius = radius * 0.81f,
        center = center
    )
    drawCircle(
        color = Color(0xFFFFE6AB).copy(alpha = 0.92f),
        radius = radius * 0.46f,
        center = center,
        style = Stroke(width = radius * 0.14f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.65f),
        radius = radius * 0.16f,
        center = Offset(center.x - radius * 0.25f, center.y - radius * 0.28f)
    )
}
