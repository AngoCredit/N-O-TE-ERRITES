package com.example

import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.TurnPhase
import org.junit.Assert.*
import org.junit.Test

class NteRules150Test {
    @Test fun fAndFichaCapacityIncludesAllColors() {
        val red = Pawn(0, PlayerColor.RED, 7)
        val purple = Pawn(0, PlayerColor.PURPLE, 70)
        val green = Pawn(0, PlayerColor.GREEN, 50)
        assertTrue(GameEngine.canPawnMove(red, 3, GameRules(), listOf(red, purple)))
        assertFalse(GameEngine.canPawnMove(red, 3, GameRules(), listOf(red, purple, green)))
        // Move through a mixed-color pair remains legal.
        assertTrue(GameEngine.canPawnMove(red, 4, GameRules(), listOf(red, purple, green)))
        val beforeFicha = red.copy(progress = 12)
        val one = purple.copy(progress = 75)
        val two = green.copy(progress = 55)
        assertFalse(GameEngine.canPawnMove(beforeFicha, 3, GameRules(), listOf(beforeFicha, one, two)))
    }

    @Test fun baseCannotExitIntoFullF() {
        val base = Pawn(0, PlayerColor.RED)
        val redAtStart = Pawn(1, PlayerColor.RED, 0)
        val purpleAtStart = Pawn(0, PlayerColor.PURPLE, 60)
        assertTrue(GameEngine.canPawnMove(base, 6, GameRules(), listOf(base, redAtStart)))
        assertFalse(GameEngine.canPawnMove(base, 6, GameRules(), listOf(base, redAtStart, purpleAtStart)))
    }

    @Test fun thirdDoubleReturnsAdvancedPawnOnlyWithThreeInBase() {
        val mine = (0..3).map { Pawn(it, PlayerColor.RED, if (it == 0) 42 else -1) }
        val other = Pawn(0, PlayerColor.BLUE, 51)
        val result = GameEngine.applyThirdDoublePenalty(mine + other, PlayerColor.RED)
        assertEquals(-1, result.first().progress)
        assertEquals(42, mine.first().progress)
        assertEquals(other, result.last())
        assertNull(GameEngine.thirdDoublePenaltyPawn(mine.map {
            if (it.id == 1) it.copy(progress = 12) else it
        }, PlayerColor.RED))
        assertNull(GameEngine.thirdDoublePenaltyPawn(mine.map {
            if (it.id == 0) it.copy(progress = 85) else it
        }, PlayerColor.RED))
    }

    @Test fun choiceListsOnlyLegalUnspentDiceAndAllowsSamePawnAgain() {
        val mover = Pawn(0, PlayerColor.RED, 20)
        val nearGoal = Pawn(1, PlayerColor.RED, 81)
        val state = GameState(pawns = listOf(mover, nearGoal), phase = TurnPhase.SELECTING_PAWN,
            diceValue = 3, diceValue2 = 5, remainingDieIndices = listOf(0, 1))
        assertEquals(listOf(3,5), GameEngine.legalChoicesForPawn(state, mover).map { it.steps })
        assertEquals(listOf(3), GameEngine.legalChoicesForPawn(state, nearGoal).map { it.steps })
        val moved = mover.copy(progress = 23)
        val updated = state.copy(pawns = listOf(moved, nearGoal), remainingDieIndices = listOf(1))
        assertEquals(listOf(5), GameEngine.legalChoicesForPawn(updated,moved).map { it.steps })
        assertTrue(GameEngine.legalChoicesForPawn(updated,mover).isEmpty())
    }
}
