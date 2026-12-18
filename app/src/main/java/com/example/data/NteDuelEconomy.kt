package com.example.data

import com.example.game.PlayerColor
import com.example.game.PlayerControl
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

internal suspend fun FirebaseFirestore.createDuelAtomic(ref: DocumentReference, payload: Map<String, Any>, uid: String, stake: Long) {
    val wallet = collection("users").document(uid)
    val profile = collection("playerProfiles").document(uid)
    runTransaction { transaction ->
        val user = transaction.get(wallet)
        val public = transaction.get(profile)
        val balance = user.getLong("chips") ?: error("Saldo virtual indisponível.")
        require(stake in 0L..balance) { "Saldo insuficiente." }
        check(public.exists()) { "Perfil indisponível." }
        transaction.set(ref, payload)
        if (stake > 0) {
            transaction.update(wallet, mapOf("chips" to balance - stake, "lastStakeMatchId" to ref.id, "updatedAt" to FieldValue.serverTimestamp()))
            transaction.update(profile, mapOf("chips" to balance - stake, "updatedAt" to FieldValue.serverTimestamp()))
        }
    }.await()
}

internal suspend fun FirebaseFirestore.joinDuelAtomic(matchId: String, uid: String, playerName: String): String {
    val ref = collection("matches").document(matchId)
    val wallet = collection("users").document(uid)
    val profile = collection("playerProfiles").document(uid)
    return runTransaction { tx ->
        val match = tx.get(ref).toObject(OnlineMatch::class.java) ?: error("Mesa indisponível.")
        check(match.isDuel)
        if (uid in match.memberUids) return@runTransaction matchId
        check(match.status == "WAITING" && match.memberUids.size == 1) { "Mesa cheia ou já iniciada." }
        val balance = tx.get(wallet).getLong("chips") ?: error("Saldo virtual indisponível.")
        check(tx.get(profile).exists()) { "Perfil indisponível." }
        val stake = match.stakeChips
        require(stake in 0L..balance) { "Saldo insuficiente para aceitar esta entrada." }
        val hostColor = requireNotNull(match.duelHostColor)
        val tentative = oppositeColor(hostColor)
        val name = playerName.trim().ifBlank { "Jogador" }.take(14)
        val slots = match.parsedSlots().map { seat ->
            if (seat.color == tentative) OnlineSlot(tentative.name, uid, name, PlayerControl.HUMAN.name).toMap()
            else OnlineSlot(seat.color.name, seat.uid, seat.name, seat.control.name).toMap()
        }
        tx.update(ref, mapOf(
            "memberUids" to listOf(match.hostUid, uid), "slots" to slots,
            "duelReadyUids" to listOf(match.hostUid),
            "potChips" to stake * 2L,
            "stakePaidUids" to if (stake > 0L) listOf(match.hostUid, uid) else emptyList<String>(),
            "bannerMessage" to "$name entrou na mesa. Escolhe a tua cor!",
            "bannerColor" to tentative.name, "bannerIsCapture" to false,
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        if (stake > 0L) {
            tx.update(wallet, mapOf("chips" to balance - stake, "lastStakeMatchId" to matchId, "updatedAt" to FieldValue.serverTimestamp()))
            tx.update(profile, mapOf("chips" to balance - stake, "updatedAt" to FieldValue.serverTimestamp()))
        }
        matchId
    }.await()
}

internal suspend fun FirebaseFirestore.selectDuelColor(matchId: String, uid: String, color: PlayerColor) {
    val ref = collection("matches").document(matchId)
    runTransaction { tx ->
        val match = tx.get(ref).toObject(OnlineMatch::class.java) ?: error("Mesa indisponível.")
        check(match.isDuel && match.status == "WAITING" && uid in match.memberUids && uid != match.hostUid)
        check(color != match.duelHostColor) { "Esta cor pertence ao anfitrião." }
        val own = match.parsedSlots().first { it.uid == uid }
        val slots = match.parsedSlots().map { seat ->
            when {
                seat.color == color -> OnlineSlot(color.name, uid, own.name, PlayerControl.HUMAN.name).toMap()
                seat.uid == uid -> OnlineSlot(seat.color.name, "", "Vago", PlayerControl.OFF.name).toMap()
                else -> OnlineSlot(seat.color.name, seat.uid, seat.name, seat.control.name).toMap()
            }
        }
        tx.update(ref, mapOf("slots" to slots, "duelReadyUids" to match.memberUids,
            "updatedAt" to FieldValue.serverTimestamp()))
    }.await()
}
