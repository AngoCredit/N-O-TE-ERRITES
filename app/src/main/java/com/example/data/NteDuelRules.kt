package com.example.data

import com.example.game.PlayerColor
import com.example.game.PlayerControl

/** Stored in the immutable rules map so old match documents keep their original interpretation. */
val OnlineMatch.isDuel: Boolean get() = rules["mode"] == "DUEL"
val OnlineMatch.duelHostColor: PlayerColor?
    get() = PlayerColor.entries.firstOrNull { it.name == rules["duelHostColor"] }

fun oppositeColor(color: PlayerColor): PlayerColor = when (color) {
    PlayerColor.RED -> PlayerColor.GREEN
    PlayerColor.GREEN -> PlayerColor.RED
    PlayerColor.BLUE -> PlayerColor.PURPLE
    PlayerColor.PURPLE -> PlayerColor.BLUE
}

fun newDuelSlots(host: String, name: String, color: PlayerColor): List<Map<String, Any>> =
    PlayerColor.entries.map { seat ->
        if (seat == color) OnlineSlot(seat.name, host, name, PlayerControl.HUMAN.name).toMap()
        else OnlineSlot(seat.name, "", "Vago", PlayerControl.OFF.name).toMap()
    }

fun duelTargetIndex(match: OnlineMatch): Int {
    val host = requireNotNull(match.duelHostColor) { "Cor de duelo inválida." }
    return match.parsedSlots().indexOfFirst { it.color == oppositeColor(host) && it.control == PlayerControl.OFF }
}

data class DuelHistory(val games: Int, val wins: Int, val losses: Int)

/** Count immutable completed match records, not the mutable profile counters. */
fun duelHistory(matches: List<OnlineMatch>, firstUid: String, secondUid: String): DuelHistory {
    if (firstUid.isBlank() || secondUid.isBlank() || firstUid == secondUid) return DuelHistory(0, 0, 0)
    val ids = setOf(firstUid, secondUid)
    val relevant = matches.distinctBy { it.id }.filter { match ->
        match.status == "FINISHED" && match.winnerUid != null && match.winnerUid in ids &&
            match.memberUids.size == 2 && match.memberUids.toSet() == ids &&
            match.parsedSlots().count { it.control == PlayerControl.HUMAN } == 2 &&
            match.parsedSlots().none { it.control == PlayerControl.BOT } &&
            match.parsedSlots().filter { it.control == PlayerControl.HUMAN }.map { it.uid }.toSet() == ids
    }
    return DuelHistory(relevant.size, relevant.count { it.winnerUid == firstUid }, relevant.count { it.winnerUid == secondUid })
}
