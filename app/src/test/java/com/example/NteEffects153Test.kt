package com.example

import com.example.game.*
import com.example.ui.components.*
import org.junit.Assert.*
import org.junit.Test

class NteEffects153Test {
    private val red = PlayerColor.RED
    private val blue = PlayerColor.BLUE
    private val base = GameState(
        players = listOf(PlayerConfig(red,"A",PlayerControl.HUMAN), PlayerConfig(blue,"B",PlayerControl.HUMAN)),
        pawns = listOf(Pawn(0,red,2), Pawn(0,blue,23)),
        phase = TurnPhase.SELECTING_PAWN, remainingDieIndices = listOf(0,1)
    )

    @Test fun captureReactsInBothYardsOnce() {
        val next = base.copy(pawns = listOf(Pawn(0,red,3),Pawn(0,blue,-1)),
            eventBanner = EventBanner(1,"Captura",red,true))
        assertEquals(setOf(BoardReaction(red,ReactionKind.LAUGH),BoardReaction(blue,ReactionKind.CRY)),
            detectClassicReactions(base,next).toSet())
        assertTrue(detectClassicReactions(next,next.copy(eventBanner=next.eventBanner!!.copy(id=2))).isEmpty())
        assertTrue(detectClassicReactions(null,next).isEmpty())
    }

    @Test fun goalUsesCenterAndEntryUsesYard() {
        val old=base.copy(pawns=listOf(Pawn(0,red,84),Pawn(0,blue,-1)))
        val next=old.copy(pawns=listOf(Pawn(0,red,85),Pawn(0,blue,-1)))
        assertEquals("CENTER",detectClassicReactions(old,next).single().anchor)
        val entry=next.copy(pawns=listOf(Pawn(0,red,85),Pawn(0,blue,0)))
        assertEquals(BoardReaction(blue,ReactionKind.ENTRY),detectClassicReactions(next,entry).single())
    }

    @Test fun penaltyDoesNotPretendOpponentCaptured() {
        val next=base.copy(pawns=listOf(Pawn(0,red,-1),Pawn(0,blue,23)),
            phase=TurnPhase.WAITING_FOR_ROLL,eventBanner=EventBanner(2,"Três duplas!",red))
        assertEquals(listOf(BoardReaction(red,ReactionKind.ANGRY)),detectClassicReactions(base,next))
    }

    @Test fun acceptedDoubleAndNoLegalMove() {
        val old=base.copy(phase=TurnPhase.ROLLING_DICE,remainingDieIndices=emptyList())
        val pair=old.copy(phase=TurnPhase.SELECTING_PAWN,diceValue=3,diceValue2=3,
            pendingBonusTurn=true,remainingDieIndices=listOf(0,1),eventBanner=EventBanner(3,"A tirou par de 3!",red))
        assertEquals(listOf(BoardReaction(red,ReactionKind.DOUBLE)),detectClassicReactions(old,pair))
        val fail=old.copy(phase=TurnPhase.WAITING_FOR_ROLL,eventBanner=EventBanner(4,"A tirou 3 e 5 — sem jogada possível!",red))
        assertEquals(listOf(BoardReaction(red,ReactionKind.ANGRY)),detectClassicReactions(old,fail))
    }

    @Test fun snapshotTimelineNeverRepeatsSeenBatch() {
        val a=BoardReaction(red,ReactionKind.LAUGH);val b=BoardReaction(blue,ReactionKind.CRY)
        val timeline=ReactionTimeline(4,listOf(ReactionBatch(2,listOf(a)),ReactionBatch(4,listOf(b))))
        assertEquals(listOf(b),latestReactions(2,timeline))
        assertTrue(latestReactions(4,timeline).isEmpty())
    }

    @Test fun newMatchHasNoRetroactiveEffects() {
        val finished=base.copy(phase=TurnPhase.GAME_OVER,finishedOrder=listOf(red))
        assertTrue(detectClassicReactions(finished,base).isEmpty())
    }
}
