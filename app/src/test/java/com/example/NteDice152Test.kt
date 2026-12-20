package com.example

import com.example.game.GameEngine
import com.example.ui.components.DieSelection
import com.example.ui.components.safeAvatarPhoto
import org.junit.Assert.*
import org.junit.Test

class NteDice152Test {
    private val first = GameEngine.MoveChoice(0, 3)
    private val second = GameEngine.MoveChoice(1, 5)
    private val bonus = GameEngine.MoveChoice(null, 20)

    @Test fun twoDiceRequireExplicitSelection() {
        val available = DieSelection.playable(listOf(first, second))
        assertEquals(setOf(0, 1), available)
        assertNull(DieSelection.resolve(null, available))
        assertTrue(DieSelection.resolve(1, available) == 1)
        assertNull(DieSelection.choice(listOf(first, second), null, false))
    }
    @Test fun onlySelectedDieCanMovePawn() {
        assertEquals(second, DieSelection.choice(listOf(first, second), 1, false))
        assertNull(DieSelection.choice(listOf(first), 1, false))
        assertEquals(first, DieSelection.choice(listOf(first), 0, false))
    }
    @Test fun remainingDieAutomaticallySelected() {
        assertTrue(DieSelection.resolve(0, setOf(1)) == 1)
        assertTrue(DieSelection.resolve(null, setOf(1)) == 1)
        assertNull(DieSelection.resolve(0, emptySet()))
    }
    @Test fun equalValuesAreIndependentAndBonusUsesNoDie() {
        val matching = GameEngine.MoveChoice(1, 3)
        assertEquals(setOf(0,1), DieSelection.playable(listOf(first, matching)))
        assertEquals(matching, DieSelection.choice(listOf(first, matching), 1, false))
        assertEquals(bonus, DieSelection.choice(listOf(bonus), null, true))
        assertNull(DieSelection.choice(listOf(first), 0, true))
        assertNull(DieSelection.choice(listOf(bonus), 0, false))
    }
    @Test fun avatarSourcesAreBoundedAndTrusted() {
        assertNotNull(safeAvatarPhoto("https://lh3.googleusercontent.com/a/photo"))
        assertNotNull(safeAvatarPhoto("data:image/jpeg;base64,AAAA"))
        assertNull(safeAvatarPhoto("http://lh3.googleusercontent.com/a/photo"))
        assertNull(safeAvatarPhoto("https://googleusercontent.com.evil.example/a/photo"))
        assertNull(safeAvatarPhoto("https://127.0.0.1/image.png"))
        assertNull(safeAvatarPhoto("data:image/svg+xml;base64,AAAA"))
        assertNull(safeAvatarPhoto("data:image/jpeg;base64," + "A".repeat(65001)))
    }
}
