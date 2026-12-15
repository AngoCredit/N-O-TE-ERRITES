package com.example

import com.example.game.BoardGeometry
import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    @Test
    fun `outer track has 80 cells and each player ends lap on FICHA`() {
        assertEquals(80, BoardGeometry.OUTER_TRACK.size)
        assertEquals(0, BoardGeometry.toGlobalTrackIndex(PlayerColor.RED, 0))
        assertEquals(75, BoardGeometry.toGlobalTrackIndex(PlayerColor.RED, 75))
        assertEquals("FICHA", BoardGeometry.OUTER_TRACK[75].label)
        assertEquals("FICHA", BoardGeometry.OUTER_TRACK[BoardGeometry.toGlobalTrackIndex(PlayerColor.PURPLE, 75)!!].label)
        assertEquals("FICHA", BoardGeometry.OUTER_TRACK[BoardGeometry.toGlobalTrackIndex(PlayerColor.GREEN, 75)!!].label)
        assertEquals("FICHA", BoardGeometry.OUTER_TRACK[BoardGeometry.toGlobalTrackIndex(PlayerColor.BLUE, 75)!!].label)
    }

    @Test
    fun `pawn exits base only on 6 in classic rules or 1 and 6 in fast rules`() {
        val basePawn = Pawn(id = 0, color = PlayerColor.RED, progress = -1)
        val classic = GameRules(exitOnlyOnSix = true)
        val fast = GameRules(exitOnlyOnSix = false)

        assertFalse(GameEngine.canPawnMove(basePawn, 1, classic))
        assertFalse(GameEngine.canPawnMove(basePawn, 5, classic))
        assertTrue(GameEngine.canPawnMove(basePawn, 6, classic))
        assertTrue(GameEngine.canPawnMove(basePawn, 1, fast))
    }

    @Test
    fun `capture sends opponent back to base on unsafe square but protects F and FICHA squares`() {
        val rules = GameRules(safeStarsEnabled = true)
        // Red at progress 2 -> global 2 (unsafe); Purple starts at 20 so progress 62 -> (20+62)%80 = 2
        val redPawn = Pawn(id = 0, color = PlayerColor.RED, progress = 2)
        val purplePawn = Pawn(id = 0, color = PlayerColor.PURPLE, progress = 62)
        val captured = GameEngine.findCapturedPawns(
            moverColor = PlayerColor.RED,
            targetProgress = 2,
            allPawns = listOf(redPawn, purplePawn),
            rules = rules
        )
        assertEquals(1, captured.size)
        assertEquals(PlayerColor.PURPLE, captured.first().color)

        // Safe 'F' square at global 10: Red progress 10, Purple progress 70 -> (20+70)%80 = 10
        val redSafe = Pawn(id = 1, color = PlayerColor.RED, progress = 10)
        val purpleSafe = Pawn(id = 1, color = PlayerColor.PURPLE, progress = 70)
        val safeResult = GameEngine.findCapturedPawns(
            moverColor = PlayerColor.RED,
            targetProgress = 10,
            allPawns = listOf(redSafe, purpleSafe),
            rules = rules
        )
        assertTrue(safeResult.isEmpty())
    }

    @Test
    fun `exact roll required to enter center goal at 85`() {
        val nearGoal = Pawn(id = 0, color = PlayerColor.BLUE, progress = 83)
        val rules = GameRules()
        assertFalse(GameEngine.canPawnMove(nearGoal, 3, rules))
        assertTrue(GameEngine.canPawnMove(nearGoal, 2, rules))
    }

    @Test
    fun `bot prioritizes capturing opponent over normal advance`() {
        val state = GameEngine.createNewMatch(
            GameState.defaultPlayers(),
            GameRules()
        ).copy(
            currentTurnIndex = 1, // PURPLE bot (start 20)
            diceValue = 3,
            pawns = listOf(
                Pawn(id = 0, color = PlayerColor.PURPLE, progress = 2), // target 5 -> global 25
                Pawn(id = 1, color = PlayerColor.PURPLE, progress = 7), // target 10 -> global 30 (safe F)
                Pawn(id = 0, color = PlayerColor.RED, progress = 25) // global 25!
            )
        )

        val chosen = GameEngine.chooseBestBotPawn(state)
        assertNotNull(chosen)
        assertEquals(0, chosen?.id)
    }

    @Test
    fun `final stretch tension activates when 3 pawns are inside and last is at door or inside`() {
        val base = GameEngine.createNewMatch(GameState.defaultPlayers(), GameRules())

        // 3 finished (85), 4th still in base (-1) -> false
        val notAtDoor = base.copy(
            pawns = listOf(
                Pawn(0, PlayerColor.RED, 85),
                Pawn(1, PlayerColor.RED, 85),
                Pawn(2, PlayerColor.RED, 85),
                Pawn(3, PlayerColor.RED, -1)
            )
        )
        assertFalse(GameEngine.isFinalStretchTensionActive(notAtDoor))

        // 3 finished (85), 4th at door (75 = FICHA) -> true
        val atDoor = notAtDoor.copy(
            pawns = listOf(
                Pawn(0, PlayerColor.RED, 85),
                Pawn(1, PlayerColor.RED, 85),
                Pawn(2, PlayerColor.RED, 85),
                Pawn(3, PlayerColor.RED, 75)
            )
        )
        assertTrue(GameEngine.isFinalStretchTensionActive(atDoor))

        // 3 finished (85), 4th inside corridor (80 = V) -> true
        val insideCorridor = notAtDoor.copy(
            pawns = listOf(
                Pawn(0, PlayerColor.RED, 85),
                Pawn(1, PlayerColor.RED, 85),
                Pawn(2, PlayerColor.RED, 85),
                Pawn(3, PlayerColor.RED, 80)
            )
        )
        assertTrue(GameEngine.isFinalStretchTensionActive(insideCorridor))

        // Game over -> false
        val finished = insideCorridor.copy(phase = com.example.game.TurnPhase.GAME_OVER)
        assertFalse(GameEngine.isFinalStretchTensionActive(finished))
    }

    @Test
    fun `ficha squares never allow capture even when safeStarsEnabled is false`() {
        val noStarsRules = GameRules(safeStarsEnabled = false)
        // Global index 15 is FICHA: RED progress 15, PURPLE progress 75 ((20+75)%80 = 15)
        val redOnFicha = Pawn(id = 0, color = PlayerColor.RED, progress = 15)
        val purpleOnFicha = Pawn(id = 0, color = PlayerColor.PURPLE, progress = 75)

        val captured = GameEngine.findCapturedPawns(
            moverColor = PlayerColor.RED,
            targetProgress = 15,
            allPawns = listOf(redOnFicha, purpleOnFicha),
            rules = noStarsRules
        )
        assertTrue(captured.isEmpty())
    }

    @Test
    fun `two pawns on ficha block opponent passage but do not block owner`() {
        val rules = GameRules()
        // Global index 35 is FICHA: PURPLE progress 15 ((20+15)%80 = 35)
        val purpleBlock1 = Pawn(id = 0, color = PlayerColor.PURPLE, progress = 15)
        val purpleBlock2 = Pawn(id = 1, color = PlayerColor.PURPLE, progress = 15)
        // RED pawn at progress 33 wants to move 2 (to 35, landing on FICHA) or 4 (to 37, passing FICHA)
        val redRunner = Pawn(id = 0, color = PlayerColor.RED, progress = 33)
        // PURPLE pawn behind its own blockade at progress 13 wants to move 4 (passing global 35)
        val purpleRunner = Pawn(id = 2, color = PlayerColor.PURPLE, progress = 13)

        val board = listOf(purpleBlock1, purpleBlock2, redRunner, purpleRunner)

        // 1 step to progress 34 (before FICHA 35) is allowed
        assertTrue(GameEngine.canPawnMove(redRunner, 1, rules, board))
        // Landing on blocked FICHA 35 (dice = 2) is blocked
        assertFalse(GameEngine.canPawnMove(redRunner, 2, rules, board))
        // Passing through blocked FICHA 35 (dice = 4 -> 37) is blocked
        assertFalse(GameEngine.canPawnMove(redRunner, 4, rules, board))
        // Owner (PURPLE) is NOT blocked by its own 2 pawns on FICHA
        assertTrue(GameEngine.canPawnMove(purpleRunner, 4, rules, board))
    }

    @Test
    fun `two dice choosePlayableDieIndex picks die with legal move`() {
        val rules = GameRules(exitOnlyOnSix = true)
        val pawns = listOf(
            Pawn(0, PlayerColor.RED, -1),
            Pawn(1, PlayerColor.RED, -1),
            Pawn(2, PlayerColor.RED, -1),
            Pawn(3, PlayerColor.RED, -1)
        )
        // Die 1 = 3 (no move from base), Die 2 = 6 (exits base)
        val chosen = GameEngine.choosePlayableDieIndex(
            pawns = pawns,
            color = PlayerColor.RED,
            dice1 = 3,
            dice2 = 6,
            remainingDieIndices = listOf(0, 1),
            preferredIndex = 0,
            rules = rules
        )
        assertEquals(1, chosen)
    }

    @Test
    fun `two pawns of same player block opponent on normal square while mixed opponents do not`() {
        val rules = GameRules()
        // Global index 6 is a normal square: PURPLE (start 20) at progress 66 -> (20+66)%80 = 6
        val p1 = Pawn(id = 0, color = PlayerColor.PURPLE, progress = 66)
        val p2 = Pawn(id = 1, color = PlayerColor.PURPLE, progress = 66)
        // RED runner at progress 4 wants to land on 6 (dice=2) or pass through 6 to 9 (dice=5)
        val redRunner = Pawn(id = 0, color = PlayerColor.RED, progress = 4)
        // PURPLE runner at progress 64 can pass its own pair (dice=5 -> progress 69)
        val purpleRunner = Pawn(id = 2, color = PlayerColor.PURPLE, progress = 64)

        val sameOwnerBoard = listOf(p1, p2, redRunner, purpleRunner)
        assertTrue(GameEngine.canPawnMove(redRunner, 1, rules, sameOwnerBoard))
        assertFalse(GameEngine.canPawnMove(redRunner, 2, rules, sameOwnerBoard))
        assertFalse(GameEngine.canPawnMove(redRunner, 5, rules, sameOwnerBoard))
        assertTrue(GameEngine.canPawnMove(purpleRunner, 5, rules, sameOwnerBoard))

        // Mixed-color pair on global 10 ('F'): 1 PURPLE (progress 70) + 1 GREEN (start 40 -> progress 50 -> global 10)
        val purpleOnF = Pawn(id = 0, color = PlayerColor.PURPLE, progress = 70)
        val greenOnF = Pawn(id = 0, color = PlayerColor.GREEN, progress = 50)
        val redBeforeF = Pawn(id = 0, color = PlayerColor.RED, progress = 8)
        val mixedBoard = listOf(purpleOnF, greenOnF, redBeforeF)
        assertTrue(GameEngine.canPawnMove(redBeforeF, 4, rules, mixedBoard))
    }

    @Test
    fun `bonus steps 20 and 10 only allow board pawns and respect exact goal and blockades`() {
        val rules = GameRules()
        val inBase = Pawn(id = 0, color = PlayerColor.RED, progress = -1)
        val onTrack = Pawn(id = 1, color = PlayerColor.RED, progress = 20)
        val tooCloseToGoal = Pawn(id = 2, color = PlayerColor.RED, progress = 70) // 70 + 20 = 90 > 85, 70 + 10 = 80 <= 85

        val board = listOf(inBase, onTrack, tooCloseToGoal)
        val movable20 = GameEngine.getMovablePawns(board, PlayerColor.RED, GameEngine.CAPTURE_BONUS_STEPS, rules)
        assertEquals(listOf(1), movable20.map { it.id })

        val movable10 = GameEngine.getMovablePawns(board, PlayerColor.RED, GameEngine.GOAL_BONUS_STEPS, rules)
        assertEquals(listOf(1, 2), movable10.map { it.id })
    }
}
