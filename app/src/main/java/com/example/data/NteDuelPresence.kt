package com.example.data

import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

internal const val DUEL_HEARTBEAT_MS = 6_000L
internal const val DUEL_STALE_MS = 12_000L
internal const val DUEL_GRACE_MS = 20_000L

internal data class DuelPresence(val online: Boolean, val seenMs: Long, val sinceMs: Long) {
    fun fresh(now: Long) = online && now < seenMs + DUEL_STALE_MS
    fun expiresAt() = seenMs + (if (online) DUEL_STALE_MS else 0L) + DUEL_GRACE_MS
}
internal fun DocumentSnapshot.duelPresence(): DuelPresence? {
    val seen = getTimestamp("lastSeenAt") ?: return null
    val since = getTimestamp("activeSince") ?: return null
    return DuelPresence(getBoolean("online") == true, seen.toDate().time, since.toDate().time)
}

internal fun FirebaseFirestore.duelPresenceRef(matchId: String, uid: String) =
    collection("matches").document(matchId).collection("duelPresence").document(uid)

/** Only this authenticated user may refresh their own lease; rules validate server timestamps. */
internal suspend fun FirebaseFirestore.refreshDuelPresence(matchId: String, uid: String, leave: Boolean = false) {
    val ref = duelPresenceRef(matchId, uid)
    // A transaction does not enqueue offline heartbeats. Preserve the existing
    // continuous lease if the rule accepts it; otherwise retry with a new lease.
    suspend fun beat(reset: Boolean) {
        runTransaction { transaction ->
            val snapshot = transaction.get(ref)
            val prev = snapshot.duelPresence()
            if (leave && (prev == null || !prev.online)) return@runTransaction Unit
            val activeSince: Any = if (leave || reset || prev == null || !prev.online) {
                FieldValue.serverTimestamp()
            } else snapshot.getTimestamp("activeSince") ?: FieldValue.serverTimestamp()
            transaction.set(ref, mapOf("online" to !leave, "lastSeenAt" to FieldValue.serverTimestamp(),
                "activeSince" to activeSince))
        }.await()
    }
    try { beat(false) } catch (e: FirebaseFirestoreException) {
        if (leave || e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
        beat(true)
    }
}

/** Finalizer transaction reads both leases and the match. The Firestore rule, not this device,
 * authorizes time expiry, winner identity and the exact immutable outcome. */
internal suspend fun FirebaseFirestore.finalizeDuelForfeit(matchId: String, uid: String, opponent: String, estimatedNow: Long): Boolean {
    val ref = collection("matches").document(matchId)
    return runTransaction { txn ->
        val current = txn.get(ref).toObject(OnlineMatch::class.java) ?: return@runTransaction false
        if (!current.isDuel || current.status != "PLAYING" || current.memberUids.toSet() != setOf(uid, opponent)) return@runTransaction false
        val own = txn.get(duelPresenceRef(matchId, uid)).duelPresence() ?: return@runTransaction false
        val peer = txn.get(duelPresenceRef(matchId, opponent)).duelPresence() ?: return@runTransaction false
        if (!own.fresh(estimatedNow) || estimatedNow < maxOf(peer.expiresAt(), own.sinceMs + DUEL_GRACE_MS)) return@runTransaction false
        val winner = current.parsedSlots().firstOrNull { it.uid == uid && it.control == PlayerControl.HUMAN } ?: return@runTransaction false
        txn.update(ref, mapOf(
            "status" to "FINISHED", "phase" to TurnPhase.GAME_OVER.name,
            "winnerUid" to uid, "finishedColors" to listOf(winner.color.name),
            "duelEndReason" to "FORFEIT", "bannerMessage" to "${winner.name} venceu por abandono.",
            "bannerColor" to winner.color.name, "bannerIsCapture" to false,
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        true
    }.await()
}

/** Both expired: one reconnecting client can request the cancellation, never mint coins.
 * Rules demand both exact refunds atomically and an irreversible FINISHED transition. */
internal suspend fun FirebaseFirestore.cancelDisconnectedDuel(matchId: String, uid: String, forceCheck: Boolean = false): Boolean {
    val ref = collection("matches").document(matchId)
    return runTransaction { txn ->
        val match = txn.get(ref).toObject(OnlineMatch::class.java) ?: return@runTransaction false
        if (!match.isDuel || match.status != "PLAYING" || match.memberUids.size != 2 || uid !in match.memberUids) return@runTransaction false
        val first = txn.get(duelPresenceRef(matchId, match.memberUids[0])).duelPresence() ?: return@runTransaction false
        val second = txn.get(duelPresenceRef(matchId, match.memberUids[1])).duelPresence() ?: return@runTransaction false
        if (!forceCheck && System.currentTimeMillis() < maxOf(first.expiresAt(), second.expiresAt())) return@runTransaction false
        txn.update(ref, mapOf("status" to "FINISHED", "phase" to TurnPhase.GAME_OVER.name,
            "winnerUid" to null, "finishedColors" to emptyList<String>(),
            "duelEndReason" to "BOTH_OFFLINE", "bannerMessage" to "Partida cancelada: os dois jogadores perderam a ligação.",
            "bannerIsCapture" to false, "updatedAt" to FieldValue.serverTimestamp()))
        if (match.stakeChips > 0) {
            for (member in match.memberUids) {
                val wallet = collection("users").document(member)
                txn.update(wallet, mapOf("chips" to FieldValue.increment(match.stakeChips), "lastRefundMatchId" to matchId,
                    "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        true
    }.await()
}
