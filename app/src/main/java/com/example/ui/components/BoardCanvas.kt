// NTE_VISUAL_131
// NTE_MESA_141 — acabamento original Bytekwanza; geometria intacta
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import com.example.game.GameEngine
import com.example.game.TurnPhase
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
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun LudoBoardView(
    state: GameState,
    onPawnClick: (Pawn, Int?) -> Unit,
    canSelectPawn: Boolean,
    modifier: Modifier = Modifier,
    serverChoices: Map<Pair<PlayerColor, Int>, List<GameEngine.MoveChoice>>? = null,
    activeShields: Map<Pair<PlayerColor, Int>, Int> = emptyMap()
) {
    var boardPx by remember { mutableStateOf(IntSize.Zero) }
    fun choicesFor(pawn: Pawn): List<GameEngine.MoveChoice> =
        serverChoices?.get(pawn.color to pawn.id) ?: if (serverChoices == null) GameEngine.legalChoicesForPawn(state, pawn) else emptyList()
    val selectableKeys = remember(state, canSelectPawn, serverChoices) {
        if (canSelectPawn && state.phase == TurnPhase.SELECTING_PAWN)
            state.pawns.filter { choicesFor(it).isNotEmpty() }
                .map { it.color to it.id }.toSet()
        else emptySet()
    }
    val visibleMovableKeys = if (canSelectPawn) selectableKeys else state.movablePawnKeys
    var pickedPawn by remember(state.pawns, state.currentTurnIndex, state.phase,
        state.remainingDieIndices, state.diceValue, state.diceValue2, state.pendingBonusSteps,
        canSelectPawn, serverChoices) { mutableStateOf<Pawn?>(null) }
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

    val latestPositions by rememberUpdatedState(animatedPositions)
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
            .shadow(14.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(
                Color(0xFF4B2A24), Color(0xFFB87942), Color(0xFF6E3F2C),
                Color(0xFFD4A76B), Color(0xFF3D221D)
            )))
            .border(1.5.dp, Color(0xFFE1B979), RoundedCornerShape(16.dp))
            .padding(3.dp)
            .border(1.dp, Color(0xFF412822), RoundedCornerShape(13.dp))
            .padding(2.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(IvoryBoard)
            .testTag("ludo_board")
            .onSizeChanged { boardPx = it }
            .pointerInput(state.pawns, selectableKeys, boardPx, state.currentTurnIndex, state.phase,
                state.remainingDieIndices, state.diceValue, state.diceValue2, state.pendingBonusSteps, canSelectPawn, serverChoices) {
                detectTapGestures { tapOffset ->
                    if (boardPx.width <= 0 || boardPx.height <= 0) return@detectTapGestures
                    val normX = tapOffset.x / boardPx.width
                    val normY = tapOffset.y / boardPx.height

                    val hitPawn = state.pawns
                        .filter { (it.color to it.id) in selectableKeys }
                        .minByOrNull { pawn ->
                            val pt = latestPositions[pawn.color to pawn.id]?.first
                                ?: BoardGeometry.getPawnBoardPoint(pawn)
                            hypot((pt.xF - normX).toDouble(), (pt.yF - normY).toDouble())
                        }

                    if (hitPawn != null) {
                        val pt = latestPositions[hitPawn.color to hitPawn.id]?.first
                            ?: BoardGeometry.getPawnBoardPoint(hitPawn)
                        val dist = hypot((pt.xF - normX).toDouble(), (pt.yF - normY).toDouble())
                        if (dist <= 0.068) {
                            pickedPawn = hitPawn
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // A warm ivory playing surface; every track coordinate is unchanged.
            drawRect(color = Color(0xFFE5D6BD))

            // Four original corner yards with carved wooden insets.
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
                val edge = w * 0.006f
                drawRoundRect(
                    color = Color(0xFFFFD489).copy(alpha = 0.55f + 0.4f * yardAlpha),
                    topLeft = Offset(yxNorm * w + edge, yyNorm * h + edge),
                    size = Size(BoardGeometry.YARD_SIZE * w - edge * 2f, BoardGeometry.YARD_SIZE * h - edge * 2f),
                    cornerRadius = CornerRadius(w * 0.018f),
                    style = Stroke(width = w * 0.006f)
                )
            }

            // 3. Draw 80 outer track cells (1..19, F, FICHA)
            BoardGeometry.OUTER_TRACK.forEach { cell ->
                drawNormalizedCell(cell, w, h, textPaint)
            }

            // 4. Draw 4x9 Roman numeral home corridors (I..IX)
            BoardGeometry.HOME_CORRIDORS.forEach { (color, corridor) ->
                corridor.forEach { cell ->
                    drawNormalizedCell(cell, w, h, textPaint, corridorTint = color.primaryColor)
                }
            }

            // 5. Original rectangular goal, with a restrained engraved medallion.
            val centerLeft = BoardGeometry.ARM_END * w
            val centerTop = (BoardGeometry.ARM_END + BoardGeometry.OUTER_THICK) * h
            val centerW = (BoardGeometry.ARM_FAR - BoardGeometry.ARM_END) * w
            val centerH = BoardGeometry.MID_THICK * h
            val goalCenter = Offset(centerLeft + centerW / 2f, centerTop + centerH / 2f)
            drawRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFFFF8E8), Color(0xFFE9D2A6)),
                    startY = centerTop, endY = centerTop + centerH),
                topLeft = Offset(centerLeft, centerTop),
                size = Size(centerW, centerH)
            )
            drawRect(
                color = Color(0xFF6D513A),
                topLeft = Offset(centerLeft, centerTop),
                size = Size(centerW, centerH),
                style = Stroke(width = w * 0.0018f)
            )
            val goalRadius = min(centerW, centerH) * 0.24f
            drawCircle(color = Color(0xFFB98B4E).copy(alpha = 0.45f),
                radius = goalRadius, center = goalCenter, style = Stroke(width = w * 0.002f))
            drawLozenge(goalCenter, goalRadius * 0.57f, Color(0xFFD0A35D).copy(alpha = 0.7f))

            // 6. Highlight active player's start 'F' cell subtly so entry point is unmistakable
            val activeStart = BoardGeometry.OUTER_TRACK[state.currentPlayer.color.startIndex]
            drawRect(
                color = Color(0xFFFFD489).copy(alpha = 0.80f),
                topLeft = Offset(activeStart.left * w, activeStart.top * h),
                size = Size(activeStart.width * w, activeStart.height * h),
                style = Stroke(width = w * 0.003f)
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
                if ((it.color to it.id) in visibleMovableKeys) 1 else 0
            }

            orderedPawns.forEach { pawn ->
                val (pos, isStacked) = animatedPositions[pawn.color to pawn.id]
                    ?: Pair(BoardGeometry.getPawnBoardPoint(pawn), false)
                val center = Offset(pos.xF * w, pos.yF * h)
                val isMovable = (pawn.color to pawn.id) in visibleMovableKeys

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

                if ((activeShields[pawn.color to pawn.id] ?: 0) > 0) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF9AFD8F).copy(alpha = 0.65f),
                                Color(0xFF46D66D).copy(alpha = 0.35f), Color.Transparent),
                            center = center, radius = baseRadius * 2.3f * pulseScale
                        ), radius = baseRadius * 2.3f * pulseScale, center = center
                    )
                    drawCircle(color = Color(0xFF9FFFD1), radius = baseRadius * 1.42f,
                        center = center, style = Stroke(width = 2.dp.toPx()))
                    for (n in 0..2) {
                        val smokeCenter = Offset(center.x + (n - 1) * baseRadius * 0.48f,
                            center.y - baseRadius * (1.36f + n * 0.30f) * pulseScale)
                        drawCircle(color = Color(0xFF46D66D).copy(alpha = 0.25f - n * 0.05f),
                            radius = baseRadius * (0.56f - n * 0.09f), center = smokeCenter)
                    }
                }
                drawTactilePawn(
                    center = center,
                    radius = if (isMovable) baseRadius * 1.12f else baseRadius,
                    color = pawn.color
                )
            }
        }
    }

    // Select a concrete die for the chosen pawn in one action. No separate async
    // die-selection write is needed before movement.
    val selection = pickedPawn
    if (canSelectPawn && selection != null) {
        val choices = choicesFor(selection)
        if (choices.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { pickedPawn = null },
                title = { Text("Peão ${selection.id + 1} · ${selection.color.defaultName}") },
                text = {
                    Column {
                        Text("Escolhe quantas casas queres avançar.")
                        choices.forEach { choice ->
                            Button(
                                onClick = {
                                    pickedPawn = null
                                    onPawnClick(selection, choice.dieIndex)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(when {
                                    selection.isInBase -> "Sair da base (dado ${choice.steps})"
                                    choice.dieIndex == null -> "Bónus: +${choice.steps} casas"
                                    else -> "Dado ${choice.dieIndex + 1} · ${choice.steps} casas"
                                })
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickedPawn = null }) { Text("Cancelar") } }
            )
        }
    }
}

private fun DrawScope.drawNormalizedCell(
    cell: NormalizedCell,
    w: Float,
    h: Float,
    textPaint: Paint,
    corridorTint: Color? = null
) {
    val left = cell.left * w
    val top = cell.top * h
    val width = cell.width * w
    val height = cell.height * h
    val extent = Size(width, height)
    // Preserve F/FICHA colors and every original label; only Roman lanes gain a
    // pale team tint, never an alternative numbering or movement rule.
    val tile = cell.fillColor ?: corridorTint?.let { lerp(Color(0xFFFFF8EA), it, 0.21f) }
        ?: Color(0xFFFFFAF1)
    val upper = lerp(tile, Color.White, if (cell.fillColor != null) 0.09f else 0.20f)
    val lower = lerp(tile, Color(0xFF846343), if (cell.fillColor != null) 0.20f else 0.07f)
    drawRect(
        brush = Brush.verticalGradient(listOf(upper, tile, lower),
            startY = top, endY = top + height),
        topLeft = Offset(left, top), size = extent
    )
    val grout = (w * 0.00165f).coerceAtLeast(0.65f)
    drawRect(color = Color(0xFF765C48), topLeft = Offset(left, top),
        size = extent, style = Stroke(width = grout))
    // Scale text against the real, rotated tile bounds (including FICHA).
    val minDim = min(width, height)
    textPaint.color = cell.textColor.toArgb()
    textPaint.textSize = minDim * if (cell.label == "FICHA") 0.49f else 0.60f
    val horizontalTextSpace = if (cell.rotationDeg == 90f || cell.rotationDeg == -90f) height else width
    val measured = textPaint.measureText(cell.label)
    if (measured > horizontalTextSpace * 0.88f && measured > 0f) {
        textPaint.textSize *= horizontalTextSpace * 0.88f / measured
    }
    val cx = left + width / 2f
    val cy = top + height / 2f
    val fm = textPaint.fontMetrics
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.translate(cx, cy)
    if (cell.rotationDeg != 0f) canvas.rotate(cell.rotationDeg)
    canvas.drawText(cell.label, 0f, -(fm.ascent + fm.descent) / 2f, textPaint)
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
    val origin = Offset(left, top)
    val extent = Size(boxW, boxH)
    // Original design: dark walnut edge, satin enamel and geometric inlay.
    drawRect(color = Color(0xFF5A382A), topLeft = origin, size = extent)
    val inset = boxW * 0.014f
    val panelOrigin = origin + Offset(inset, inset)
    val panelExtent = Size(boxW - inset * 2f, boxH - inset * 2f)
    val radius = CornerRadius(boxW * 0.058f)
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(lerp(color.primaryColor, Color.White, 0.17f),
                color.primaryColor, lerp(color.darkColor, Color(0xFF211E23), 0.12f)),
            start = origin, end = origin + Offset(boxW, boxH)
        ),
        topLeft = panelOrigin, size = panelExtent, cornerRadius = radius
    )
    drawRoundRect(color = Color(0xFF251F1C).copy(alpha = 0.62f),
        topLeft = panelOrigin, size = panelExtent, cornerRadius = radius,
        style = Stroke(width = boxW * 0.011f))
    // Thin inset line, rather than a large glossy emblem competing with pieces.
    val seam = boxW * 0.052f
    drawRoundRect(color = Color(0xFFFFE5BB).copy(alpha = 0.43f),
        topLeft = origin + Offset(seam, seam),
        size = Size(boxW - seam * 2f, boxH - seam * 2f),
        cornerRadius = CornerRadius(boxW * 0.046f),
        style = Stroke(width = boxW * 0.0035f))
    val crest = origin + Offset(boxW * 0.50f, boxH * 0.49f)
    val crestRadius = boxW * 0.135f
    drawCircle(color = color.darkColor.copy(alpha = 0.42f),
        radius = crestRadius, center = crest)
    drawCircle(color = Color(0xFFFFD28D).copy(alpha = 0.72f),
        radius = crestRadius, center = crest, style = Stroke(width = boxW * 0.008f))
    drawLozenge(crest, crestRadius * 0.68f, Color(0xFFF6D8A2))
    drawLozenge(crest, crestRadius * 0.39f, color.darkColor)
    textPaint.color = Color.White.toArgb()
    textPaint.textSize = boxW * 0.076f
    drawContext.canvas.nativeCanvas.drawText(
        color.defaultName.uppercase(), crest.x, crest.y + boxH * 0.23f, textPaint
    )
    // Recesses stay exactly at the existing geometry's slots.
    val slotRadius = w * 0.022f
    BoardGeometry.BASE_SLOTS[color]?.forEach { pt ->
        val c = Offset(pt.xF * w, pt.yF * h)
        drawCircle(color = Color(0xFFFFD5A0).copy(alpha = 0.66f),
            radius = slotRadius, center = c)
        drawCircle(brush = Brush.radialGradient(
            listOf(color.darkColor, lerp(color.darkColor, Color.Black, 0.45f)),
            center = c + Offset(0f, slotRadius * 0.24f), radius = slotRadius * 1.2f),
            radius = slotRadius * 0.88f, center = c)
        drawCircle(color = Color.Black.copy(alpha = 0.24f), radius = slotRadius * 0.88f,
            center = c, style = Stroke(width = slotRadius * 0.10f))
    }
}

private fun DrawScope.drawLozenge(center: Offset, radius: Float, color: Color) {
    val outline = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius, center.y)
        close()
    }
    drawPath(outline, color = color)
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
    // Original sculpted circular tokens; all centres, radii and hit targets
    // continue to come from the existing board and animation logic.
    drawCircle(color = Color.Black.copy(alpha = 0.38f), radius = radius,
        center = center + Offset(0f, radius * 0.19f))
    drawCircle(brush = Brush.linearGradient(
        listOf(Color(0xFFFFE2A7), Color(0xFF8F502B), Color(0xFFF1C47B), Color(0xFF714225)),
        start = center - Offset(radius, radius), end = center + Offset(radius, radius)),
        radius = radius, center = center)
    drawCircle(color = Color(0xFF2B201B), radius = radius * 0.85f, center = center)
    drawCircle(brush = Brush.radialGradient(
        listOf(lerp(color.lightColor, Color.White, 0.25f), color.primaryColor, color.darkColor),
        center = center - Offset(radius * 0.27f, radius * 0.32f), radius = radius * 1.25f),
        radius = radius * 0.78f, center = center)
    drawCircle(color = Color(0xFFF5DEAB).copy(alpha = 0.82f), radius = radius * 0.56f,
        center = center, style = Stroke(width = radius * 0.07f))
    drawLozenge(center, radius * 0.34f, Color(0xFFFFE2AA))
    drawLozenge(center, radius * 0.19f, color.darkColor)
    drawCircle(color = Color.White.copy(alpha = 0.73f), radius = radius * 0.11f,
        center = center - Offset(radius * 0.30f, radius * 0.37f))
}
