package com.example

import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.TurnPhase
import org.junit.Assert.*
import org.junit.Test

class NteRules158Test {
    private fun red(id: Int, progress: Int = -1) = Pawn(id, PlayerColor.RED, progress)
    private fun purpleAt(id: Int, global: Int) =
        Pawn(id, PlayerColor.PURPLE, (global + 60) % 80)
    private fun board(pawns: List<Pawn>, first: Int, second: Int,
                      remaining: List<Int> = listOf(0, 1),
                      rules: GameRules = GameRules()) = GameState(
        pawns = pawns, rules = rules, phase = TurnPhase.SELECTING_PAWN,
        diceValue = first, diceValue2 = second, remainingDieIndices = remaining,
        selectedDieIndex = remaining.firstOrNull() ?: 0,
        consecutiveSixes = if (first == second) 1 else 0
    )

    @Test fun doublesOpenOwnPairOnOuterTrackAndConsumeOneDie() {
        val pawns = listOf(red(0, 12), red(1, 12), red(2), red(3))
        val s = board(pawns, 3, 3)
        val choice = requireNotNull(GameEngine.automaticMove(s))
        assertTrue(choice.opensBlockade)
        assertEquals(red(0, 12), choice.pawn)
        assertEquals(0, choice.dieIndex)
        val moved = pawns.map { if (it == choice.pawn) it.copy(progress = 15) else it }
        assertEquals(1, moved.count { it.progress == 12 })
        assertNull(GameEngine.automaticMove(s.copy(pawns = moved, remainingDieIndices = listOf(1))))
    }

    @Test fun doublesOpenOwnFichaWithPriorityOverOtherPiecesAndBaseExit() {
        val s = board(listOf(red(0, 15), red(1, 15), red(2, 40), red(3)), 6, 6)
        val move = requireNotNull(GameEngine.automaticMove(s))
        assertTrue(move.opensBlockade)
        assertEquals(15, move.pawn.progress)
        assertEquals(move.dieIndex to move.pawn, GameEngine.chooseBestBotMove(s))
    }

    @Test fun cannotOpenThroughOpposingBarrier() {
        val s = board(listOf(red(0, 12), red(1, 12), red(2), red(3),
            purpleAt(0, 13), purpleAt(1, 13)), 3, 3)
        assertNull(GameEngine.automaticMove(s))
        assertFalse(GameEngine.canPawnMove(red(0, 12), 3, s.rules, s.pawns))
    }

    @Test fun choosesAnotherLegalBarrierIfAdvancedPairIsBlocked() {
        val s = board(listOf(red(0, 12), red(1, 12), red(2, 42), red(3, 42),
            purpleAt(0, 43), purpleAt(1, 43)), 3, 3)
        assertEquals(12, requireNotNull(GameEngine.automaticMove(s)).pawn.progress)
    }

    @Test fun noAutomaticBarrierBreakWithoutDoublesOrWithOneDieAlreadyUsed() {
        val pawns = listOf(red(0, 12), red(1, 12), red(2), red(3))
        assertNull(GameEngine.automaticMove(board(pawns, 3, 4)))
        assertNull(GameEngine.automaticMove(board(pawns, 3, 3, listOf(1))))
    }

    @Test fun onlyPawnUsesBothDiceSeparately() {
        val s = board(listOf(red(0, 21), red(1), red(2), red(3)), 3, 5)
        val a = requireNotNull(GameEngine.automaticMove(s))
        assertFalse(a.opensBlockade)
        assertEquals(0, a.dieIndex)
        val moved = s.pawns.map { if (it == a.pawn) it.copy(progress = 24) else it }
        val b = requireNotNull(GameEngine.automaticMove(s.copy(pawns = moved, remainingDieIndices = listOf(1))))
        assertEquals(1, b.dieIndex)
        assertEquals(24, b.pawn.progress)
        assertEquals(29, GameEngine.computeTargetProgress(b.pawn.progress, 5))
    }

    @Test fun baseExitOnSixPreservesManualChoiceAcrossEitherDie() {
        val pawns = listOf(red(0, 21), red(1), red(2), red(3))
        assertNull(GameEngine.automaticMove(board(pawns, 6, 3)))
        assertNull(GameEngine.automaticMove(board(pawns, 3, 6)))
    }

    @Test fun optionalExitOnOneAlsoPreservesChoice() {
        val pawns = listOf(red(0, 21), red(1), red(2), red(3))
        assertNull(GameEngine.automaticMove(board(pawns, 1, 3, rules = GameRules(exitOnlyOnSix = false))))
        assertNotNull(GameEngine.automaticMove(board(pawns, 1, 3)))
    }

    @Test fun blockedBaseExitDoesNotSuppressAnOtherwiseLegalAutomaticMove() {
        val s = board(listOf(red(0, 21), red(1), red(2), red(3),
            purpleAt(0, 0), purpleAt(1, 0)), 6, 3)
        assertEquals(0, requireNotNull(GameEngine.automaticMove(s)).pawn.id)
    }

    @Test fun onlyPawnRespectsExactGoalAndFindsTheSmallerLegalDie() {
        val s = board(listOf(red(0, 82), red(1, 85), red(2, 85), red(3, 85)), 5, 3)
        assertEquals(1, requireNotNull(GameEngine.automaticMove(s)).dieIndex)
        assertNull(GameEngine.automaticMove(s.copy(diceValue2 = 4)))
    }

    @Test fun noAutomaticMoveWhenMultipleActivePiecesOrNone() {
        assertNull(GameEngine.automaticMove(board(listOf(red(0, 12), red(1, 20), red(2), red(3)), 3, 4)))
        assertNull(GameEngine.automaticMove(board((0..3).map { red(it) }, 6, 6)))
    }

    @Test fun noAutomaticMovementDuringBonusAnimationOrThirdDoublePenalty() {
        val s = board(listOf(red(0, 21), red(1), red(2), red(3)), 3, 3)
        assertNull(GameEngine.automaticMove(s.copy(consecutiveSixes = 3)))
        assertNull(GameEngine.automaticMove(s.copy(pendingBonusSteps = listOf(20))))
        assertNull(GameEngine.automaticMove(s.copy(phase = TurnPhase.ANIMATING_MOVE)))
        assertNull(GameEngine.automaticMove(s.copy(phase = TurnPhase.GAME_OVER)))
        assertNull(GameEngine.automaticMove(s.copy(remainingDieIndices = emptyList())))
    }
}
