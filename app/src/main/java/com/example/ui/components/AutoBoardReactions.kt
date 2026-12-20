// NTE_EMOJIS_154 — original user animations, no input interception.
package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.BoardGeometry
import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import kotlinx.coroutines.delay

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
                val tile = (minOf(maxWidth, maxHeight) * .23f).coerceAtMost(124.dp)
                AnimatedReaction(r.kind, tile,
                    Modifier.offset(x = maxWidth*cx - tile/2f, y = maxHeight*cy - tile/2f)) {
                    visible = visible.filterNot { it.id == running.id }
                }
            }
        }
    }
}

@Composable
private fun AnimatedReaction(
    kind: ReactionKind, tile: Dp, modifier: Modifier = Modifier, onFinished: () -> Unit = {}
) {
    val resources = LocalContext.current.resources
    val clips = remember(kind) { emojiClips(kind) }
    val progress = remember(kind) { Animatable(0f) }
    var sheets by remember(kind, resources) { mutableStateOf<Map<Int, ImageBitmap>?>(null) }
    val currentFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(kind, resources) {
        // Load off the UI thread. Start the clip only after its atlas has been decoded.
        sheets = EmojiAtlasCache.load(resources, clips)
        progress.snapTo(0f)
        progress.animateTo(1f, tween(emojiDuration(clips), easing = LinearEasing))
        currentFinished()
    }
    val ready = sheets
    if (ready == null) return
    val total = emojiDuration(clips)
    Box(modifier.size(tile).graphicsLayer {
        val t = progress.value
        val elapsed = t * total
        alpha = minOf(elapsed / 75f, (total - elapsed) / 120f, 1f).coerceIn(0f, 1f)
    }, contentAlignment = Alignment.Center) {
        if (ready.size == clips.size) {
            Canvas(Modifier.size(tile)) {
                val frame = emojiFrameAt(clips, (progress.value * total).toInt())
                val bitmap = ready[frame.clip.resourceId] ?: return@Canvas
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset((frame.index % EMOJI_COLUMNS) * EMOJI_TILE,
                        (frame.index / EMOJI_COLUMNS) * EMOJI_TILE),
                    srcSize = IntSize(EMOJI_TILE, EMOJI_TILE),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1),
                        size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium
                )
            }
        } else {
            // Fail visibly but harmlessly if a local resource could not be decoded.
            Text(kind.emoji, fontSize = (tile.value * .70f).sp, maxLines = 1)
        }
    }
}

@Composable
fun VictoryReactionBadge(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    if (visible) AnimatedReaction(ReactionKind.VICTORY, 84.dp, modifier) { visible = false }
}
