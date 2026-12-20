// NTE_EFFECTS_153 — visual only; never writes or changes a match.
package com.example.ui.components

import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.TurnPhase

enum class ReactionKind(val emoji: String, val durationMs: Int, val priority: Int) {
    LAUGH("😂", 2100, 5),
    CRY("😭", 2100, 5),
    GOAL("🌹", 2400, 6),
    DOUBLE("😈", 1800, 2),
    ANGRY("😤", 2000, 4),
    THINK("🤔", 1600, 1),
    SHIELD("🛡️", 2200, 4),
    VICTORY("🏆", 2500, 7),
    ENTRY("✨", 1400, 2)
}

data class BoardReaction(val color: PlayerColor, val kind: ReactionKind) {
    val anchor: String get() = if (kind == ReactionKind.GOAL) "CENTER" else color.name
}

data class ReactionBatch(val seq: Long, val reactions: List<BoardReaction>)
data class ReactionTimeline(val latestSeq: Long, val batches: List<ReactionBatch>)

fun latestReactions(previousSeq: Long, timeline: ReactionTimeline): List<BoardReaction> =
    timeline.batches.asSequence().filter { it.seq > previousSeq && it.seq <= timeline.latestSeq }
        .sortedBy { it.seq }.flatMap { it.reactions.asSequence() }.toList()

// Exclude profile updates, timestamps and local die selection from the decision identity.
internal fun GameState.reactionDecisionKey(): List<Any> = listOf(
    pawns.sortedWith(compareBy({ it.color.ordinal }, { it.id })), currentTurnIndex, phase,
    diceValue, diceValue2, remainingDieIndices, pendingBonusSteps, pendingBonusTurn,
    consecutiveSixes, finishedOrder
)

fun detectClassicReactions(old: GameState?, next: GameState): List<BoardReaction> {
    if (old == null || old.phase == TurnPhase.GAME_OVER || old.activePlayers.isEmpty() ||
        next.activePlayers.isEmpty()) return emptyList()
    val before = old.pawns.associateBy { it.color to it.id }
    val after = next.pawns.associateBy { it.color to it.id }
    if (before.keys != after.keys ||
        old.activePlayers.map { it.color to it.uid } != next.activePlayers.map { it.color to it.uid } ||
        (old.pawns.any { !it.isInBase } && next.pawns.all { it.isInBase } && next.phase == TurnPhase.WAITING_FOR_ROLL &&
            next.eventBanner?.message != old.eventBanner?.message &&
            next.eventBanner?.message?.startsWith("Três duplas!") != true)) return emptyList()
    if (old.reactionDecisionKey() == next.reactionDecisionKey()) return emptyList()

    val dropped = next.pawns.filter {
        it.isInBase && before[it.color to it.id]?.let { p -> !p.isInBase && !p.isFinished } == true
    }
    val advanced = next.pawns.filter { it.progress > (before[it.color to it.id]?.progress ?: it.progress) }
    val banner = next.eventBanner
    // A heartbeat may change the id without producing a new event.
    val fresh = banner != null && (banner.message != old.eventBanner?.message ||
        banner.accentColor != old.eventBanner?.accentColor ||
        (old.phase == TurnPhase.ROLLING_DICE && old.eventBanner?.id != banner.id))
    val reactions = mutableListOf<BoardReaction>()
    val actualVictims = dropped.map { it.color }.distinct()
    val explicitActor = banner?.takeIf { it.isCapture &&
        (fresh || advanced.any { p -> p.color == it.accentColor } || old.phase == TurnPhase.ANIMATING_MOVE) }
        ?.accentColor
    // A poll can consolidate a whole move; infer only when exactly one other color advanced.
    val inferredActor = advanced.map { it.color }.distinct().singleOrNull()
    val captureActor = (explicitActor ?: inferredActor)?.takeIf { it !in actualVictims }
    if (dropped.isNotEmpty() && captureActor != null &&
        banner?.message?.startsWith("Três duplas!") != true) {
        reactions += BoardReaction(captureActor, ReactionKind.LAUGH)
        actualVictims.forEach { reactions += BoardReaction(it, ReactionKind.CRY) }
    }
    // Only the actual transition to progress 85 produces the goal animation.
    advanced.filter { it.isFinished }.map { it.color }.distinct().forEach {
        reactions += BoardReaction(it, ReactionKind.GOAL)
    }
    advanced.filter { it.progress == 0 && before[it.color to it.id]?.isInBase == true }
        .map { it.color }.distinct().forEach { reactions += BoardReaction(it, ReactionKind.ENTRY) }
    if (fresh && banner != null) {
        when {
            banner.message.startsWith("Três duplas!") || banner.message.contains("sem jogada possível!") ->
                reactions += BoardReaction(banner.accentColor, ReactionKind.ANGRY)
            banner.message.contains("tirou par de") && next.pendingBonusTurn &&
                next.diceValue == next.diceValue2 && next.remainingDieIndices.size == 2 ->
                reactions += BoardReaction(banner.accentColor, ReactionKind.DOUBLE)
        }
    }
    if (next.phase == TurnPhase.GAME_OVER && next.finishedOrder.isNotEmpty())
        reactions += BoardReaction(next.finishedOrder.first(), ReactionKind.VICTORY)

    return reactions.groupBy { it.anchor }.values.map { group -> group.maxBy { it.kind.priority } }
}
