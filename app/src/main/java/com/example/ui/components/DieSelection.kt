package com.example.ui.components

import androidx.compose.runtime.*
import com.example.game.GameEngine
import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.TurnPhase

// Pure selection policy; never changes turn state or consumes a die.
internal object DieSelection {
    fun playable(choices: Iterable<GameEngine.MoveChoice>): Set<Int> =
        choices.mapNotNull { it.dieIndex }.filter { it in 0..1 }.toSet()

    fun resolve(requested: Int?, playable: Set<Int>): Int? =
        requested?.takeIf { it in playable } ?: playable.singleOrNull()

    fun choice(choices: List<GameEngine.MoveChoice>, die: Int?, bonus: Boolean): GameEngine.MoveChoice? =
        if (bonus) choices.firstOrNull { it.dieIndex == null }
        else die?.let { index -> choices.firstOrNull { it.dieIndex == index } }
}

internal data class TableDieSelection(
    val selected: Int?, val playable: Set<Int>, val select: (Int) -> Unit
)

@Composable
internal fun rememberTableDieSelection(
    state: GameState,
    myTurn: Boolean,
    serverChoices: Map<Pair<PlayerColor, Int>, List<GameEngine.MoveChoice>>? = null,
    roundKey: Any? = null
): TableDieSelection {
    // Reset for a new roll/move/bonus/turn (including identical-valued dice on successive turns).
    // Online profile/presence updates and polling with the same revision do not reset the choice.
    var requested by remember(roundKey, state.pawns, state.currentTurnIndex, state.phase,
        state.diceValue, state.diceValue2, state.remainingDieIndices, state.pendingBonusSteps,
        myTurn, serverChoices) { mutableStateOf<Int?>(null) }
    val legal = remember(state.pawns, state.currentTurnIndex, state.phase, state.diceValue,
        state.diceValue2, state.remainingDieIndices, state.pendingBonusSteps, state.rules,
        myTurn, serverChoices) {
        if (!myTurn || state.phase != TurnPhase.SELECTING_PAWN || state.activeBonusStep != null) emptySet()
        else DieSelection.playable(
            serverChoices?.values?.flatten()
                ?: state.pawns.flatMap { GameEngine.legalChoicesForPawn(state, it) }
        ).intersect(state.remainingDieIndices.toSet())
    }
    return TableDieSelection(DieSelection.resolve(requested, legal), legal) { die ->
        if (die in legal) requested = die
    }
}
