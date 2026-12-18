package com.example.data

import com.example.game.PlayerColor
import com.example.game.PlayerControl
import org.junit.Assert.*
import org.junit.Test

class NteDuelRulesTest {
    private fun finished(id: String, winner: String?, opponent: String = "bruno") = OnlineMatch(
        id = id, hostUid = "alice", memberUids = listOf("alice", opponent),
        status = "FINISHED", winnerUid = winner,
        slots = PlayerColor.entries.map { color ->
            when (color) {
                PlayerColor.RED -> OnlineSlot(color.name,"alice","Alice",PlayerControl.HUMAN.name)
                PlayerColor.BLUE -> OnlineSlot(color.name,opponent,"Outro",PlayerControl.HUMAN.name)
                else -> OnlineSlot(color.name,"","Vago",PlayerControl.OFF.name)
            }.toMap()
        }
    )
    @Test fun hostKeepsChosenColor() {
        for (c in PlayerColor.entries) {
            val slots = newDuelSlots("alice","Alice",c)
            assertEquals(4,slots.size)
            assertEquals(1,slots.count { it["control"] == "HUMAN" })
            assertEquals(c.name,slots.single { it["uid"] == "alice" }["color"])
            assertNotEquals(c,oppositeColor(c))
        }
    }
    @Test fun historyCountsOnlyCompletedHumanPairOnce() {
        val win = finished("win","alice")
        val loss = finished("loss","bruno")
        val cancelled = finished("cancelled",null)
        val stranger = finished("other","alice","charlie")
        val active = finished("active","alice").copy(status="PLAYING")
        assertEquals(DuelHistory(2,1,1),duelHistory(listOf(win,win,loss,cancelled,stranger,active),"alice","bruno"))
    }
}
