// NTE_EFFECTS_153 — local, non-interactive Compose effects. No watermarked assets.
package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.BoardGeometry
import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private data class RunningReaction(val id: Long, val reaction: BoardReaction)
private class ReactionHistory {
    var previous: GameState? = null
    var seq: Long? = null
    var serial = 0L
}

@Composable
fun AutoBoardReactions(
    state: GameState,
    modifier: Modifier = Modifier,
    matchKey: String? = null,
    timeline: ReactionTimeline? = null,
    thinkingEnabled: Boolean = true
) {
    val history = remember(matchKey) { ReactionHistory() }
    var visible by remember(matchKey) { mutableStateOf<List<RunningReaction>>(emptyList()) }
    fun show(reactions: List<BoardReaction>, replace: Boolean = true) {
        reactions.forEach { reaction ->
            if (replace || visible.none { it.reaction.anchor == reaction.anchor }) {
                visible = visible.filterNot { it.reaction.anchor == reaction.anchor } +
                    RunningReaction(++history.serial, reaction)
            }
        }
    }
    LaunchedEffect(state, timeline, history) {
        val old = history.previous
        if (old?.phase == TurnPhase.GAME_OVER && state.phase != TurnPhase.GAME_OVER) visible = emptyList()
        val reactions = if (timeline != null) {
            val seen = history.seq
            history.seq = maxOf(seen ?: 0L, timeline.latestSeq)
            if (seen == null) emptyList() else latestReactions(seen, timeline)
        } else detectClassicReactions(old, state)
        history.previous = state
        show(reactions)
    }
    val decision = state.reactionDecisionKey()
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(history, decision, thinkingEnabled) {
        if (!thinkingEnabled || state.phase !in listOf(TurnPhase.WAITING_FOR_ROLL, TurnPhase.SELECTING_PAWN) ||
            state.activePlayers.isEmpty() || state.currentPlayer.control != PlayerControl.HUMAN) return@LaunchedEffect
        delay(8000)
        if (latestState.reactionDecisionKey() == decision)
            show(listOf(BoardReaction(latestState.currentPlayer.color, ReactionKind.THINK)), replace = false)
    }

    BoxWithConstraints(modifier = modifier) {
        visible.forEach { running ->
            key(running.id) {
                val r = running.reaction
                val yard = BoardGeometry.YARD_SIZE * .5f
                val (cx, cy) = if (r.kind == ReactionKind.GOAL) .5f to .5f else when (r.color) {
                    PlayerColor.RED -> yard to yard
                    PlayerColor.BLUE -> (1f-yard) to yard
                    PlayerColor.GREEN -> (1f-yard) to (1f-yard)
                    PlayerColor.PURPLE -> yard to (1f-yard)
                }
                val tile = (minOf(maxWidth, maxHeight) * .20f).coerceAtMost(112.dp)
                AnimatedReaction(r.kind, r.color.primaryColor, tile,
                    Modifier.offset(x = maxWidth*cx - tile/2f, y = maxHeight*cy - tile/2f)) {
                    visible = visible.filterNot { it.id == running.id }
                }
            }
        }
    }
}

@Composable
private fun AnimatedReaction(
    kind: ReactionKind, accent: Color, tile: Dp, modifier: Modifier = Modifier, onFinished: () -> Unit = {}
) {
    val progress = remember(kind) { Animatable(0f) }
    val currentFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(kind) {
        progress.animateTo(1f, tween(kind.durationMs, easing = LinearEasing))
        currentFinished()
    }
    val t = progress.value
    val alpha = minOf(t / .12f, (1f-t)/.22f, 1f).coerceIn(0f, 1f)
    val bounce = (0.78f + .22f * (t/.15f).coerceIn(0f,1f) +
        .12f * sin((t * 4 * PI).toFloat()) * (1f-t))
    Box(modifier.size(tile).graphicsLayer {
        this.alpha = alpha
        scaleX = bounce; scaleY = bounce
        translationY = -(t * size.height * .06f)
        rotationZ = sin((t * 3 * PI).toFloat()) * 7f * (1f-t)
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(tile*.88f)
            .background(Brush.radialGradient(listOf(Color(0xFFFFEDB5).copy(alpha=.96f),
                accent.copy(alpha=.88f), Color(0xFF18202D).copy(alpha=.90f))), CircleShape)
            .border(2.dp, Color(0xFFFFD786), CircleShape))
        Text(kind.emoji, fontSize = (tile.value*.57f).sp, maxLines=1)
    }
}

@Composable
fun VictoryReactionBadge(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    if (visible) AnimatedReaction(ReactionKind.VICTORY, Color(0xFFE6B64E), 72.dp, modifier) { visible = false }
}
